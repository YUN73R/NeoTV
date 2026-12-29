package com.neotv.app.data

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.neotv.app.model.LyricLine
import com.neotv.app.model.MusicCatalogPage
import com.neotv.app.model.MusicChart
import com.neotv.app.model.MusicMv
import com.neotv.app.model.MusicPlaySource
import com.neotv.app.model.MusicPlaylist
import com.neotv.app.model.MusicRank
import com.neotv.app.model.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 音乐数据源（QQ 音乐游客接口 + 无损站回退）：
 * - 搜索：PC 端 SearchCgiService（comm 必须用 ct=23 / cv=0 / uin=0，否则接口返回空列表）
 * - 榜单：GetAll 拿全部榜单概览；GetDetail 拿榜单曲目，再用 CgiGetTrackInfo 批量补全
 *   mid / 专辑 / 时长 / 封面（GetDetail 的 cover 经常为空，必须用 albumMid 兜底拼封面）
 * - 播放：QQ 游客 vkey 依次尝试 320k / 128k；拿不到（VIP）再走 flac.music.hi.cn
 *   新接口（platform=myhkw + type=kw，取流用 media_id）
 * - 歌词：游客可得完整歌词（base64 明文）
 */
class MusicRepository {
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        // 整个 call 的总时长上限，避免串行兜底解析长时间挂住
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private val chartCache = ConcurrentHashMap<Int, MusicChart>()
    private val lyricsCache = ConcurrentHashMap<String, List<LyricLine>>()
    private val mvUrlCache = ConcurrentHashMap<String, String>()
    private val catalogCache = ConcurrentHashMap<String, MusicCatalogPage>()
    @Volatile private var topListCache: List<MusicRank>? = null

