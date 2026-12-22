package com.neotv.app.data

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.neotv.app.model.LyricLine
import com.neotv.app.model.MusicPlaySource
import com.neotv.app.model.MusicRank
import com.neotv.app.model.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * 音乐数据源：
 * - 歌曲搜索/榜单/歌词走 QQ 音乐网页接口（游客态，不登录）
 * - 免费歌曲：QQ 音乐 vkey 直接取播放地址
 * - QQ 音乐只给试听/取不到完整地址的歌曲：用 flac.music.hi.cn 按「歌名 + 歌手」
 *   搜索最匹配的一条，再从该站取无损/高码率直链（无需登录）
 */
class MusicRepository {
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun get(url: String, referer: String? = null): String? = try {
        val builder = Request.Builder().url(url).header("User-Agent", UA)
        if (referer != null) builder.header("Referer", referer)
        client.newCall(builder.build()).execute().use { it.body?.string() }
    } catch (e: Exception) {
        Log.w(TAG, "GET failed: ${e.message}")
        null
    }

    private fun postJson(url: String, body: String, referer: String? = null): String? = try {
        val builder = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json; charset=UTF-8")
        if (referer != null) builder.header("Referer", referer)
        client.newCall(builder.post(body.toRequestBody("application/json".toMediaType())).build())
            .execute().use { it.body?.string() }
    } catch (e: Exception) {
        Log.w(TAG, "POST failed: ${e.message}")
        null
    }

