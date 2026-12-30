package com.neotv.app.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 全局共享的 OkHttp 基础客户端：连接池、Dispatcher（线程池）与 DNS 只保留一份。
 * 各数据源的超时策略不同，用 [forApi] 基于共享实例 newBuilder() 派生轻量副本，
 * 只覆盖超时参数，底层连接池与线程仍然复用，避免每个仓库各建一套网络线程。
 */
object NetClient {
    private val base: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun forApi(
        connectMs: Long = 10_000L,
        readMs: Long = 15_000L,
        callMs: Long = 0L, // 0 = 不限制，与 OkHttp 默认一致
    ): OkHttpClient = base.newBuilder()
        .connectTimeout(connectMs, TimeUnit.MILLISECONDS)
        .readTimeout(readMs, TimeUnit.MILLISECONDS)
        .callTimeout(callMs, TimeUnit.MILLISECONDS)
        .build()
}
