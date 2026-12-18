package com.neotv.demo.data

import android.util.Log
import com.neotv.demo.config.AppConfig
import com.neotv.demo.model.MediaItem
import com.neotv.demo.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 直播频道来源：公开列表 / 自定义 m3u / 内置测试流 */
enum class LiveSource { PUBLIC, CUSTOM, BUILTIN }

/** 一次频道加载结果：频道 + 来源 + 更新时间（0 表示内置兜底） */
data class LiveChannels(
    val channels: List<MediaItem>,
    val source: LiveSource,
    val updatedAt: Long,
)

/**
 * 直播频道源：
 * - 默认使用公开频道列表（live.zbds.top 的 iptv4 m3u，国内可播频道较多），首次加载成功后缓存到本地；
 * - 用户在设置页填写自定义 m3u 地址后优先使用自定义源，同样会缓存；
 * - 全部失败时回退到内置公开测试流，保证直播页始终有内容可验证。
 */
class LiveRepository(
    private val store: AppStore,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
) {
    /** 加载频道（缓存优先，保证快速出画面；无缓存时才远程拉取） */
    suspend fun loadChannels(customM3uUrl: String): LiveChannels = withContext(Dispatchers.IO) {
        if (customM3uUrl.isNotBlank()) {
            if (store.liveCustomUrl == customM3uUrl) {
                val cached = parseM3uText(store.liveCustomM3u, LiveSource.CUSTOM)
                if (cached.isNotEmpty()) {
                    return@withContext LiveChannels(cached, LiveSource.CUSTOM, store.liveCustomUpdatedAt)
                }
            }
            val remote = fetchAndParse(customM3uUrl, LiveSource.CUSTOM)
            if (remote != null) {
                val now = System.currentTimeMillis()
                store.liveCustomUrl = customM3uUrl
                store.liveCustomM3u = remote.raw
                store.liveCustomUpdatedAt = now
                return@withContext LiveChannels(remote.channels, LiveSource.CUSTOM, now)
            }
            // 自定义地址加载失败：继续尝试公开缓存 / 公开源 / 内置测试流
        }
        // 公开缓存只在对应默认源地址一致时可用，避免换源后仍展示旧缓存
        if (store.livePublicUrl == AppConfig.LIVE_PUBLIC_M3U) {
            val cachedPublic = parseM3uText(store.livePublicM3u, LiveSource.PUBLIC)
            if (cachedPublic.isNotEmpty()) {
                return@withContext LiveChannels(cachedPublic, LiveSource.PUBLIC, store.livePublicUpdatedAt)
            }
        }
        val remote = fetchAndParse(AppConfig.LIVE_PUBLIC_M3U, LiveSource.PUBLIC)
        if (remote != null) {
            val now = System.currentTimeMillis()
            store.livePublicUrl = AppConfig.LIVE_PUBLIC_M3U
            store.livePublicM3u = remote.raw
            store.livePublicUpdatedAt = now
            return@withContext LiveChannels(remote.channels, LiveSource.PUBLIC, now)
        }
        LiveChannels(DEFAULT_CHANNELS, LiveSource.BUILTIN, 0L)
    }

    /** 强制刷新频道列表（设置页刷新按钮 / 公开缓存过期时后台调用）；失败返回 null 且保留原缓存 */
    suspend fun refreshChannels(customM3uUrl: String): LiveChannels? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (customM3uUrl.isNotBlank()) {
            val remote = fetchAndParse(customM3uUrl, LiveSource.CUSTOM) ?: return@withContext null
            store.liveCustomUrl = customM3uUrl
            store.liveCustomM3u = remote.raw
            store.liveCustomUpdatedAt = now
            return@withContext LiveChannels(remote.channels, LiveSource.CUSTOM, now)
        }
        val remote = fetchAndParse(AppConfig.LIVE_PUBLIC_M3U, LiveSource.PUBLIC) ?: return@withContext null
        store.livePublicUrl = AppConfig.LIVE_PUBLIC_M3U
        store.livePublicM3u = remote.raw
        store.livePublicUpdatedAt = now
        LiveChannels(remote.channels, LiveSource.PUBLIC, now)
    }

    /** 公开频道缓存是否已过期（超过 6 小时）需要后台刷新 */
    fun isPublicCacheStale(): Boolean {
        val at = store.livePublicUpdatedAt
        return at <= 0L || System.currentTimeMillis() - at > PUBLIC_CACHE_TTL_MS
    }

    private data class RawPlaylist(val raw: String, val channels: List<MediaItem>)

    private fun fetchAndParse(url: String, source: LiveSource): RawPlaylist? {
        return try {
            val request = Request.Builder().url(url).header("User-Agent", AppConfig.UA).build()
            val text = client.newCall(request).execute().use {
                if (!it.isSuccessful) return null
                it.body?.string()
            } ?: return null
            val channels = parseM3uText(text, source)
            if (channels.isEmpty()) return null
            Log.d("NeoTVNet", "live: loaded ${channels.size} channels from $url")
            RawPlaylist(text, channels)
        } catch (e: Exception) {
            Log.w("NeoTVNet", "live fetch failed: ${e.message}")
            null
        }
    }

    private data class Draft(
        val title: String,
        val quality: String,
        val logo: String,
        val group: String,
        val url: String,
        val order: Int,
    )

    /** 从频道名提取清晰度（如 1080p），并清理标题里的标记 */
    private fun titleAndQuality(rawName: String): Pair<String, String> {
        val qualityRegex = Regex("\\((\\d{3,4}[pi])\\)", RegexOption.IGNORE_CASE)
        val quality = qualityRegex.find(rawName)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
        val title = rawName
            .replace(Regex("\\[[^\\]]*]"), "")
            .replace(qualityRegex, "")
            .trim()
            .ifBlank { rawName }
        return title to quality
    }

    /**
     * 把订阅文本解析成频道草稿，自动识别两种格式：
     * - m3u/m3u8：#EXTINF ... ,名字  +  下一行 URL；分组取 group-title
     * - TVBox txt：#genre# 分组行  +  "名字,地址" 行（宝盒直播等）
     */
    private fun parseToDrafts(text: String): List<Draft> {
        val drafts = mutableListOf<Draft>()
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return drafts

        // TVBox txt 格式：出现 #genre# 即按「分组 + 名字,地址」解析
        if (lines.any { it.contains("#genre#") }) {
            var rawGroup = ""
            for (line in lines) {
                if (line.contains("#genre#")) {
                    rawGroup = line.substringBefore("#genre#").trim()
                    continue
                }
                val comma = line.lastIndexOf(',')
                if (comma <= 0) continue
                val rawName = line.substring(0, comma).trim()
                val url = line.substring(comma + 1).trim()
                if (rawName.isBlank() || !url.contains("://")) continue
                // 跳过推广/引导类非频道条目
                if (rawGroup in TVBOX_SKIP_GROUPS || rawName in TVBOX_SKIP_NAMES) continue
                val (title, quality) = titleAndQuality(rawName)
                drafts += Draft(
                    title = title, quality = quality, logo = "",
                    group = resolveGroup(title, rawGroup),
                    url = url, order = drafts.size,
                )
            }
            return drafts
        }

        // m3u/m3u8 格式
        var name: String? = null
        var logo = ""
        var rawGroup = ""
        for (line in lines) {
            when {
                line.startsWith("#EXTINF") -> {
                    val attrsPart = line.substringBefore(",")
                    logo = Regex("tvg-logo=\"([^\"]*)\"").find(attrsPart)?.groupValues?.getOrNull(1).orEmpty()
                    rawGroup = Regex("group-title=\"([^\"]*)\"").find(attrsPart)?.groupValues?.getOrNull(1).orEmpty()
                    val rawName = line.substringAfterLast(",", "").trim()
                    // 跳过源里的非频道条目（作者宣传片、更新时间戳）
                    val skip = rawName == "支持作者" || rawGroup == "更新时间"
                    name = if (skip) null else rawName.ifBlank { null }
                }
                line.startsWith("#") -> Unit
                line.startsWith("http", ignoreCase = true) -> {
                    val rawName = name ?: continue
                    val (title, quality) = titleAndQuality(rawName)
                    drafts += Draft(
                        title = title,
                        quality = quality,
                        logo = logo,
                        group = resolveGroup(title, rawGroup),
                        url = line,
                        order = drafts.size,
                    )
                    name = null
                    logo = ""
                    rawGroup = ""
                }
            }
        }
        return drafts
    }

    /** 解析订阅文本（m3u 或 TVBox txt）：提取分组、台标、清晰度；同名频道合并为多地址并按分组排序编号 */
    private fun parseM3uText(text: String, source: LiveSource): List<MediaItem> {
        if (text.isBlank()) return emptyList()
        val drafts = parseToDrafts(text)
        if (drafts.isEmpty()) return emptyList()

        // 同名（去掉空格/符号后）频道合并：第一个地址为主地址，其余作为备用地址
        val merged = LinkedHashMap<String, MutableList<Draft>>()
        for (d in drafts) {
            merged.getOrPut(normalizeKey(d.title)) { mutableListOf() }.add(d)
        }
        val sorted = merged.entries.sortedWith(
            compareBy(
                { groupOrder(it.value.first().group) },
                { it.value.first().order },
            )
        )
        val sourceTag = source.name.lowercase()
        return sorted.mapIndexed { index, entry ->
            val key = entry.key
            val list = entry.value
            val first = list.first()
            val altUrls = list.drop(1).map { it.url }.distinct()
            val subtitle = if (source == LiveSource.CUSTOM) {
                val groupLabel = first.group.takeIf { it != "其他" } ?: "自定义频道"
                listOfNotNull(groupLabel, first.quality.takeIf { it.isNotBlank() })
                    .joinToString(" · ")
            } else {
                listOf(first.group, first.quality.ifBlank { "直播" }).joinToString(" · ")
            }
            MediaItem(
                id = "live_${sourceTag}_${key.hashCode()}",
                title = first.title,
                subtitle = subtitle,
                kind = MediaKind.LIVE,
                sourceUrl = first.url,
                category = "直播",
                posterUrl = first.logo,
                group = first.group,
                altUrls = altUrls,
                channelNo = index + 1,
            )
        }
    }

    private fun normalizeKey(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9\\u4e00-\\u9fff]"), "")

    private fun resolveGroup(title: String, rawGroup: String): String {
        val lower = title.lowercase()
        if (lower.contains("cctv") || lower.contains("cgtn") || title.contains("中央")) return "央视"
        if (lower.contains("satellite tv") || title.contains("卫视")) return "卫视"
        val trimmed = rawGroup.trim()
        if (trimmed.isEmpty()) return "其他"
        // 已知核心分组做统一映射（央视/卫视/电影/纪录…）
        CN_GROUP_MAP[trimmed]?.let { return it }
        // 英文分组（iptv-org 等：general/news/movies…）映射到中文
        GROUP_MAP[trimmed.lowercase()]?.let { return it }
        // 带 emoji / 点号前缀的自定义分组（虎牙.电影、♨️剧集、🌙月光宝盒…）保留原样显示
        return trimmed
    }

    private fun groupOrder(group: String): Int =
        GROUP_ORDER.indexOf(group).let { if (it < 0) GROUP_ORDER.size else it }

    companion object {
        private const val PUBLIC_CACHE_TTL_MS = 6 * 60 * 60 * 1000L

        /** TVBox txt 源里的推广/引导分组与频道名，不解析成频道 */
        private val TVBOX_SKIP_GROUPS = setOf("密码获取", "赞赏支持", "宝盒没宝")
        private val TVBOX_SKIP_NAMES = setOf("支持作者", "更新时间")

        /** 中文分组名映射（zbds 等中文 m3u 源：央视频道 / 卫视频道 / 地方频道 …） */
        private val CN_GROUP_MAP = mapOf(
            "央视频道" to "央视", "央视" to "央视", "中央电视台" to "央视",
            "卫视频道" to "卫视", "卫视" to "卫视",
            "地方频道" to "地方", "地方台" to "地方", "地方" to "地方",
            "电影频道" to "电影", "电影" to "电影",
            "纪录频道" to "纪录", "纪录片" to "纪录", "纪录" to "纪录",
            "儿童频道" to "少儿", "少儿频道" to "少儿", "动画频道" to "少儿", "少儿" to "少儿",
            "音乐频道" to "音乐", "音乐" to "音乐",
            "体育频道" to "体育", "体育" to "体育",
            "新闻频道" to "新闻", "新闻" to "新闻",
            "财经频道" to "财经", "财经" to "财经",
            "教育频道" to "教育", "教育" to "教育",
            "综合频道" to "综合", "综合" to "综合",
            "春晚频道" to "春晚", "春晚" to "春晚",
            "解说频道" to "解说", "解说" to "解说",
            "数字频道" to "数字", "数字" to "数字",
            "生活频道" to "生活", "文化频道" to "文化", "娱乐频道" to "娱乐",
            "旅游频道" to "旅游", "科技频道" to "科技",
            // TVBox txt 源（宝盒直播等）的分组名
            "剧集" to "其他", "电视剧" to "其他", "综艺" to "娱乐", "动漫" to "少儿",
            "虎牙" to "其他", "月光宝盒" to "其他", "游戏" to "其他",
            // 宝盒动态源（cs.php）分组：虎牙.电影 / ♨️电视剧 等
            "up主" to "其他", "最新" to "其他", "新版获取" to "其他", "宝盒BOX" to "其他",
            "浙江频道" to "地方", "重庆频道" to "地方", "广西频道" to "地方",
            "四川频道" to "地方", "青海频道" to "地方", "黑龙江频道" to "地方",
            "私密頻道_0001" to "其他",
        )

        private val GROUP_MAP = mapOf(
            "general" to "综合",
            "news" to "新闻",
            "movies" to "电影",
            "movie" to "电影",
            "classic" to "电影",
            "sports" to "体育",
            "kids" to "少儿",
            "animation" to "少儿",
            "documentary" to "纪录",
            "business" to "财经",
            "music" to "音乐",
            "education" to "教育",
            "lifestyle" to "生活",
            "family" to "生活",
            "culture" to "文化",
            "entertainment" to "娱乐",
            "travel" to "旅游",
            "science" to "科技",
            "religious" to "宗教",
            "shop" to "购物",
        )

        val GROUP_ORDER = listOf(
            "央视", "卫视", "地方", "电影", "纪录", "少儿", "音乐", "春晚", "解说", "数字",
            "体育", "新闻", "财经", "综合", "教育", "生活", "文化", "娱乐", "旅游", "科技",
            "宗教", "购物", "其他",
        )

        /** 内置兜底公开测试流：公开源不可用时的保底频道（仅用于验证直播播放链路） */
        val DEFAULT_CHANNELS = listOf(
            MediaItem(
                id = "live_test_1", title = "HLS 演示台", subtitle = "公开测试流 · 国内 CDN",
                kind = MediaKind.LIVE, sourceUrl = AppConfig.DEMO_HLS, category = "直播",
                group = "测试频道", channelNo = 1,
            ),
            MediaItem(
                id = "live_test_2", title = "HLS 备用台", subtitle = "公开测试流 · 多码率",
                kind = MediaKind.LIVE, sourceUrl = AppConfig.DEMO_HLS_2, category = "直播",
                group = "测试频道", channelNo = 2,
            ),
            MediaItem(
                id = "live_test_3", title = "MP4 点播台", subtitle = "公开测试流 · MP4",
                kind = MediaKind.LIVE, sourceUrl = AppConfig.DEMO_MP4, category = "直播",
                group = "测试频道", channelNo = 3,
            ),
        )
    }
}