    /** 可取消的 OkHttp 请求：协程取消时立即取消底层 Call，不再占着 IO 线程等满超时 */
    private suspend fun execute(request: Request): String? = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { runCatching { call.cancel() } }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    Log.w(TAG, "HTTP failed: ${e.message}")
                    cont.resume(null) {}
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val body = response.use { runCatching { it.body?.string() }.getOrNull() }
                if (cont.isActive) cont.resume(body) {}
            }
        })
    }

    private suspend fun get(url: String, referer: String? = null): String? {
        val builder = Request.Builder().url(url).header("User-Agent", UA)
        if (referer != null) builder.header("Referer", referer)
        return execute(builder.build())
    }

    private suspend fun postJson(url: String, body: String, referer: String? = null): String? {
        val builder = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json; charset=UTF-8")
        if (referer != null) builder.header("Referer", referer)
        return execute(builder.post(body.toRequestBody("application/json".toMediaType())).build())
    }

    private suspend fun postForm(url: String, params: Map<String, String>): String? {
        val form = FormBody.Builder().apply { params.forEach { (k, v) -> add(k, v) } }.build()
        val request = Request.Builder().url(url).header("User-Agent", UA)
            .header("Referer", "https://flac.music.hi.cn/").post(form).build()
        return execute(request)
    }

    private fun obj(text: String?): JsonObject? = try {
        text?.let { gson.fromJson(it, JsonObject::class.java) }
    } catch (e: Exception) {
        Log.w(TAG, "JSON parse failed: ${e.message}")
        null
    }

    private fun comm(): JsonObject = JsonObject().apply {
        addProperty("ct", 24); addProperty("cv", 4747474)
        addProperty("platform", "yqq.json"); addProperty("format", "json")
        addProperty("inCharset", "utf-8"); addProperty("outCharset", "utf-8")
        addProperty("notice", 0); addProperty("need_new_code", 1)
    }

    /** 搜索接口专用 comm：其他模块的 ct/cv 组合会让搜索返回空结果 */
    private fun searchComm(): JsonObject = JsonObject().apply {
        addProperty("ct", 23); addProperty("cv", 0)
        addProperty("format", "json")
        addProperty("inCharset", "utf-8"); addProperty("outCharset", "utf-8")
        addProperty("notice", 0); addProperty("platform", "yqq.json")
        addProperty("needNewCode", 1); addProperty("uin", "0")
    }

    private suspend fun qqGet(vararg reqs: Pair<String, JsonObject>): JsonObject? {
        val data = JsonObject().apply { add("comm", comm()); reqs.forEach { add(it.first, it.second) } }
        val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?format=json&data=" +
            URLEncoder.encode(data.toString(), "UTF-8")
        return obj(get(url, "https://y.qq.com/"))
    }

    private fun req(module: String, method: String, param: JsonObject): JsonObject =
        JsonObject().apply { addProperty("module", module); addProperty("method", method); add("param", param) }

    private fun https(url: String): String =
        if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url

    /**
     * 封面兜底：接口 cover 经常是空串（新歌榜 40 首里 37 首为空）。
     * 有 cover 用 cover，没有则用专辑 pmid，再没有用 albumMid 拼封面。
     */
    private fun albumCover(albumMid: String = "", pmid: String = "", cover: String = ""): String {
        val raw = cover.trim()
        if (raw.isNotBlank()) return https(raw)
        val id = pmid.trim().ifBlank { albumMid.trim() }
        if (id.isBlank()) return ""
        return "https://y.gtimg.cn/music/photo_new/T002R300x300M000$id.jpg"
    }

    /** 提取歌曲的 MV vid：搜索结果与 CgiGetTrackInfo 的 mv 字段均为 { vid, id, ... } */
    private fun mvVidOf(song: JsonObject?): String {
        if (song == null) return ""
        val mv = song.get("mv") ?: return ""
        val vid = mv.objOrNull().str("vid").trim()
            .ifBlank { mv.optStr().trim() }
        return vid.takeIf { it.isNotBlank() && it != "0" }.orEmpty()
    }

    /** 取主歌手的 QQ mid（打开歌手详情用） */
    private fun singerMidOf(song: JsonObject): String {
        val arr = song.optArr("singer") ?: return song.str("singerMid")
        return arr.optObjAt(0).str("mid").ifBlank { song.str("singerMid") }
    }

    private fun singersOf(song: JsonObject): String {
        val arr = song.optArr("singer") ?: return song.str("singerName")
        val names = arr.mapNotNull { it.objOrNull().str("name")?.takeIf { it.isNotBlank() } }
        return names.joinToString("/").ifBlank { song.str("singerName") }
    }

    private fun songFromSearch(song: JsonObject): MusicTrack? {
        val id = song.get("id").optStr().takeIf { it.isNotBlank() && it != "0" } ?: return null
        val title = song.str("title").ifBlank { song.str("name") }
        if (title.isBlank()) return null
        val album = song.optObj("album")
        val albumMid = album.str("mid")
        val pmid = album.str("pmid")
        return MusicTrack(
            id = id,
            title = title,
            artist = singersOf(song),
            album = album.str("name"),
            coverUrl = albumCover(albumMid, pmid, song.str("cover")),
            durationSec = song.optInt("interval"),
            mid = song.str("mid"),
            albumMid = albumMid,
            singerMid = singerMidOf(song),
            mvVid = mvVidOf(song),
        )
    }

    /** QQ 音乐搜索（游客态 PC 接口） */
    suspend fun search(keyword: String): List<MusicTrack> = withContext(Dispatchers.IO) {
        val param = JsonObject().apply {
            addProperty("query", keyword); addProperty("page_num", 1)
            addProperty("num_per_page", 40); addProperty("search_type", 0)
            addProperty("remoteplace", "txt.mqq.all")
            addProperty("searchid", System.currentTimeMillis().toString())
        }
        val body = JsonObject().apply {
            add("comm", searchComm())
            add("req_0", req("music.search.SearchCgiService", "DoSearchForQQMusicDesktop", param))
        }
        val root = obj(postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", body.toString(), "https://y.qq.com/"))
        val list = root.optObj("req_0").optObj("data").optObj("body").optObj("song").optArr("list")
            ?: return@withContext emptyList()
        list.mapNotNull { it.objOrNull()?.let(::songFromSearch) }
    }

    /** 批量歌曲详情：补全 mid / 专辑 / 时长 / 封面（每批 50 首） */
    private suspend fun trackDetails(ids: List<String>): Map<String, JsonObject> {
        val result = mutableMapOf<String, JsonObject>()
        ids.chunked(50).forEach { chunk ->
            val numeric = chunk.mapNotNull { it.toLongOrNull() }
            if (numeric.isEmpty()) return@forEach
            val param = JsonObject().apply {
                addProperty("ctx", 0); addProperty("client", 1)
                add("ids", gson.toJsonTree(numeric))
                add("types", gson.toJsonTree(List(numeric.size) { 0 }))
                add("modify_stamp", gson.toJsonTree(List(numeric.size) { 0 }))
            }
            val root = qqGet("req_0" to req("music.trackInfo.UniformRuleCtrl", "CgiGetTrackInfo", param))
            val tracks = root.optObj("req_0").optObj("data").optArr("tracks") ?: return@forEach
            tracks.forEach { el ->
                val o = el.objOrNull() ?: return@forEach
                val id = o.get("id").optStr()
                if (id.isNotBlank()) result[id] = o
            }
        }
        return result
    }

    private suspend fun chartPage(topId: Int, offset: Int, num: Int): JsonObject? {
        val param = JsonObject().apply {
            addProperty("topId", topId); addProperty("offset", offset); addProperty("num", num)
        }
        val root = qqGet("req_0" to req("musicToplist.ToplistInfoServer", "GetDetail", param))
        return root.optObj("req_0").optObj("data").optObj("data")
    }

    /**
     * 榜单详情：GetDetail 分页拉全曲目（热歌榜等 totalNum=300，单页只给 100），
     * 再用 CgiGetTrackInfo 补全完整歌曲信息（mid / 专辑 / 时长 / 封面）。
     * maxSongs > 0 时只取前 N 首（首页「新歌速递」预览用，避免首屏解析 100 首拖慢），
     * 此时不写入/读取整榜缓存，真正打开榜单详情时仍会拉完整列表。
     */
    suspend fun chart(topId: Int, maxSongs: Int = 0): MusicChart = withContext(Dispatchers.IO) {
        chartCache[topId]?.let { cached ->
            return@withContext if (maxSongs > 0) cached.copy(songs = cached.songs.take(maxSongs)) else cached
        }
        val first = chartPage(topId, 0, if (maxSongs > 0) maxSongs else 100)
            ?: return@withContext MusicChart(topId = topId, title = "")
        val totalNum = first.optInt("totalNum")
        val rawSongs = first.optArr("song")?.mapNotNull { it.objOrNull() }?.toMutableList()
            ?: mutableListOf()
        if (maxSongs <= 0) {
            var offset = rawSongs.size
            while (offset in 1 until totalNum.coerceAtMost(300)) {
                val page = chartPage(topId, offset, 100) ?: break
                val arr = page.optArr("song") ?: break
                if (arr.size() == 0) break
                arr.forEach { el -> el.objOrNull()?.let { rawSongs += it } }
                offset += arr.size()
            }
        }
        if (rawSongs.isEmpty()) {
            return@withContext MusicChart(
                topId = topId,
                title = first.str("title").ifBlank { "榜单" },
                updateTime = first.str("updateTime"),
                updateTips = first.str("updateTips"),
                totalNum = totalNum,
            )
        }
        // MV 榜（如 topId=201）：接口返回的条目 songId 全为 0，只有 vid / title / singerName，
        // 无法按歌曲解析也不能拿 songId 当列表 key（会因 key 重复崩溃），改走 MV 分支
        val isMvChart = rawSongs.all { s ->
            (s.str("songId").toLongOrNull() ?: 0L) <= 0L
        } && rawSongs.any { it.str("vid").isNotBlank() }
        if (isMvChart) {
            val mvSongs = rawSongs.mapNotNull { s ->
                val vid = s.str("vid").trim()
                val title = s.str("title").trim()
                if (vid.isBlank() || title.isBlank()) return@mapNotNull null
                MusicTrack(
                    id = "mv_$vid",
                    title = title,
                    artist = s.str("singerName"),
                    // MV 榜接口不带封面：按 QQ 音乐 MV 封面规则用 vid 拼接
                    coverUrl = "https://y.gtimg.cn/music/photo_new/T015R640x360M000$vid.jpg",
                    mvVid = vid,
                    rank = s.optInt("rank"),
                )
            }
            val mvChart = MusicChart(
                topId = topId,
                title = first.str("title").ifBlank { "MV榜" },
                updateTime = first.str("updateTime"),
                updateTips = first.str("updateTips"),
                totalNum = totalNum.takeIf { it > 0 } ?: mvSongs.size,
                songs = mvSongs,
                isMv = true,
            )
            if (maxSongs <= 0 && mvSongs.isNotEmpty()) chartCache[topId] = mvChart
            return@withContext mvChart
        }
        val ids = rawSongs.mapNotNull { it.get("songId").optStr().takeIf { it.isNotBlank() } }
        val details = trackDetails(ids)
        val songs = rawSongs.mapNotNull { s ->
            val songId = s.get("songId").optStr()
            if (songId.isBlank()) return@mapNotNull null
            val d = details[songId]
            val album = d.optObj("album")
            val albumMid = album.str("mid").ifBlank { s.str("albumMid") }
            val pmid = album.str("pmid")
            MusicTrack(
                id = songId,
                title = d.str("name").ifBlank { s.str("title") },
                artist = d?.let { singersOf(it) }.orEmpty().ifBlank { s.str("singerName") },
                album = album.str("name"),
                coverUrl = albumCover(albumMid, pmid, s.str("cover")),
                durationSec = d.optInt("interval"),
                mid = d.str("mid"),
                albumMid = albumMid,
                singerMid = d?.let { singerMidOf(it) }.orEmpty().ifBlank { singerMidOf(s) },
                mvVid = mvVidOf(d).ifBlank { mvVidOf(s) },
                rank = s.optInt("rank"),
            )
        }
        val chart = MusicChart(
            topId = topId,
            title = first.str("title").ifBlank { "榜单" },
            updateTime = first.str("updateTime"),
            updateTips = first.str("updateTips"),
            totalNum = totalNum.takeIf { it > 0 } ?: songs.size,
            songs = songs,
        )
        if (maxSongs <= 0 && songs.isNotEmpty()) chartCache[topId] = chart
        chart
    }

    /**
     * 真实榜单列表（GetAll）：巅峰榜 / 地区榜 / 特色榜 / 全球榜下的全部榜单，
     * 每个带分组名、封面、标题、播放量、更新时间、前 3 首歌。
     */
    suspend fun topList(): List<MusicRank> = withContext(Dispatchers.IO) {
        topListCache?.let { return@withContext it }
        val root = qqGet("req_0" to req("music.musicToplist.Toplist", "GetAll", JsonObject()))
        val groups = root.optObj("req_0").optObj("data").optArr("group")
            ?: return@withContext emptyList()
        val result = mutableListOf<MusicRank>()
        groups.forEach { g ->
            val groupObj = g.objOrNull() ?: return@forEach
            val groupName = groupObj.str("groupName")
            groupObj.optArr("toplist")?.forEach { el ->
                val o = el.objOrNull() ?: return@forEach
                val topId = o.optInt("topId", -1)
                if (topId < 0) return@forEach
                val title = o.str("title").ifBlank { return@forEach }
                val cover = https(o.str("frontPicUrl").ifBlank { o.str("mbFrontPicUrl") })
                val songs = o.optArr("song")?.mapNotNull { s ->
                    val so = s.objOrNull() ?: return@mapNotNull null
                    val id = so.get("songId").optStr()
                    if (id.isBlank()) return@mapNotNull null
                    MusicTrack(
                        id = id,
                        title = so.str("title"),
                        artist = so.str("singerName"),
                        coverUrl = albumCover(so.str("albumMid"), cover = so.str("cover")),
                        albumMid = so.str("albumMid"),
                        singerMid = singerMidOf(so),
                        mvVid = mvVidOf(so),
                        rank = so.optInt("rank"),
                    )
                }.orEmpty()
                result += MusicRank(
                    topId = topId, title = title, coverUrl = cover,
                    listenNum = o.optLong("listenNum"),
                    updateTime = o.str("updateTime"), groupName = groupName, songs = songs,
                )
            }
        }
        if (result.isNotEmpty()) topListCache = result
        result
    }

    /** QQ 音乐歌词（游客态可得完整歌词，包括 VIP 歌曲） */
    suspend fun lyrics(track: MusicTrack): List<LyricLine> = withContext(Dispatchers.IO) {
        lyricsCache[track.id]?.let { return@withContext it }
        val param = JsonObject().apply {
            addProperty("songId", track.id.toLongOrNull() ?: 0L)
            addProperty("crypt", 0); addProperty("lrc_t", 0)
            addProperty("qrc", 0); addProperty("qrc_t", 0)
            addProperty("roma", 0); addProperty("roma_t", 0)
            addProperty("trans", 0); addProperty("trans_t", 0)
            addProperty("needSingingAnnotations", false); addProperty("type", 1)
        }
        val root = qqGet("req_0" to req("music.musichallSong.PlayLyricInfo", "GetPlayLyricInfo", param))
        var lrc = root.optObj("req_0").optObj("data").str("lyric")
        // 新版接口 crypt=0 返回 base64 明文
        if (lrc.isNotBlank() && !lrc.contains("[")) {
            lrc = runCatching {
                val bytes = android.util.Base64.decode(lrc, android.util.Base64.DEFAULT)
                String(bytes, Charsets.UTF_8)
            }.getOrDefault(lrc)
        }
        val parsed = parseLrc(lrc)
        if (parsed.isNotEmpty()) lyricsCache[track.id] = parsed
        parsed
    }

    private fun parseLrc(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val result = mutableListOf<LyricLine>()
        val timeTag = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
        lrc.lineSequence().forEach { line ->
            val times = timeTag.findAll(line).toList()
            if (times.isEmpty()) return@forEach
            val text = timeTag.replace(line, "").trim()
            if (text.isBlank()) return@forEach
            times.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: return@forEach
                val sec = m.groupValues[2].toLongOrNull() ?: return@forEach
                val frac = m.groupValues[3]
                val ms = if (frac.isBlank()) 0L else frac.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                result += LyricLine(min * 60000L + sec * 1000L + ms, text)
            }
        }
        return result.sortedBy { it.timeMs }
    }

    /**
     * 解析播放地址：
     * 1) QQ 音乐游客 vkey 依次尝试 320k / 128k，成功即免费歌曲直链（强制 https）。
     * 2) 拿不到 purl（VIP / 无权限）→ 无损站新接口搜索最匹配条目，用 media_id + 签名取直链。
     */
    suspend fun resolve(track: MusicTrack): MusicPlaySource? = withContext(Dispatchers.IO) {
        val resolved = qqPlayUrl(track) ?: hiPlayUrl(track)
        Log.i(TAG, "resolve [${track.title} - ${track.artist}] -> ${resolved?.from}/${resolved?.quality}")
        resolved
    }

    private suspend fun qqPlayUrl(track: MusicTrack): MusicPlaySource? {
        val guid = (0..15).map { ('a'..'z').random() }.joinToString("")
        val detail = qqGet(
            "req_0" to req("music.pf_song_detail_svr", "get_song_detail_yqq", JsonObject().apply {
                addProperty("song_id", track.id.toLongOrNull() ?: 0L)
            }),
            "req_1" to req("music.audioCdnDispatch.cdnDispatch", "GetCdnDispatch", JsonObject().apply {
                addProperty("guid", guid); addProperty("uid", "0")
                addProperty("use_new_domain", 1); addProperty("use_ipv6", 1)
            }),
        )
        val info = detail.optObj("req_0").optObj("data").optObj("track_info") ?: return null
        val songMid = info.str("mid").ifBlank { track.mid }
        val mediaMid = info.optObj("file").str("media_mid")
        if (songMid.isBlank()) return null
        val sip = detail.optObj("req_1").optObj("data").optArr("sip")
            ?.map { it.optStr() }?.filter { it.isNotBlank() }.orEmpty()

        for ((prefix, quality) in listOf("M800" to "HQ", "M500" to "标准")) {
            coroutineContext.ensureActive()
            val fileMid = if (prefix == "M800" && mediaMid.isNotBlank()) mediaMid else songMid
            val filename = "$prefix$fileMid$fileMid.mp3"
            val param = JsonObject().apply {
                addProperty("guid", guid)
                add("songmid", gson.toJsonTree(listOf(songMid)))
                add("songtype", gson.toJsonTree(listOf(0)))
                add("filename", gson.toJsonTree(listOf(filename)))
                addProperty("uin", "0"); addProperty("loginflag", 0)
                addProperty("platform", "23"); addProperty("h5queryversion", 1)
                addProperty("nettype", ""); addProperty("format", "json")
                addProperty("inCharset", "utf-8"); addProperty("outCharset", "utf-8")
                addProperty("notice", 0); addProperty("needNewCode", 0)
                addProperty("bitrate", 0); addProperty("quality", prefix)
            }
            val root = qqGet("req_0" to req("music.vkey.GetVkey", "UrlGetVkey", param))
            val payload = root.optObj("req_0").optObj("data")
            val purl = payload.optArr("midurlinfo").optObjAt(0).str("purl")
            if (purl.isBlank()) continue
            val hosts = payload.optArr("sip")?.map { it.optStr() }?.filter { it.isNotBlank() }
                ?.ifEmpty { sip } ?: sip
            val raw = if (purl.startsWith("http")) purl
            else (hosts.firstOrNull() ?: "https://isure.stream.qqmusic.qq.com/") + purl
            return MusicPlaySource(https(raw), "qq", quality)
        }
        return null
    }

    private data class HiSong(
        val mediaId: String, val name: String, val artist: String, val time: String,
        val sign: String, val format: String, val bitrate: String,
    )

    private data class HiCand(val score: Int, val song: HiSong)

    /**
     * 无损站新接口（v7 前端）：
     * 搜索：platform=myhkw & type=kw（旧 platform=kuwo 已弃用，会返回「来源站 K 接口：搜索失败」）
     * 取流：platform=myhkw & songid=media_id（myhkw:kw:xxx），sign/time/format/bitrate 必填
     *
     * 匹配规则：标题必须命中（完全相同 10 分 / 互相包含 4 分），标题对不上的结果直接丢弃，
     * 避免 QQ 解析失败时兜底播成一首完全无关的歌；再看歌手是否吻合加分。
     * 同一首歌可能有多个音质/条目，按分数排序后依次尝试取流，首选失败自动换下一条。
     */
    private suspend fun hiPlayUrl(track: MusicTrack): MusicPlaySource? {
        val keyword = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ")
        if (keyword.isBlank()) return null
        val searchText = obj(postForm(
            "https://flac.music.hi.cn/ajax.php?act=search",
            mapOf("platform" to "myhkw", "type" to "kw", "keyword" to keyword, "page" to "1", "size" to "20"),
        )) ?: return null
        if (searchText.optInt("code", -1) != 0) return null
        val list = searchText.optObj("data").optArr("list") ?: return null
        val norm = { s: String -> s.lowercase().replace(Regex("[\\s_\\-（）()【】\\[\\]·.，,。！!？?]"), "") }
        val titleNorm = norm(track.title)
        val artistParts = track.artist.split('/', '&', '、', ',').map { norm(it) }.filter { it.isNotBlank() }
        val candidates = mutableListOf<HiCand>()
        list.forEach { el ->
            val o = el.objOrNull() ?: return@forEach
            val mediaId = o.str("media_id").ifBlank { o.str("id") }
            if (mediaId.isBlank()) return@forEach
            val name = o.str("name")
            val artist = o.str("artist")
            val n = norm(name)
            val titleScore = when {
                n == titleNorm -> 10
                titleNorm.isNotBlank() && (n.contains(titleNorm) || titleNorm.contains(n)) -> 4
                else -> 0
            }
            if (titleScore == 0) return@forEach
            val artistNorm = norm(artist)
            val artistScore = when {
                artistParts.isEmpty() || artistNorm.isBlank() -> 0
                artistParts.any { it == artistNorm } -> 6
                artistParts.any { artistNorm.contains(it) || it.contains(artistNorm) } -> 2
                else -> 0
            }
            val minfo = o.optArr("minfo")?.mapNotNull { it.objOrNull() }.orEmpty()
            if (minfo.isEmpty()) return@forEach
            val time = o.str("time").ifBlank { "0" }
            val sign = o.str("sign")
            // 每条可用音质都作为候选：优先无损，其次 320k/更高码率 mp3
            minfo.sortedByDescending { m ->
                val f = m.str("format")
                val br = m.str("bitrate").toIntOrNull() ?: 0
                when {
                    f == "flac" -> 3
                    br >= 320 -> 2
                    else -> 1
                }
            }.forEach { m ->
                candidates += HiCand(
                    score = titleScore + artistScore,
                    song = HiSong(
                        mediaId = mediaId, name = name, artist = artist, time = time, sign = sign,
                        format = m.str("format").ifBlank { "mp3" },
                        bitrate = m.str("bitrate"),
                    ),
                )
            }
        }
        if (candidates.isEmpty()) return null
        // 按匹配分数降序尝试（同分内保持上面排好的音质优先顺序），高分取流失败时继续试次高分
        candidates.sortedByDescending { it.score }
            .distinctBy { it.song.mediaId + "|" + it.song.format + "|" + it.song.bitrate }
            .take(6)
            .forEach { cand ->
                coroutineContext.ensureActive()
                val song = cand.song
                val resText = obj(postForm(
                    "https://flac.music.hi.cn/ajax.php?act=getUrl",
                    mapOf(
                        "platform" to "myhkw", "songid" to song.mediaId, "format" to song.format,
                        "bitrate" to song.bitrate, "time" to song.time, "sign" to song.sign,
                    ),
                )) ?: return@forEach
                if (resText.optInt("code", -1) != 0) return@forEach
                val url = resText.optObj("data").str("url")
                if (url.isBlank()) return@forEach
                val quality = when {
                    song.format == "flac" || url.contains("/M800") || url.contains("F000") -> "无损/HQ"
                    song.bitrate.toIntOrNull()?.let { it >= 320 } == true -> "HQ"
                    else -> "标准"
                }
                return MusicPlaySource(https(url), "kwood", quality)
            }
        return null
    }

    /**
     * 获取 MV 播放地址（gosrf.Stream.MvUrlProxy / GetMvUrls）：
     * data[vid].mp4[] 倒序取最高清晰度，freeflow_url 最后一项通常是完整的 https 直链；
     * 若只有域名 + 路径则拼接，再退回 item.url。
     */
    suspend fun mvUrl(vid: String): String? = withContext(Dispatchers.IO) {
        if (vid.isBlank()) return@withContext null
        mvUrlCache[vid]?.let { return@withContext it }
        val param = JsonObject().apply {
            add("vids", gson.toJsonTree(listOf(vid)))
            addProperty("request_typet", 10001)
        }
        val root = qqGet("getMvUrl" to req("gosrf.Stream.MvUrlProxy", "GetMvUrls", param))
        val byVid = root.optObj("getMvUrl").optObj("data").optObj(vid)
        val mp4 = byVid.optArr("mp4")
        var url: String? = null
        if (mp4 != null) {
            for (i in mp4.size() - 1 downTo 0) {
                val item = mp4.optObjAt(i) ?: continue
                val freeflow = item.optArr("freeflow_url")
                if (freeflow != null && freeflow.size() > 0) {
                    val last = freeflow.optStrAt(freeflow.size() - 1)
                    if (last.startsWith("http")) {
                        url = https(last)
                        break
                    }
                    val host = freeflow.optStrAt(0)
                    if (host.startsWith("http") && last.isNotBlank()) {
                        val candidate = host.trimEnd('/') + "/" + last.trimStart('/')
                        if (candidate.startsWith("http")) {
                            url = https(candidate)
                            break
                        }
                    }
                }
                val direct = item.str("url")
                if (direct.startsWith("http")) {
                    url = https(direct)
                    break
                }
            }
        }
        Log.d(TAG, "mvUrl [$vid] -> ${if (url.isNullOrBlank()) "none" else "ok"}")
        if (url != null) mvUrlCache[vid] = url
        url
    }

    /** 兜底补齐旧版持久化歌曲缺失的 albumMid / singerMid */
    suspend fun trackMids(songId: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val d = trackDetails(listOf(songId))[songId] ?: return@withContext "" to ""
        d.optObj("album").str("mid") to singerMidOf(d)
    }

    /**
     * 专辑详情 + 曲目列表（对应极简TV Album.tsx）：
     * req_0 = AlbumInfoServer.GetAlbumDetail，req_1 = AlbumSongList.GetAlbumSongList
     */
    suspend fun albumDetail(albumMid: String): MusicCatalogPage? = withContext(Dispatchers.IO) {
        if (albumMid.isBlank()) return@withContext null
        catalogCache["album_$albumMid"]?.let { return@withContext it }
        val param0 = JsonObject().apply { addProperty("albumMid", albumMid) }
        val param1 = JsonObject().apply {
            addProperty("albumMid", albumMid); addProperty("begin", 0)
            addProperty("num", 100); addProperty("order", 2)
        }
        val root = qqGet(
            "req_0" to req("music.musichallAlbum.AlbumInfoServer", "GetAlbumDetail", param0),
            "req_1" to req("music.musichallAlbum.AlbumSongList", "GetAlbumSongList", param1),
        ) ?: return@withContext null
        val d0 = root.optObj("req_0").optObj("data") ?: return@withContext null
        val d1 = root.optObj("req_1").optObj("data")
        val basic = d0.optObj("basicInfo")
        val singers = d0.optObj("singer").optArr("singerList")
        val singerNames = singers?.mapNotNull { it.objOrNull().str("name")?.takeIf { it.isNotBlank() } }
            ?.joinToString(" / ").orEmpty()
        val firstSingerMid = singers.optObjAt(0).str("mid")
        val coverId = basic.str("pmid").ifBlank { basic.str("albumMid").ifBlank { albumMid } }
        val songs = d1.optArr("songList")?.mapNotNull { el ->
            songFromSearch(el.objOrNull().optObj("songInfo") ?: return@mapNotNull null)
        }.orEmpty()
        val meta = listOfNotNull(
            basic.str("publishDate").takeIf { it.isNotBlank() }?.let { "发行：$it" },
            basic.str("genre").takeIf { it.isNotBlank() }?.let { "流派：$it" },
        )
        val page = MusicCatalogPage(
            mid = albumMid,
            title = basic.str("albumName").ifBlank { "专辑详情" },
            subtitle = singerNames,
            coverUrl = "https://y.gtimg.cn/music/photo_new/T002R300x300M000$coverId.jpg",
            meta = meta,
            desc = basic.str("desc").trim(),
            songSum = d1.optInt("totalNum").takeIf { it > 0 } ?: songs.size,
            songs = songs,
            singerMid = firstSingerMid,
            actionText = "播放全部",
            sectionTitle = "曲目",
            isSinger = false,
        )
        if (songs.isNotEmpty()) catalogCache["album_$albumMid"] = page
        page
    }

    /**
     * 歌手详情 + 热门歌曲（对应极简TV Singer.tsx）：
     * req_0 = SingerInfoInter.GetSingerDetail，req_1 = song_list_server.GetSingerSongList
     */
    suspend fun singerDetail(singerMid: String): MusicCatalogPage? = withContext(Dispatchers.IO) {
        if (singerMid.isBlank()) return@withContext null
        catalogCache["singer_$singerMid"]?.let { return@withContext it }
        val param0 = JsonObject().apply {
            add("singer_mids", gson.toJsonTree(listOf(singerMid)))
            addProperty("groupSong", 1); addProperty("groupAlbum", 1)
            addProperty("wikiCnt", 1); addProperty("songCnt", 3); addProperty("albumCnt", 1)
        }
        val param1 = JsonObject().apply {
            addProperty("singerMid", singerMid); addProperty("begin", 0)
            addProperty("num", 50); addProperty("order", 1)
        }
        val root = qqGet(
            "req_0" to req("music.musichallSinger.SingerInfoInter", "GetSingerDetail", param0),
            "req_1" to req("musichall.song_list_server", "GetSingerSongList", param1),
        ) ?: return@withContext null
        val d0 = root.optObj("req_0").optObj("data") ?: return@withContext null
        val d1 = root.optObj("req_1").optObj("data")
        val singer = d0.optArr("singer_list").optObjAt(0)
        val basic = singer.optObj("basic_info")
        val ex = singer.optObj("ex_info")
        val picMid = basic.str("singer_pmid")
            .ifBlank { basic.str("singer_mid").ifBlank { singerMid } }
        val pic = singer.optObj("pic").str("pic")
        val coverUrl = pic.ifBlank { "https://y.gtimg.cn/music/photo_new/T001R300x300M000$picMid.jpg" }
        val songs = d1.optArr("songList")?.mapNotNull { el ->
            songFromSearch(el.objOrNull().optObj("songInfo") ?: return@mapNotNull null)
        }.orEmpty()
        val songSum = d1.optInt("totalNum").takeIf { it > 0 } ?: songs.size
        val page = MusicCatalogPage(
            mid = singerMid,
            title = basic.str("name").ifBlank { "歌手详情" },
            subtitle = if (songSum > 0) "歌曲：$songSum 首" else "",
            coverUrl = coverUrl,
            meta = emptyList(),
            desc = singer.str("wiki").ifBlank { ex.str("desc") }.trim(),
            songSum = songSum,
            songs = songs,
            singerMid = singerMid,
            actionText = "播放热门",
            sectionTitle = "热门歌曲",
            isSinger = true,
        )
        if (songs.isNotEmpty()) catalogCache["singer_$singerMid"] = page
        page
    }

    /**
     * 首页推荐歌单（免登录）：PlaylistSquare.GetRecommendFeed。
     * 这个接口当前最多给两页（约 50 条），首页取前 limit 条做横向卡片。
     */
    suspend fun recommendPlaylists(limit: Int = 10): List<MusicPlaylist> = withContext(Dispatchers.IO) {
        val param = JsonObject().apply {
            addProperty("From", 0)
            addProperty("Size", limit)
        }
        val root = qqGet("req_0" to req("music.playlist.PlaylistSquare", "GetRecommendFeed", param))
        val list = root.optObj("req_0").optObj("data").optArr("List")
            ?: return@withContext emptyList()
        list.mapNotNull { el ->
            val basic = el.objOrNull().optObj("Playlist").optObj("basic")
                ?: return@mapNotNull null
            val tid = basic.str("tid").trim()
            val title = basic.str("title").trim()
            if (tid.isBlank() || title.isBlank()) return@mapNotNull null
            val cover = basic.optObj("cover").let { c ->
                listOf("medium_url", "small_url", "big_url")
                    .map { c.str(it) }.firstOrNull { it.isNotBlank() }
            }.orEmpty()
            val tags = basic.optArr("v_tag")?.mapNotNull { t ->
                t.objOrNull().str("name")?.takeIf { it.isNotBlank() }
            }.orEmpty()
            MusicPlaylist(
                id = tid,
                title = title,
                coverUrl = https(cover),
                creator = basic.optObj("creator").str("nick"),
                desc = basic.str("desc").trim(),
                songCount = basic.optInt("song_cnt"),
                playCount = basic.optLong("play_cnt"),
                tags = tags,
            )
        }
    }

    /**
     * 首页精选 MV（免登录）：MvService.MvInfoProServer.GetAllocMvInfo。
     * order=0 为综合推荐序；返回 vid / 标题 / 歌手 / 16:9 封面 / 播放量。
     */
    suspend fun recommendMvs(limit: Int = 30): List<MusicMv> = withContext(Dispatchers.IO) {
        val param = JsonObject().apply {
            addProperty("area", 15); addProperty("version", 7)
            addProperty("order", 0); addProperty("start", 0); addProperty("size", limit)
        }
        val root = qqGet("req_0" to req("MvService.MvInfoProServer", "GetAllocMvInfo", param))
        val list = root.optObj("req_0").optObj("data").optArr("list")
            ?: return@withContext emptyList()
        list.mapNotNull { el ->
            val o = el.objOrNull() ?: return@mapNotNull null
            val vid = o.str("vid").trim()
            val title = o.str("title").trim()
            if (vid.isBlank() || title.isBlank()) return@mapNotNull null
            val artists = o.optArr("singers")?.mapNotNull { s ->
                s.objOrNull().str("name")?.trim()?.takeIf { it.isNotBlank() }
            }.orEmpty()
            val cover = https(o.str("picurl").trim())
                .ifBlank { "https://y.gtimg.cn/music/photo_new/T015R640x360M000$vid.jpg" }
            MusicMv(
                vid = vid,
                title = title,
                artist = artists.joinToString("/").ifBlank { o.str("singername") },
                coverUrl = cover,
                playCount = o.optLong("playcnt"),
            )
        }
    }

    /**
     * 歌单详情 + 歌曲列表（免登录）：DissInfo.CgiGetDiss。
     * 返回结构与搜索单曲一致，直接复用 songFromSearch 解析。
     */
    suspend fun playlistDetail(
        songlistId: String,
        fallbackTitle: String = "",
        fallbackCreator: String = "",
    ): MusicCatalogPage? = withContext(Dispatchers.IO) {
        val id = songlistId.toLongOrNull() ?: return@withContext null
        catalogCache["playlist_$songlistId"]?.let { return@withContext it }
        val param = JsonObject().apply {
            addProperty("disstid", id)
            addProperty("dirid", 0)
            addProperty("tag", true)
            addProperty("song_begin", 0)
            addProperty("song_num", 100)
            addProperty("userinfo", true)
            addProperty("orderlist", true)
            addProperty("onlysonglist", false)
        }
        val root = qqGet("req_0" to req("music.srfDissInfo.DissInfo", "CgiGetDiss", param))
        val data = root.optObj("req_0").optObj("data") ?: return@withContext null
        val info = data.optObj("dirinfo")
        val songs = data.optArr("songlist")?.mapNotNull { el ->
            el.objOrNull()?.let(::songFromSearch)
        }.orEmpty()
        val cover = info.str("picurl")
        val creator = info.str("host_nick").ifBlank { fallbackCreator }
        val meta = buildList {
            val total = info.optInt("songnum", songs.size)
            if (total > 0) add("歌曲：$total 首")
            val listenNum = info.optLong("listennum")
            if (listenNum > 0) {
                val text = when {
                    listenNum >= 100_000_000 -> String.format("%.1f亿", listenNum / 100_000_000f)
                    listenNum >= 10_000 -> "${listenNum / 10_000}万"
                    else -> "$listenNum"
                }
                add("播放：$text")
            }
        }
        val page = MusicCatalogPage(
            mid = songlistId,
            title = info.str("title").ifBlank { fallbackTitle }.ifBlank { "歌单详情" },
            subtitle = creator,
            coverUrl = https(cover),
            meta = meta,
            desc = info.str("desc").trim(),
            songSum = songs.size,
            songs = songs,
            actionText = "播放全部",
            sectionTitle = "歌曲",
            isPlaylist = true,
        )
        if (songs.isNotEmpty()) catalogCache["playlist_$songlistId"] = page
        page
    }

    companion object {
        private const val TAG = "MusicRepo"
        private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/122.0 Safari/537.36"
    }
}