    private fun postForm(url: String, params: Map<String, String>): String? = try {
        val form = FormBody.Builder().apply { params.forEach { (k, v) -> add(k, v) } }.build()
        val request = Request.Builder().url(url).header("User-Agent", UA)
            .header("Referer", "https://flac.music.hi.cn/").post(form).build()
        client.newCall(request).execute().use { it.body?.string() }
    } catch (e: Exception) {
        Log.w(TAG, "FORM failed: ${e.message}")
        null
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

    private fun qqGet(vararg reqs: Pair<String, JsonObject>): JsonObject? {
        val data = JsonObject().apply { add("comm", comm()); reqs.forEach { add(it.first, it.second) } }
        val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?format=json&data=" +
            URLEncoder.encode(data.toString(), "UTF-8")
        return obj(get(url, "https://y.qq.com/"))
    }

    private fun req(module: String, method: String, param: JsonObject): JsonObject =
        JsonObject().apply { addProperty("module", module); addProperty("method", method); add("param", param) }

    private fun songFromSearch(song: JsonObject): MusicTrack? {
        val id = song.get("id")?.asString?.takeIf { it != "0" } ?: return null
        val title = song.str("title").ifBlank { song.str("name") }
        if (title.isBlank()) return null
        val singer = song.getAsJsonArray("singer")?.firstOrNull()?.asJsonObject?.str("name")
            ?: song.str("singerName")
        val album = song.getAsJsonObject("album")
        val pmid = album?.str("pmid").orEmpty()
        return MusicTrack(
            id = id, title = title, artist = singer.orEmpty(), album = album?.str("name").orEmpty(),
            coverUrl = if (pmid.isNotBlank()) "https://y.gtimg.cn/music/photo_new/T002R300x300M000${pmid}.jpg" else "",
            durationSec = song.get("interval")?.asInt ?: 0,
            mid = song.str("mid"),
        )
    }

    /** QQ 音乐搜索（游客态） */
    suspend fun search(keyword: String): List<MusicTrack> = withContext(Dispatchers.IO) {
        val param = JsonObject().apply {
            addProperty("query", keyword); addProperty("page_num", 1)
            addProperty("num_per_page", 40); addProperty("search_type", 0)
            addProperty("remoteplace", "txt.mqq.all"); addProperty("searchid", System.currentTimeMillis().toString())
        }
        val body = JsonObject().apply {
            add("comm", comm())
            add("req_0", req("music.search.SearchCgiService", "DoSearchForQQMusicDesktop", param))
        }
        val root = obj(postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", body.toString(), "https://y.qq.com/"))
        val list = root?.getAsJsonObject("req_0")?.getAsJsonObject("data")
            ?.getAsJsonObject("body")?.getAsJsonObject("song")?.getAsJsonArray("list")
            ?: return@withContext emptyList()
        list.mapNotNull { runCatching { songFromSearch(it.asJsonObject) }.getOrNull() }
    }

    /** 榜单：topId 27=新歌榜，26=热歌榜；返回前 40 首 */
    suspend fun chart(topId: Int): List<MusicTrack> = withContext(Dispatchers.IO) {
        val param = JsonObject().apply {
            addProperty("topId", topId); addProperty("offset", 0); addProperty("num", 40)
        }
        val root = qqGet("req_0" to req("musicToplist.ToplistInfoServer", "GetDetail", param))
        val list = root?.getAsJsonObject("req_0")?.getAsJsonObject("data")
            ?.getAsJsonObject("data")?.getAsJsonArray("song") ?: return@withContext emptyList()
        list.mapNotNull { runCatching {
            val s = it.asJsonObject
            val id = s.get("songId")?.asString ?: return@runCatching null
            MusicTrack(
                id = id, title = s.str("title"), artist = s.str("singerName"),
                album = "", coverUrl = s.str("cover"),
                durationSec = 0, mid = "", rank = s.get("rank")?.asInt ?: 0,
            )
        }.getOrNull() }
    }

    /**
     * 真实榜单列表（旧项目 GetAll）：巅峰榜里的飙升/热歌/新歌等，
     * 每个带封面、标题、播放量、前 3 首歌。避免硬编码 topId 和自造标题。
     */
    suspend fun topList(): List<MusicRank> = withContext(Dispatchers.IO) {
        val root = qqGet("req_0" to req("music.musicToplist.Toplist", "GetAll", JsonObject()))
        val groups = root?.getAsJsonObject("req_0")?.getAsJsonObject("data")
            ?.getAsJsonArray("group") ?: return@withContext emptyList()
        val result = mutableListOf<MusicRank>()
        groups.forEach { g ->
            g.asJsonObject.getAsJsonArray("toplist")?.forEach { el ->
                val o = el.asJsonObject
                runCatching {
                    val topId = o.get("topId")?.asInt ?: return@runCatching
                    val title = o.str("title").ifBlank { return@runCatching }
                    val cover = (o.str("frontPicUrl").ifBlank { o.str("mbFrontPicUrl") })
                        .replace("http://", "https://") // Android 9+ 默认禁明文 http
                    val songs = (o.getAsJsonArray("song") ?: return@runCatching).mapNotNull { s ->
                        runCatching {
                            val so = s.asJsonObject
                            val id = so.get("songId")?.asString ?: return@runCatching null
                            MusicTrack(
                                id = id, title = so.str("title"), artist = so.str("singerName"),
                                coverUrl = so.str("cover").replace("http://", "https://"),
                                rank = so.get("rank")?.asInt ?: 0,
                            )
                        }.getOrNull()
                    }
                    result += MusicRank(
                        topId = topId, title = title, coverUrl = cover,
                        listenNum = o.get("listenNum")?.asLong ?: 0L,
                        updateTime = o.str("updateTime"), songs = songs,
                    )
                }
            }
        }
        result
    }

    /** QQ 音乐歌词（游客态可得完整歌词，包括 VIP 歌曲） */
    suspend fun lyrics(track: MusicTrack): List<LyricLine> = withContext(Dispatchers.IO) {
        val param = JsonObject().apply {
            addProperty("songId", track.id.toLongOrNull() ?: 0L)
            addProperty("crypt", 0); addProperty("lrc_t", 0)
            addProperty("qrc", 0); addProperty("qrc_t", 0)
            addProperty("roma", 0); addProperty("roma_t", 0)
            addProperty("trans", 0); addProperty("trans_t", 0)
            addProperty("needSingingAnnotations", false); addProperty("type", 1)
        }
        val root = qqGet("req_0" to req("music.musichallSong.PlayLyricInfo", "GetPlayLyricInfo", param))
        var lrc = root?.getAsJsonObject("req_0")?.getAsJsonObject("data")?.str("lyric").orEmpty()
        // 新版接口 crypt=0 返回 base64 明文
        if (lrc.isNotBlank() && !lrc.contains("[")) {
            lrc = runCatching {
                val bytes = android.util.Base64.decode(lrc, android.util.Base64.DEFAULT)
                String(bytes, Charsets.UTF_8)
            }.getOrDefault(lrc)
        }
        parseLrc(lrc)
    }

    private fun parseLrc(lrc: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        val regex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\](.*)")
        lrc.lineSequence().forEach { line ->
            val m = regex.find(line) ?: return@forEach
            val text = m.groupValues[4].trim()
            if (text.isBlank()) return@forEach
            val min = m.groupValues[1].toLongOrNull() ?: return@forEach
            val sec = m.groupValues[2].toLongOrNull() ?: return@forEach
            val frac = m.groupValues[3]
            val ms = if (frac.isBlank()) 0L else frac.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            result += LyricLine(min * 60000L + sec * 1000L + ms, text)
        }
        return result.sortedBy { it.timeMs }
    }

    /**
     * 解析播放地址：
     * 1) QQ 音乐游客 vkey 依次尝试 320k / 128k，成功即免费歌曲直链。
     * 2) 拿不到 purl（VIP / 无权限）→ 到无损站搜索最匹配条目，用它的时间+签名取直链。
     */
    suspend fun resolve(track: MusicTrack): MusicPlaySource? = withContext(Dispatchers.IO) {
        qqPlayUrl(track)?.let { return@withContext it }
        hiPlayUrl(track)
    }

    private fun qqPlayUrl(track: MusicTrack): MusicPlaySource? {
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
        val info = detail?.getAsJsonObject("req_0")?.getAsJsonObject("data")?.getAsJsonObject("track_info")
            ?: return null
        val songMid = info.str("mid").ifBlank { track.mid }
        val mediaMid = info.getAsJsonObject("file")?.str("media_mid").orEmpty()
        if (songMid.isBlank()) return null
        val sip = detail.getAsJsonObject("req_1")?.getAsJsonObject("data")
            ?.getAsJsonArray("sip")?.mapNotNull { runCatching { it.asString }.getOrNull() }.orEmpty()

        for (prefix in listOf("M800" to "HQ", "M500" to "标准")) {
            val fileMid = if (prefix.first == "M800" && mediaMid.isNotBlank()) mediaMid else songMid
            val filename = "${prefix.first}${fileMid}${fileMid}.mp3"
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
                addProperty("bitrate", 0); addProperty("quality", prefix.first)
            }
            val root = qqGet("req_0" to req("music.vkey.GetVkey", "UrlGetVkey", param))
            val payload = root?.getAsJsonObject("req_0")?.getAsJsonObject("data")
            val purl = payload?.getAsJsonArray("midurlinfo")?.firstOrNull()?.asJsonObject?.str("purl").orEmpty()
            if (purl.isBlank()) continue
            val hosts = payload?.getAsJsonArray("sip")?.mapNotNull { runCatching { it.asString }.getOrNull() }
                ?.ifEmpty { sip } ?: sip
            val url = if (purl.startsWith("http")) purl else (hosts.firstOrNull() ?: "https://isure.stream.qqmusic.qq.com/") + purl
            return MusicPlaySource(url, "qq", prefix.second)
        }
        return null
    }

