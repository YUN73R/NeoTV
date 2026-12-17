package com.neotv.demo.data

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.neotv.demo.config.AppConfig
import com.neotv.demo.config.SourceSite
import com.neotv.demo.model.Episode
import com.neotv.demo.model.MediaItem
import com.neotv.demo.model.PlaySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 片源查询的渐进状态：
 * 每查完一个源就推一次 [Progress]，全部查完推一次 [Finished]。
 * UI 边查边把命中的源显示出来，不用干等最慢的那个源。
 */
sealed interface SourceResolveState {
    val sources: List<PlaySource>
    val done: Int
    val total: Int

    data class Progress(
        override val sources: List<PlaySource>,
        override val done: Int,
        override val total: Int,
    ) : SourceResolveState

    data class Finished(
        override val sources: List<PlaySource>,
        override val done: Int,
        override val total: Int,
        /** false 表示全部源都没匹配到，sources 是兜底的公开测试流 */
        val matched: Boolean,
    ) : SourceResolveState
}

/**
 * 播放源聚合：按豆瓣 id 在各 CMS 源里查片，解析 m3u8 剧集。
 *
 * 与旧项目 aifreetvapp 的 movieService.ts 保持同一套逻辑：
 * - 同一批 19 个内置源（AppConfig.PLAY_SOURCES）+ 用户自定义源
 * - 全部并发查询，单通道 8s 超时（旧项目 axios timeout = 8000）
 * - 匹配规则：优先 vod_douban_id == 豆瓣 id；片名只用于没有豆瓣 id 的条目兜底
 * - 解析规则：优先 m3u8 线路，没有 m3u8 再退回 mp4
 *
 * 增强：每个源同时发起「直连」和「旧项目自带代理通道」（AppConfig.PROXY_BASE）两路请求，
 * 谁先拿到匹配结果用谁。当前网络下部分源域名被 DNS 污染直连必超时，代理通道能把它们救回来，
 * 这样同一部影片命中的源就能和旧项目对齐（只会更多、不会更少）。
 */
class PlaySourceRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(8500, TimeUnit.MILLISECONDS)
        .build(),
    private val gson: Gson = Gson(),
) {
    fun resolve(item: MediaItem, configured: List<SourceSite>): Flow<SourceResolveState> = channelFlow {
        val sites = (AppConfig.PLAY_SOURCES + configured)
            .distinctBy { it.api.trimEnd('/').lowercase() }
        val total = sites.size
        if (total == 0) {
            send(SourceResolveState.Finished(listOf(demoSource()), 0, 0, matched = false))
            return@channelFlow
        }

        val gate = Semaphore(10)
        val results = ConcurrentHashMap<Int, PlaySource>()
        val finishedCount = AtomicInteger(0)

        sites.forEachIndexed { index, site ->
            launch {
                val source = gate.withPermit { querySite(site, item) }
                results[index] = source
                val done = finishedCount.incrementAndGet()
                val ordered = results.entries.sortedBy { it.key }.map { it.value }
                if (done == total) {
                    val available = ordered.filter { it.available }
                    if (available.isNotEmpty()) {
                        send(SourceResolveState.Finished(available, total, total, matched = true))
                    } else {
                        send(
                            SourceResolveState.Finished(
                                listOf(demoSource("全部 $total 个源均未匹配到《${item.title}》，已切换公开测试片")),
                                total, total, matched = false,
                            )
                        )
                    }
                } else {
                    send(SourceResolveState.Progress(ordered.filter { it.available }, done, total))
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * 查一个源：直连和代理通道并发，谁先返回「可用结果」用谁；
     * 两路都失败时返回最后一条错误信息。
     */
    private suspend fun querySite(site: SourceSite, item: MediaItem): PlaySource = coroutineScope {
        val keyword = URLEncoder.encode(item.title, "UTF-8")
        val rawUrl = "${site.api.trimEnd('/')}/api.php/provide/vod/?ac=videolist&wd=$keyword"
        val direct = async { fetchAndMatch(rawUrl, site, item) }
        val proxied = async { fetchAndMatch(AppConfig.PROXY_BASE + encodeForProxy(rawUrl), site, item) }

        var winner: PlaySource? = null
        var lastFailure: PlaySource? = null
        repeat(2) {
            if (winner != null) return@repeat
            val result = select<PlaySource> {
                direct.onAwait { it }
                proxied.onAwait { it }
            }
            if (result.available) {
                winner = result
                direct.cancel()
                proxied.cancel()
            } else {
                lastFailure = result
            }
        }
        winner ?: PlaySource(
            site.key, site.name, emptyList(),
            lastFailure?.errorMessage ?: "查询失败",
        )
    }

    /** 以 GET 拉取某个地址并匹配影片。地址可能是直连 URL，也可能是代理 URL。 */
    private fun fetchAndMatch(requestUrl: String, site: SourceSite, item: MediaItem): PlaySource {
        return try {
            val request = Request.Builder()
                .url(requestUrl)
                .header("User-Agent", AppConfig.CMS_UA)
                .header("Accept", "application/json")
                .build()
            val body = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return PlaySource(site.key, site.name, emptyList(), "HTTP ${resp.code}")
                }
                resp.body?.string()
            } ?: return PlaySource(site.key, site.name, emptyList(), "空响应")

            val root = runCatching { gson.fromJson(body, JsonObject::class.java) }.getOrNull()
                ?: return PlaySource(site.key, site.name, emptyList(), "返回格式错误")
            val array = runCatching { root.getAsJsonArray("list") }.getOrNull()
                ?: return PlaySource(site.key, site.name, emptyList(), "无 list 字段")
            val candidates = array.filterIsInstance<JsonObject>()

            // 1) 优先豆瓣 id 精确匹配（与旧项目完全一致）
            val matched = candidates.firstOrNull { obj ->
                val doubanId = runCatching { obj.get("vod_douban_id")?.asString }.getOrNull()?.trim()
                !doubanId.isNullOrBlank() && doubanId == item.id
            } ?: candidates.firstOrNull { obj ->
                // 2) 片名兜底：只接受没有豆瓣 id（0 / 空）的条目，避免同名不同片误配
                val doubanId = runCatching { obj.get("vod_douban_id")?.asString }
                    .getOrNull()?.trim().orEmpty()
                val name = runCatching { obj.get("vod_name")?.asString }
                    .getOrNull()?.trim().orEmpty()
                (doubanId.isBlank() || doubanId == "0") && name == item.title.trim()
            } ?: return PlaySource(site.key, site.name, emptyList(), "未匹配到影片")

            val episodes = parsePlayUrl(matched)
            PlaySource(
                site.key, site.name, episodes,
                if (episodes.isEmpty()) "未解析到播放地址" else "",
            )
        } catch (e: Exception) {
            Log.w("NeoTVNet", "source ${site.key} failed: ${e.message}")
            PlaySource(site.key, site.name, emptyList(), e.message ?: "请求失败")
        }
    }

    /**
     * 解析 vod_play_url：$$$ 分线路，# 分集，$ 分「集名,地址」。
     * 优先选第一条包含 m3u8 的线路（旧项目只认 m3u8）；都没有 m3u8 才退回 mp4。
     */
    private fun parsePlayUrl(obj: JsonObject?): List<Episode> {
        val playUrl = runCatching { obj?.get("vod_play_url")?.asString }.getOrNull().orEmpty()
        if (playUrl.isBlank()) return emptyList()
        val groups = playUrl.split("\$\$\$").map { group ->
            group.split("#").mapNotNull { part ->
                val name = part.substringBefore("$").trim()
                val url = part.substringAfter("$", "").trim()
                if (url.startsWith("http", ignoreCase = true) &&
                    (url.contains(".m3u8", ignoreCase = true) || url.contains(".mp4", ignoreCase = true))
                ) {
                    Episode(name.ifBlank { "正片" }, url)
                } else null
            }.distinctBy { it.url }
        }.filter { it.isNotEmpty() }
        if (groups.isEmpty()) return emptyList()
        return groups.firstOrNull { g -> g.any { it.url.contains(".m3u8", ignoreCase = true) } }
            ?: groups.first()
    }

    /** encodeURIComponent 等价实现：空格编码成 %20 而不是 + */
    private fun encodeForProxy(raw: String): String =
        URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

    /** 全部源都没匹配到时的公开测试流，保证「详情 → 播放」永远有内容可播 */
    private fun demoSource(reason: String = ""): PlaySource = PlaySource(
        key = "demo",
        name = "公开测试流",
        episodes = listOf(
            Episode("HLS 测试片", AppConfig.DEMO_HLS),
            Episode("HLS 备用", AppConfig.DEMO_HLS_2),
            Episode("MP4 测试片", AppConfig.DEMO_MP4),
        ),
        errorMessage = reason,
    )
}
