package com.neotv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.imageLoader
import com.neotv.app.config.AppConfig
import com.neotv.app.config.SourceSite
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Gold
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL

private enum class DiagStatus { Checking, Ok, Fail }

private data class DiagLine(
    val title: String,
    val detail: String,
    val status: DiagStatus = DiagStatus.Checking,
    val summary: String = "检测中…",
)

private data class ProbeResult(val ok: Boolean, val latencyMs: Long, val reason: String)

private data class SourceProbe(val name: String, val ok: Boolean, val latencyMs: Long)

/**
 * 设置页「网络诊断」弹层：并发检测豆瓣接口、更新服务、直播源与全部播放源（内置 + 自定义），
 * 结果只读展示，不参与列表焦点；底部提供重新检测、清除图片缓存与关闭。
 */
@Composable
internal fun NetworkDiagDialog(
    sources: List<SourceSite>,
    m3uUrl: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allSources = remember(sources) {
        (AppConfig.PLAY_SOURCES + sources).distinctBy { it.api.trimEnd('/').lowercase() }
    }
    val liveUrl = remember(m3uUrl) { m3uUrl.ifBlank { AppConfig.LIVE_PUBLIC_M3U } }

    var runTick by remember { mutableIntStateOf(0) }
    var lanIp by remember { mutableStateOf<String?>(null) }
    var apiLine by remember {
        mutableStateOf(DiagLine("影视信息接口", "豆瓣 Rexxar（m.douban.com）"))
    }
    var updateLine by remember {
        mutableStateOf(DiagLine("更新检查服务", "Gitee 版本清单（version.json）"))
    }
    var liveLine by remember {
        mutableStateOf(
            DiagLine(
                "直播源",
                liveUrl.removePrefix("https://").removePrefix("http://").take(72),
            )
        )
    }
    var sourcesLine by remember {
        mutableStateOf(DiagLine("播放源（内置 + 自定义）", "共 ${allSources.size} 个"))
    }
    var cacheTip by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(runTick) {
        apiLine = DiagLine("影视信息接口", "豆瓣 Rexxar（m.douban.com）")
        updateLine = DiagLine("更新检查服务", "Gitee 版本清单（version.json）")
        liveLine = DiagLine("直播源", liveUrl.removePrefix("https://").removePrefix("http://").take(72))
        sourcesLine = DiagLine("播放源（内置 + 自定义）", "共 ${allSources.size} 个")
        lanIp = withContext(Dispatchers.IO) { findLocalIpv4() }

        coroutineScope {
            launch {
                val r = probeUrl(
                    AppConfig.DOUBAN_BASE + "subject_collection/movie_weekly_best/items?start=0&count=1&items_only=1",
                    mapOf(
                        "User-Agent" to AppConfig.UA,
                        "Referer" to AppConfig.DOUBAN_REFERER,
                        "Accept" to "application/json",
                    ),
                )
                apiLine = apiLine.copy(
                    status = if (r.ok) DiagStatus.Ok else DiagStatus.Fail,
                    summary = if (r.ok) "可用 · ${r.latencyMs} ms" else "失败 · ${r.reason}",
                )
            }
            launch {
                val r = probeUrl(AppConfig.UPDATE_INFO_URL)
                updateLine = updateLine.copy(
                    status = if (r.ok) DiagStatus.Ok else DiagStatus.Fail,
                    summary = if (r.ok) "可用 · ${r.latencyMs} ms" else "失败 · ${r.reason}",
                )
            }
            launch {
                val r = probeUrl(liveUrl)
                liveLine = liveLine.copy(
                    status = if (r.ok) DiagStatus.Ok else DiagStatus.Fail,
                    summary = if (r.ok) "可用 · ${r.latencyMs} ms" else "失败 · ${r.reason}",
                )
            }
            launch {
                if (allSources.isEmpty()) return@launch
                val outcomes = allSources.map { site ->
                    async {
                        val r = probeUrl("${site.api.trimEnd('/')}/api.php/provide/vod/?ac=list")
                        SourceProbe(site.name, r.ok, r.latencyMs)
                    }
                }.awaitAll()
                val okOnes = outcomes.filter { it.ok }
                val failed = outcomes.filterNot { it.ok }
                val avg = if (okOnes.isEmpty()) 0L else okOnes.sumOf { it.latencyMs } / okOnes.size
                val detail = buildString {
                    append("共 ${outcomes.size} 个 · 可用 ${okOnes.size} 个")
                    if (okOnes.isNotEmpty()) append(" · 平均 ${avg} ms")
                    if (failed.isNotEmpty()) {
                        append("\n失败：")
                        append(failed.joinToString("、") { it.name }.take(80))
                    }
                }
                sourcesLine = sourcesLine.copy(
                    detail = detail,
                    status = if (okOnes.isNotEmpty()) DiagStatus.Ok else DiagStatus.Fail,
                    summary = if (failed.isEmpty()) "全部可用" else "可用 ${okOnes.size}/${outcomes.size}",
                )
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.64f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth()
                .clip(NovaDimens.ShapePanel)
                .background(Surface)
                .border(1.dp, Color.White.copy(alpha = 0.10f), NovaDimens.ShapePanel)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                Spacer(Modifier.width(8.dp))
                Text("网络诊断", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(
                    "检测接口与片源连通性 · 结果仅供参考",
                    color = TextSecondary, fontSize = 11.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("本机局域网 IP", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.width(10.dp))
                Text(
                    lanIp ?: "未获取到（请检查网络连接）",
                    color = if (lanIp != null) Gold else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (lanIp != null) FontWeight.Bold else FontWeight.Normal,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                DiagRow(apiLine)
                DiagRow(updateLine)
                DiagRow(liveLine)
                DiagRow(sourcesLine)
            }

            if (cacheTip != null) {
                Spacer(Modifier.height(8.dp))
                Text(cacheTip.orEmpty(), color = Gold, fontSize = 11.5.sp)
            }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DiagButton(
                    text = "重新检测",
                    primary = true,
                    isFocusTarget = true,
                    leftBoundary = true,
                    rightBoundary = false,
                    onClick = {
                        cacheTip = null
                        runTick++
                    },
                )
                Spacer(Modifier.width(12.dp))
                DiagButton(
                    text = "清除图片缓存",
                    primary = false,
                    isFocusTarget = false,
                    leftBoundary = false,
                    rightBoundary = false,
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    val loader = context.applicationContext.imageLoader
                                    loader.memoryCache?.clear()
                                    loader.diskCache?.clear()
                                }.isSuccess
                            }
                            cacheTip = if (ok) "已清除图片缓存，回到页面会重新加载封面" else "清除失败，请重试"
                        }
                    },
                )
                Spacer(Modifier.width(12.dp))
                DiagButton(
                    text = "关闭",
                    primary = false,
                    isFocusTarget = false,
                    leftBoundary = false,
                    rightBoundary = true,
                    onClick = onClose,
                )
            }
        }
    }
}