    private data class HiSong(
        val id: String, val name: String, val artist: String, val time: String,
        val sign: String, val bitrate: String, val format: String,
    )

    private fun hiPlayUrl(track: MusicTrack): MusicPlaySource? {
        val keyword = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ")
        val searchText = obj(postForm(
            "https://flac.music.hi.cn/ajax.php?act=search",
            mapOf("platform" to "kuwo", "keyword" to keyword, "page" to "1", "size" to "20"),
        )) ?: return null
        val list = searchText.getAsJsonObject("data")?.getAsJsonArray("list") ?: return null
        val norm = { s: String -> s.lowercase().replace(Regex("[\\s_\\-（）()【】\\[\\]·.，,。！!？?]"), "") }
        val titleNorm = norm(track.title)
        val artistNorm = norm(track.artist)
        var best: Pair<Int, HiSong>? = null
        list.forEach { el ->
            val o = el.asJsonObject
            val id = o.get("id")?.asString ?: return@forEach
            val name = o.str("name")
            val artist = o.str("artist")
            val formats = o.getAsJsonArray("minfo")?.mapNotNull { runCatching { it.asJsonObject }.getOrNull() }
            val flat = formats?.firstOrNull { it.str("format") == "flac" }
                ?: formats?.maxByOrNull { it.get("bitrate")?.asInt ?: 0 }
                ?: return@forEach
            var score = 0
            val n = norm(name)
            if (n == titleNorm) score += 10
            else if (n.contains(titleNorm) || titleNorm.contains(n)) score += 4
            else if (titleNorm.isNotBlank() && abs(n.length - titleNorm.length) <= 2) score += 1
            if (artistNorm.isNotBlank() && norm(artist) == artistNorm) score += 6
            else if (artistNorm.isNotBlank() && norm(artist).contains(artistNorm)) score += 2
            val song = HiSong(
                id, name, artist,
                o.get("time")?.asString ?: "0",
                o.str("sign"),
                flat.get("bitrate")?.asString ?: "128",
                flat.str("format").ifBlank { "mp3" },
            )
            if (best == null || score > best!!.first) best = score to song
        }
        val song = best?.second ?: return null
        val resText = obj(postForm(
            "https://flac.music.hi.cn/ajax.php?act=getUrl",
            mapOf(
                "platform" to "kuwo", "songid" to song.id, "format" to song.format,
                "bitrate" to song.bitrate, "time" to song.time, "sign" to song.sign,
            ),
        )) ?: return null
        val url = resText.getAsJsonObject("data")?.str("url").orEmpty()
        if (url.isBlank()) return null
        val quality = when {
            song.format == "flac" -> "无损"
            song.bitrate.toIntOrNull()?.let { it >= 320 } == true -> "HQ"
            else -> "标准"
        }
        return MusicPlaySource(url, "kwood", quality)
    }

    companion object {
        private const val TAG = "MusicRepo"
        private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/122.0 Safari/537.36"
    }
}

private fun JsonObject.str(key: String): String =
    get(key)?.takeIf { !it.isJsonNull }?.asString ?: ""