/** 安全 JSON 访问：字段缺失、null 或类型不符时返回默认值，不让单个坏字段毁掉整页/整榜 */
private fun JsonElement?.objOrNull(): JsonObject? = this?.takeIf { it.isJsonObject }?.asJsonObject
private fun JsonElement?.arrOrNull(): JsonArray? = this?.takeIf { it.isJsonArray }?.asJsonArray
private fun JsonElement?.optStr(): String = this?.takeIf { !it.isJsonNull }
    ?.let { runCatching { it.asString }.getOrNull() }.orEmpty()
private fun JsonElement?.optInt(fallback: Int = 0): Int = this?.takeIf { !it.isJsonNull }
    ?.let { runCatching { it.asInt }.getOrNull() } ?: fallback
private fun JsonElement?.optLong(fallback: Long = 0L): Long = this?.takeIf { !it.isJsonNull }
    ?.let { runCatching { it.asLong }.getOrNull() } ?: fallback

private fun JsonObject?.optObj(key: String): JsonObject? = this?.get(key).objOrNull()
private fun JsonObject?.optArr(key: String): JsonArray? = this?.get(key).arrOrNull()
private fun JsonObject?.optInt(key: String, fallback: Int = 0): Int = this?.get(key).optInt(fallback)
private fun JsonObject?.optLong(key: String, fallback: Long = 0L): Long = this?.get(key).optLong(fallback)
private fun JsonArray?.optObjAt(index: Int): JsonObject? =
    this?.takeIf { index in 0 until it.size() }?.get(index).objOrNull()
private fun JsonArray?.optStrAt(index: Int): String =
    this?.takeIf { index in 0 until it.size() }?.get(index).optStr().orEmpty()

private fun JsonObject?.str(key: String): String = this?.get(key).optStr().orEmpty()
