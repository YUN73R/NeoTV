package com.neotv.demo.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.neotv.demo.config.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * App 内自更新管理器：
 * - 从 Gitee 的 version.json 读取最新版本信息
 * - 下载 APK 到 cacheDir/update（带进度回调）
 * - 通过 FileProvider 调起系统安装器，全程不打开浏览器
 *
 * version.json 格式（放在 Gitee 仓库，raw 直链）：
 * {
 *   "versionCode": 2,
 *   "versionName": "0.2.0",
 *   "apkUrl": "app-release.apk",       // 相对路径则相对 version.json 所在目录；也可写完整 URL
 *   "changelog": "1. 新功能\n2. 修复问题"
 * }
 */
class UpdateManager(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    data class UpdateInfo(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val changelog: String,
    )

    /** 拉取版本信息；失败返回 null（调用方给出提示） */
    suspend fun checkUpdate(infoUrl: String): UpdateInfo? = withContext(Dispatchers.IO) {
        if (infoUrl.isBlank()) return@withContext null
        try {
            val request = Request.Builder().url(infoUrl)
                .header("User-Agent", "NeoTV")
                .build()
            val text = client.newCall(request).execute().use {
                if (!it.isSuccessful) return@withContext null
                it.body?.string()
            } ?: return@withContext null
            val json = JSONObject(text)
            val code = json.optInt("versionCode", 0)
            val name = json.optString("versionName").trim()
            val rawApkUrl = json.optString("apkUrl").trim()
            if (code <= 0 || rawApkUrl.isBlank()) return@withContext null
            // apkUrl 支持相对路径：相对 version.json 所在目录解析
            val apkUrl = if (rawApkUrl.startsWith("http", ignoreCase = true)) {
                rawApkUrl
            } else {
                val base = infoUrl.substringBeforeLast('/')
                "$base/$rawApkUrl"
            }
            UpdateInfo(code, name.ifBlank { "v$code" }, apkUrl, json.optString("changelog").trim())
        } catch (e: Exception) {
            Log.w("NeoTVUpdate", "check failed: ${e.message}")
            null
        }
    }

    /**
     * 下载 APK 并调起安装。onProgress 回调 (0..100)。
     * 返回是否成功调起安装（下载失败返回 false）。
     */
    suspend fun downloadAndInstall(
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "update").apply { mkdirs() }
            val apk = File(dir, "neotv-update.apk")
            if (apk.exists()) apk.delete()
            val request = Request.Builder().url(info.apkUrl).header("User-Agent", "NeoTV").build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext false
                val body = response.body ?: return@withContext false
                val total = body.contentLength()
                var downloaded = 0L
                var lastProgress = -1
                body.byteStream().use { input ->
                    FileOutputStream(apk).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val p = (downloaded * 100 / total).toInt().coerceIn(0, 100)
                                if (p != lastProgress) {
                                    lastProgress = p
                                    withContext(Dispatchers.Main) { onProgress(p) }
                                }
                            }
                        }
                    }
                }
            }
            if (!apk.exists() || apk.length() < 1024) return@withContext false
            withContext(Dispatchers.Main) { onProgress(100) }
            installApk(apk)
            true
        } catch (e: Exception) {
            Log.w("NeoTVUpdate", "download failed: ${e.message}")
            false
        }
    }

    /** 通过 FileProvider 把 APK 交给系统安装器 */
    private fun installApk(apk: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
