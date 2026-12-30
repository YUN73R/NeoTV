package com.neotv.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.neotv.app.config.AppConfig
import com.neotv.app.data.NetClient

/**
 * 全局图片加载入口：Coil 2.6 通过 Application 实现 [ImageLoaderFactory] 创建唯一 ImageLoader。
 *
 * 只影响图片请求，不碰接口 JSON、m3u8 播放或直播流：
 * - 复用 NetClient 的连接池与线程，避免另起一套网络栈；
 * - 仅对豆瓣图床（doubanio.com）注入 Referer / UA，其余域名保持原请求头不变，
 *   避免把豆瓣 Referer 带给 QQ 音乐或第三方封面服务器。
 */
class NeoTVApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        val imageHttpClient = NetClient.forApi(connectMs = 10_000L, readMs = 15_000L)
            .newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                if (host == "doubanio.com" || host.endsWith(".doubanio.com")) {
                    chain.proceed(
                        request.newBuilder()
                            .header("Referer", AppConfig.DOUBAN_REFERER)
                            .header("User-Agent", AppConfig.UA)
                            .build(),
                    )
                } else {
                    chain.proceed(request)
                }
            }
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .build()
    }
}
