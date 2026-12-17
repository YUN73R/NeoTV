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

/**
 * 直播频道源：解析 m3u/m3u8 播放列表。
 * 默认提供一组公开测试频道（明确授权/公开测试用途）；
 * 用户可在设置页填自己的 m3u 地址替换。
 */
class LiveRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
) {
    /** 加载频道：有自定义 m3u 就解析它，否则用内置公开测试频道 */
    suspend fun loadChannels(customM3uUrl: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (customM3uUrl.isNotBlank()) {
            val remote = parseM3u(customM3uUrl)
            if (remote.isNotEmpty()) return@withContext remote
        }
        DEFAULT_CHANNELS
    }

    private fun parseM3u(url: String): List<MediaItem> {
        return try {
            val request = Request.Builder().url(url)
                .header("User-Agent", AppConfig.UA).build()
            val text = client.newCall(request).execute().use {
                if (!it.isSuccessful) return emptyList()
                it.body?.string()
            } ?: return emptyList()

            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val channels = mutableListOf<MediaItem>()
            var name: String? = null
            var logo: String? = null
            for (line in lines) {
                when {
                    line.startsWith("#EXTINF:") -> {
                        // #EXTINF:-1 tvg-logo="..." ,频道名
                        name = line.substringAfterLast(",").trim().ifBlank { null }
                        logo = Regex("tvg-logo=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                    }
                    line.startsWith("#") -> Unit
                    line.startsWith("http") -> {
                        if (name != null) {
                            channels.add(
                                MediaItem(
                                    id = "live_${channels.size}",
                                    title = name!!,
                                    subtitle = "自定义频道",
                                    kind = MediaKind.LIVE,
                                    sourceUrl = line,
                                    posterUrl = logo.orEmpty(),
                                    category = "直播",
                                )
                            )
                            name = null
                            logo = null
                        }
                    }
                }
            }
            Log.d("NeoTVNet", "parsed ${channels.size} channels from m3u")
            channels
        } catch (e: Exception) {
            Log.w("NeoTVNet", "m3u parse failed: ${e.message}")
            emptyList()
        }
    }

    companion object {
        /** 公开测试流：国内网络可直连的 HLS / MP4 示例流，仅用于验证直播播放链路 */
        val DEFAULT_CHANNELS = listOf(
            MediaItem("live_test_1", "HLS 演示台", "公开测试流 · 国内 CDN", MediaKind.LIVE,
                AppConfig.DEMO_HLS, "直播"),
            MediaItem("live_test_2", "HLS 备用台", "公开测试流 · 多码率", MediaKind.LIVE,
                AppConfig.DEMO_HLS_2, "直播"),
            MediaItem("live_test_3", "MP4 点播台", "公开测试流 · MP4", MediaKind.LIVE,
                AppConfig.DEMO_MP4, "直播"),
        )
    }
}
