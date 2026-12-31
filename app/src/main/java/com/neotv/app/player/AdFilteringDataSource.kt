package com.neotv.app.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * 播放数据源包装层：只对 HLS 播放列表（.m3u8）文本做广告分片剔除，其余请求（ts 分片、mp4、mp3 等）原样透传。
 * 不改变请求次数、不经过本地代理，只在内存里删掉几行播放列表文本，对播放性能无可见影响。
 */
@OptIn(UnstableApi::class)
internal class AdFilteringDataSource(private val upstream: DataSource) : DataSource {

    private var playlistStream: ByteArrayInputStream? = null
    private var playlistUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        close()
        try {
            val length = upstream.open(dataSpec)
            val resolvedUri = upstream.uri ?: dataSpec.uri
            val contentType = upstream.responseHeaders["Content-Type"]?.firstOrNull().orEmpty()
            val likelyPlaylist =
                dataSpec.uri.toString().substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
                    contentType.contains("mpegurl", ignoreCase = true)
            if (!likelyPlaylist) return length

            val raw = readAll(upstream)
            upstream.close()

            val text = String(raw, Charsets.UTF_8)
            val filtered = runCatching { HlsAdFilter.filter(text) }.getOrNull()
            val bytes = if (filtered != null) filtered.toByteArray(Charsets.UTF_8) else raw
            playlistStream = ByteArrayInputStream(bytes)
            playlistUri = resolvedUri
            return bytes.size.toLong()
        } catch (e: IOException) {
            close()
            throw e
        } catch (e: RuntimeException) {
            close()
            throw IOException("AdFilteringDataSource open failed", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val stream = playlistStream ?: return upstream.read(buffer, offset, length)
        return stream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = playlistUri ?: upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        playlistStream = null
        playlistUri = null
        upstream.close()
    }

    private fun readAll(source: DataSource): ByteArray {
        val out = ByteArrayOutputStream(64 * 1024)
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = source.read(buf, 0, buf.size)
            if (n == -1) break
            if (n > 0) out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    class Factory(private val upstreamFactory: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = AdFilteringDataSource(upstreamFactory.createDataSource())
    }
}