@Composable
private fun DiagRow(line: DiagLine) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceLight.copy(alpha = 0.34f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(line.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (line.detail.isNotBlank()) {
                Text(
                    line.detail, color = TextSecondary, fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        val color = when (line.status) {
            DiagStatus.Checking -> TextSecondary
            DiagStatus.Ok -> Gold
            DiagStatus.Fail -> Accent
        }
        Text(
            line.summary, color = color, fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold, maxLines = 1,
        )
    }
}

@Composable
private fun DiagButton(
    text: String,
    primary: Boolean,
    isFocusTarget: Boolean,
    leftBoundary: Boolean,
    rightBoundary: Boolean,
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = isFocusTarget,
        leftBoundary = leftBoundary,
        rightBoundary = rightBoundary,
        upBoundary = true,
        downBoundary = true,
        onFocused = {},
        onClick = onClick,
        shape = NovaDimens.ShapeAction,
        backgroundColor = if (primary) Accent else SurfaceLight.copy(alpha = 0.55f),
        focusedBackgroundColor = Accent,
        focusColor = Color.White,
        focusBorderEnabled = !primary,
        focusScale = TvFocus.SCALE_CONTROL,
        modifier = Modifier.height(38.dp),
    ) {
        Box(
            Modifier.fillMaxHeight().padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** 单次 HTTP 探测：2xx/3xx 视为可用，返回耗时（毫秒）与简要失败原因 */
private suspend fun probeUrl(
    url: String,
    headers: Map<String, String> = emptyMap(),
    timeoutMs: Int = 4000,
): ProbeResult = withContext(Dispatchers.IO) {
    val started = System.currentTimeMillis()
    var conn: HttpURLConnection? = null
    try {
        conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            if (headers["User-Agent"] == null) {
                setRequestProperty("User-Agent", AppConfig.CMS_UA)
            }
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val code = conn.responseCode
        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
        if (code in 200..399) ProbeResult(true, elapsed, "HTTP $code")
        else ProbeResult(false, elapsed, "HTTP $code")
    } catch (_: java.net.SocketTimeoutException) {
        ProbeResult(false, timeoutMs.toLong(), "超时")
    } catch (_: java.net.UnknownHostException) {
        ProbeResult(false, System.currentTimeMillis() - started, "域名解析失败")
    } catch (_: Exception) {
        ProbeResult(false, System.currentTimeMillis() - started, "连接失败")
    } finally {
        runCatching { conn?.disconnect() }
    }
}

/** 取电视当前局域网 IPv4（优先常见家用网段，避开回环与虚拟网卡） */
private fun findLocalIpv4(): String? {
    val candidates = ArrayList<Pair<Int, String>>()
    runCatching {
        for (ni in NetworkInterface.getNetworkInterfaces()) {
            if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
            for (addr in ni.inetAddresses) {
                if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                val ip = addr.hostAddress ?: continue
                val p = ip.split(".").mapNotNull { it.toIntOrNull() }
                if (p.size != 4) continue
                val priority = when {
                    p[0] == 192 && p[1] == 168 -> 0
                    p[0] == 10 -> 1
                    p[0] == 172 && p[1] in 16..31 -> 2
                    else -> 3
                }
                candidates.add(priority to ip)
            }
        }
    }
    return candidates.minByOrNull { it.first }?.second
}
