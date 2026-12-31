package com.neotv.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.config.AppConfig
import com.neotv.app.config.LiveSourceEntry
import com.neotv.app.config.SourceSite
import com.neotv.app.data.LiveSource
import com.neotv.app.data.UpdateManager
import com.neotv.app.focus.FocusBoundaryState
import com.neotv.app.lan.LanInputKind
import com.neotv.app.lan.LanInputServer
import com.neotv.app.lan.QrCode
import com.neotv.app.theme.TvFocus
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.Gold
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.NovaTheme
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 设置页：播放源管理（内置源只读展示 + 自定义源增删）、直播 m3u 地址。
 * 遥控器返回键返回，顶部不放返回按钮。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    sources: List<SourceSite>,
    liveSources: List<LiveSourceEntry> = emptyList(),
    m3uUrl: String,
    liveChannelCount: Int = 0,
    liveSource: LiveSource = LiveSource.BUILTIN,
    liveUpdatedAt: Long = 0L,
    liveRefreshing: Boolean = false,
    liveMessage: String? = null,
    onLiveMessageShown: () -> Unit = {},
    onRefreshLive: () -> Unit = {},
    onAddSource: (name: String, api: String) -> Unit,
    onRemoveSource: (key: String) -> Unit,
    /** 新增并立即切换到该直播源（name 名称，url 地址） */
    onM3uChange: (String, String) -> Unit,
    /** 切换到已保存的直播源（url 为空表示内置默认源） */
    onSelectLiveSource: (String) -> Unit = {},
    /** 删除已保存的直播源 */
    onRemoveLiveSource: (id: String) -> Unit = {},
    onThemeChange: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 顶部焦点区（主题卡）回到视野或继续按上键时，把页头平滑滚回顶部
    val topScroll = rememberTopScroll(listState)
    val keyboard = LocalSoftwareKeyboardController.current
    // 添加自定义播放源 / 修改直播 m3u 地址：都改成弹窗填写，不占用设置页列表焦点
    var showAdd by remember { mutableStateOf(false) }
    var showM3u by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "0.1.0" }
    }
    // 初始/恢复目标焦点只请求一次：主题卡滚出视口再回到组合时不能再次抢焦点，
    // 否则从下面往上翻（或鼠标滚轮上滑）会突然跳到最上面的主题卡并触发回顶。
    var initialFocusArmed by remember { mutableStateOf(true) }
    // 关于我们 / 检查更新：弹层状态（留在页面内，返回键优先关弹层）
    var showAbout by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateTag by remember { mutableStateOf<String?>(null) }
    var updateDownloadUrl by remember { mutableStateOf("") }
    var updateChangelog by remember { mutableStateOf("") }
    // 下载进度：-1 表示未在下载，0..100 为进度
    var downloadProgress by remember { mutableStateOf(-1) }
    var notice by remember { mutableStateOf<String?>(null) }
    val aboutCardRequester = remember { FocusRequester() }
    val updateCardRequester = remember { FocusRequester() }
    val diagCardRequester = remember { FocusRequester() }
    // 弹窗关闭后把焦点还给触发它的按钮
    val anchorRequester = remember { FocusRequester() }
    val m3uRequester = remember { FocusRequester() }

    fun restoreFocus(requester: FocusRequester) {
        scope.launch { delay(80); runCatching { requester.requestFocus() } }
    }
    val closeAddDialog: () -> Unit = {
        showAdd = false
        keyboard?.hide()
        restoreFocus(anchorRequester)
    }
    val closeM3uDialog: () -> Unit = {
        showM3u = false
        keyboard?.hide()
        restoreFocus(m3uRequester)
    }

    BackHandler {
        when {
            showAdd -> closeAddDialog()
            showM3u -> closeM3uDialog()
            showAbout -> {
                showAbout = false
                restoreFocus(aboutCardRequester)
            }
            showDiag -> {
                showDiag = false
                restoreFocus(diagCardRequester)
            }
            updateTag != null -> {
                updateTag = null
                restoreFocus(updateCardRequester)
            }
            else -> onBack()
        }
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2600)
            notice = null
        }
    }

    // 直播源刷新 / 切换结果提示：借页面自带的底部 toast 展示
    LaunchedEffect(liveMessage) {
        if (liveMessage != null) {
            notice = liveMessage
            onLiveMessageShown()
        }
    }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { notice = "没有可打开链接的应用" }
    }

    val updateManager = remember { UpdateManager(context) }

    fun checkForUpdates() {
        if (checkingUpdate) return
        val infoUrl = AppConfig.UPDATE_INFO_URL
        checkingUpdate = true
        scope.launch {
            val info = updateManager.checkUpdate(infoUrl)
            checkingUpdate = false
            if (info == null) {
                notice = "检查更新失败，请检查网络或更新地址"
                return@launch
            }
            val currentCode = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionCode
            }.getOrDefault(0)
            if (info.versionCode > currentCode) {
                updateTag = "v${info.versionName}"
                updateChangelog = info.changelog
                updateDownloadUrl = info.apkUrl
            } else {
                notice = "当前已是最新版本 v$appVersion"
            }
        }
    }

    fun startDownload() {
        if (downloadProgress >= 0) return
        val info = UpdateManager.UpdateInfo(
            versionCode = 0, versionName = "", apkUrl = updateDownloadUrl, changelog = "",
        )
        downloadProgress = 0
        scope.launch {
            val ok = updateManager.downloadAndInstall(info) { p -> downloadProgress = p }
            if (!ok) {
                downloadProgress = -1
                notice = "下载失败，请检查网络或 APK 地址"
            }
        }
    }

    // 输入框按返回键退出输入态时回到这里，而不是直接退出设置页。
    val returnToAnchor: () -> Unit = {
        val ok = runCatching { anchorRequester.requestFocus() }.isSuccess
        if (!ok) {
            // 锚点被 LazyColumn 滚出组合时，先滚回顶部再请求
            scope.launch {
                listState.scrollToItem(0)
                delay(150)
                runCatching { anchorRequester.requestFocus() }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        PaddedVerticalBringIntoView {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().verticalFocusFallback(listState),
            contentPadding = PaddingValues(start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "__header__") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                    Spacer(Modifier.width(9.dp))
                    Text("设置", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text("主题配色 · 播放源与直播配置", color = TextSecondary, fontSize = 12.5.sp)
                }
            }

            item(key = "__theme__") {
                val currentTheme = NovaTheme.currentId
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Gold))
                        Spacer(Modifier.width(8.dp))
                        Text("主题配色", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text("按确认键切换，立即生效并记住选择", color = TextSecondary, fontSize = 12.5.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    val themeRows = NovaTheme.presets.chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        themeRows.forEachIndexed { rowIndex, row ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEachIndexed { colIndex, palette ->
                                    val selected = currentTheme == palette.id
                                    FocusableItem(
                                        // 仅在初次进入时作为默认焦点，获焦后立即解除，避免滚出再进入组合时抢焦点
                                        isFocusTarget = initialFocusArmed && rowIndex == 0 && colIndex == 0,
                                        leftBoundary = colIndex == 0,
                                        rightBoundary = colIndex == row.lastIndex,
                                        upBoundary = rowIndex == 0,
                                        // 最后一行不能拦下键：下面还有添加按钮 / 表单项要能聚焦到
                                        downBoundary = false,
                                        onFocused = {
                                            initialFocusArmed = false
                                            if (rowIndex == 0) topScroll.scrollToTop()
                                        },
                                        // 最顶行再按上键：页面没在顶部就滚回顶部（含页头）
                                        onUpKey = if (rowIndex == 0) ({ topScroll.scrollToTop() }) else null,
                                        onClick = { onThemeChange(palette.id) },
                                        shape = NovaDimens.ShapeCard,
                                        backgroundColor = Surface.copy(alpha = 0.5f),
                                        focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
                                        restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                                        focusColor = palette.accent,
                                        focusScale = TvFocus.SCALE_BUTTON,
                                        modifier = Modifier.weight(1f).height(62.dp),
                                    ) { active ->
                                        Row(
                                            Modifier.fillMaxSize()
                                                .then(
                                                    if (selected) {
                                                        Modifier.border(
                                                            1.5.dp, palette.accent, NovaDimens.ShapeCard,
                                                        )
                                                    } else Modifier
                                                )
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            // 小色板：底色 + 主/副强调点
                                            Box(
                                                Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                                                    .background(palette.background)
                                                    .border(
                                                        1.dp, Color.White.copy(alpha = 0.14f),
                                                        RoundedCornerShape(8.dp),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Box(
                                                        Modifier.size(9.dp).clip(CircleShape)
                                                            .background(palette.accent)
                                                    )
                                                    Box(
                                                        Modifier.size(9.dp).clip(CircleShape)
                                                            .background(palette.secondary)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    palette.name,
                                                    color = if (selected || active) Color.White
                                                    else OnSurface.copy(alpha = 0.82f),
                                                    fontSize = 14.sp,
                                                    fontWeight = if (selected) FontWeight.Bold
                                                    else FontWeight.Medium,
                                                    maxLines = 1,
                                                )
                                                Text(
                                                    if (selected) "使用中" else "",
                                                    color = palette.secondary,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "__source_title__") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Gold))
                        Spacer(Modifier.width(8.dp))
                        Text("播放源", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "内置 ${AppConfig.PLAY_SOURCES.size} 个 · 自定义 ${sources.size} 个",
                            color = TextSecondary, fontSize = 12.5.sp,
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "内置源与旧项目完全一致，每次查片自动参与并发搜索（直连 + 代理双通道）。",
                        color = TextSecondary, fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("内置源 · 自动参与搜索", color = TextSecondary.copy(alpha = 0.75f), fontSize = 11.5.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        AppConfig.PLAY_SOURCES.forEach { site ->
                            Box(
                                Modifier.clip(NovaDimens.ShapeBadge)
                                    .background(Surface.copy(alpha = 0.6f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(site.name, color = OnSurface.copy(alpha = 0.72f), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            item(key = "__add_btn__") {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
                    onFocused = { initialFocusArmed = false }, onClick = { showAdd = true },
                    shape = NovaDimens.ShapeAction, backgroundColor = Accent,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    requester = anchorRequester,
                    modifier = Modifier.height(NovaDimens.ActionHeight),
                ) { active ->
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+ 添加自定义播放源",
                            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (sources.isNotEmpty()) {
                item(key = "__custom_title__") {
                    Text("自定义源 · 聚焦后按确认键删除", color = TextSecondary.copy(alpha = 0.75f),
                        fontSize = 11.5.sp)
                }
                sources.forEach { site ->
                    item(key = "source_${site.key}") {
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
                            onFocused = { initialFocusArmed = false }, onClick = { onRemoveSource(site.key) },
                            shape = NovaDimens.ShapeCard, backgroundColor = Surface.copy(alpha = 0.5f),
                            focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
                            focusColor = Color.White,
                            restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                            modifier = Modifier.fillMaxWidth().height(58.dp),
                        ) { active ->
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(site.name, color = Color.White, fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium)
                                    Text(site.api, color = TextSecondary, fontSize = 11.5.sp, maxLines = 1)
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    if (active) "按确认键删除" else "删除",
                                    color = if (active) Color(0xFFFF6B6B) else TextSecondary,
                                    fontSize = 12.5.sp,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "__m3u_title__") {
                // 与「播放源」区同一层级：标题 + 状态说明 + 说明文字 + 操作按钮，不再放通栏卡片
                val sourceLabel = when {
                    m3uUrl.isNotBlank() && liveSource == LiveSource.CUSTOM -> {
                        liveSources.firstOrNull { it.url == m3uUrl }?.name ?: "自定义 m3u 地址"
                    }
                    m3uUrl.isNotBlank() -> "自定义地址未加载 · 已回退"
                    liveSource == LiveSource.PUBLIC -> "IPTV"
                    else -> "内置公开测试频道"
                }
                Column {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Gold))
                        Spacer(Modifier.width(8.dp))
                        Text("直播源", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(sourceLabel, color = TextSecondary, fontSize = 12.5.sp)
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "选择一个直播源即切换频道列表；添加新地址后会自动切到该源，进直播页就是新频道。",
                        color = TextSecondary, fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "一行两个源卡片；聚焦按确认键切换，用户自定义源长按确认键删除。",
                        color = TextSecondary.copy(alpha = 0.75f), fontSize = 11.5.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        buildString {
                            append("当前频道 · $liveChannelCount 个")
                            if (liveUpdatedAt > 0L) append(" · 更新于 ${formatLiveTime(liveUpdatedAt)}")
                            if (m3uUrl.isNotBlank()) append(" · 地址 ${m3uUrl}")
                        },
                        color = TextSecondary.copy(alpha = 0.75f), fontSize = 11.5.sp,
                        maxLines = 2,
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            // 直播源卡片：内置 IPTV + 预设/自定义源，一行两个
            // 统一的数据结构：name / url / active / preset / 点击 / 长按删除
            data class SourceCard(
                val key: String, val name: String, val url: String,
                val active: Boolean, val preset: Boolean,
                val onClick: () -> Unit, val onLongClick: (() -> Unit)?,
            )
            val cards = buildList {
                add(SourceCard(
                    key = "__builtin__", name = "IPTV", url = AppConfig.LIVE_PUBLIC_M3U,
                    active = m3uUrl.isBlank(), preset = true,
                    onClick = { onSelectLiveSource("") }, onLongClick = null,
                ))
                liveSources.forEach { src ->
                    add(SourceCard(
                        key = "live_source_${src.id}", name = src.name, url = src.url,
                        active = src.url.isNotBlank() && src.url == m3uUrl,
                        preset = src.id.startsWith("preset_"),
                        onClick = { onSelectLiveSource(src.url) },
                        onLongClick = if (src.id.startsWith("preset_")) null else { { onRemoveLiveSource(src.id) } },
                    ))
                }
            }
            cards.chunked(2).forEachIndexed { row, pair ->
                item(key = "__live_source_row_${row}__") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEachIndexed { col, card ->
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = col == 0,
                                rightBoundary = col == pair.lastIndex,
                                upBoundary = false, downBoundary = false,
                                onFocused = { initialFocusArmed = false }, onClick = card.onClick,
                                onLongClick = card.onLongClick,
                                shape = NovaDimens.ShapeCard,
                                backgroundColor = if (card.active) Accent else Surface.copy(alpha = 0.5f),
                                focusedBackgroundColor = if (card.active) Accent else SurfaceLight.copy(alpha = 0.5f),
                                restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                                focusColor = Color.White, focusScale = TvFocus.SCALE_CONTROL,
                                modifier = Modifier.weight(1f).height(64.dp),
                            ) { itemActive ->
                                Column(
                                    Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        card.name,
                                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        card.url,
                                        color = if (card.active || itemActive) Color.White.copy(alpha = 0.9f)
                                        else TextSecondary,
                                        fontSize = 10.5.sp, maxLines = 1,
                                    )
                                    if (card.active) {
                                        Text("使用中", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "__m3u_btn__") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = true, rightBoundary = false, upBoundary = false, downBoundary = false,
                        onFocused = { initialFocusArmed = false }, onClick = { showM3u = true },
                        requester = m3uRequester,
                        shape = NovaDimens.ShapeAction, backgroundColor = Accent,
                        focusedBackgroundColor = Accent, focusColor = Color.White,
                        modifier = Modifier.height(NovaDimens.ActionHeight),
                    ) { active ->
                        Box(
                            Modifier.fillMaxHeight().padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "+ 添加直播源",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = false, rightBoundary = true, upBoundary = false, downBoundary = false,
                        onFocused = { initialFocusArmed = false }, onClick = { if (!liveRefreshing) onRefreshLive() },
                        shape = NovaDimens.ShapeAction, backgroundColor = Surface.copy(alpha = 0.5f),
                        focusedBackgroundColor = Accent, focusColor = Color.White,
                        restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                        modifier = Modifier.height(NovaDimens.ActionHeight),
                    ) { active ->
                        Box(
                            Modifier.fillMaxHeight().padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (liveRefreshing) "正在刷新…" else "刷新频道列表",
                                color = if (active) Color.White else OnSurface,
                                fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            item(key = "__about_title__") {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Gold))
                    Spacer(Modifier.width(8.dp))
                    Text("关于", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text("网络诊断 · 检查更新 · 开源声明", color = TextSecondary, fontSize = 12.5.sp)
                }
            }
            item(key = "__network_diag__") {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
                    onFocused = { initialFocusArmed = false }, onClick = { showDiag = true },
                    requester = diagCardRequester,
                    shape = NovaDimens.ShapeCard, backgroundColor = Surface.copy(alpha = 0.5f),
                    focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f), focusColor = Color.White,
                    restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                    focusScale = TvFocus.SCALE_WIDE,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) { active ->
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("网络诊断", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "检测豆瓣接口、播放源与直播源连通性 · 清理图片缓存",
                                color = TextSecondary, fontSize = 12.sp,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (active) "按确认键检测" else "检测",
                            color = if (active) Color.White else TextSecondary, fontSize = 12.5.sp,
                        )
                    }
                }
            }
            item(key = "__check_update__") {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
                    onFocused = { initialFocusArmed = false }, onClick = { checkForUpdates() },
                    requester = updateCardRequester,
                    shape = NovaDimens.ShapeCard, backgroundColor = Surface.copy(alpha = 0.5f),
                    focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f), focusColor = Color.White,
                    restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                    // 通栏行宽度约为上方卡片的两倍，按相同视觉外扩量（每边约 4dp）收小倍率，
                    // 与上方卡片聚焦幅度一致，也不会顶到屏幕左右边缘
                    focusScale = TvFocus.SCALE_WIDE,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) { active ->
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("检查更新", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (checkingUpdate) "正在检查最新版本…"
                                else "检查并更新到最新版本（当前 v$appVersion）",
                                color = if (checkingUpdate) Gold else TextSecondary, fontSize = 12.sp,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (active) "按确认键检查" else if (checkingUpdate) "检查中…" else "检查",
                            color = if (active) Color.White else TextSecondary, fontSize = 12.5.sp,
                        )
                    }
                }
            }
            item(key = "__about_us__") {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
                    onFocused = { initialFocusArmed = false }, onClick = { showAbout = true },
                    requester = aboutCardRequester,
                    shape = NovaDimens.ShapeCard, backgroundColor = Surface.copy(alpha = 0.5f),
                    focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f), focusColor = Color.White,
                    restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                    focusScale = TvFocus.SCALE_WIDE,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) { active ->
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("关于我们", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("NeoTV v$appVersion · 免费电视应用", color = TextSecondary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (active) "按确认键查看" else "查看",
                            color = if (active) Color.White else TextSecondary, fontSize = 12.5.sp,
                        )
                    }
                }
            }
            item(key = "__about__") {
                Spacer(Modifier.height(4.dp))
                Text(
                    "NeoTV · 豆瓣影视信息 + 聚合播放源 + 电视直播    按遥控器返回键回到首页",
                    color = TextSecondary.copy(alpha = 0.6f), fontSize = 12.sp,
                )
            }
        }
        }
        // 添加自定义播放源弹层
        if (showAdd) {
            AddSourceDialog(
                onAdd = { name, api ->
                    onAddSource(name, api)
                    closeAddDialog()
                },
                onCancel = closeAddDialog,
            )
        }
        // 直播 m3u 地址弹层
        if (showM3u) {
            M3uDialog(
                onSave = { name, url ->
                    onM3uChange(name, url)
                    closeM3uDialog()
                },
                onCancel = closeM3uDialog,
            )
        }
        // 关于我们弹层
        if (showAbout) {
            AboutUsDialog(
                appVersion = appVersion,
                onClose = {
                    showAbout = false
                    scope.launch { delay(60); runCatching { aboutCardRequester.requestFocus() } }
                },
            )
        }
        // 网络诊断弹层
        if (showDiag) {
            NetworkDiagDialog(
                sources = sources,
                m3uUrl = m3uUrl,
                onClose = {
                    showDiag = false
                    scope.launch { delay(60); runCatching { diagCardRequester.requestFocus() } }
                },
            )
        }
        // 发现新版本弹层
        val newTag = updateTag
        if (newTag != null) {
            UpdateFoundDialog(
                tag = newTag,
                currentVersion = appVersion,
                changelog = updateChangelog,
                progress = downloadProgress,
                onDownload = { startDownload() },
                onDismiss = {
                    updateTag = null
                    scope.launch { delay(60); runCatching { updateCardRequester.requestFocus() } }
                },
            )
        }
        // Toast 提示：自动消失，不抢焦点
        val toastText = notice
        if (toastText != null) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp)
                    .clip(NovaDimens.ShapeControl)
                    .background(Surface)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), NovaDimens.ShapeControl)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(toastText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** 直播源更新时间显示：MM-dd HH:mm */
private fun formatLiveTime(ms: Long): String =
    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ms))

/** 手机扫码填写区：仅展示二维码与局域网地址，不参与遥控器焦点链路 */
@Composable
private fun PhoneQrCard(
    qrMatrix: Array<BooleanArray>?,
    lanDisplay: String?,
    phoneHint: String,
    phoneReceived: Boolean,
    desc: String,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceLight.copy(alpha = 0.40f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val matrix = qrMatrix
        if (matrix != null) {
            Canvas(
                Modifier.size(148.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)
            ) {
                val total = matrix.size + 8 // 四周各 4 模块静区
                val cell = size.minDimension / total
                val pad = cell * 4
                for (y in matrix.indices) {
                    for (x in matrix[y].indices) {
                        if (matrix[y][x]) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(pad + x * cell, pad + y * cell),
                                size = Size(cell + 0.6f, cell + 0.6f),
                            )
                        }
                    }
                }
            }
        } else {
            Box(
                Modifier.size(148.dp).clip(RoundedCornerShape(8.dp)).background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Text("…", color = Color.Gray, fontSize = 20.sp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("手机扫码填写", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(desc, color = TextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(8.dp))
            lanDisplay?.let {
                Text(
                    it, color = Gold, fontSize = 11.5.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                phoneHint,
                color = if (phoneReceived) Accent else TextSecondary,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 添加自定义播放源弹层：名称 + 接口地址，填写完成后保存 */
@Composable
private fun AddSourceDialog(
    onAdd: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var api by remember { mutableStateOf("") }
    var errorHint by remember { mutableStateOf<String?>(null) }
    // 手机扫码填写：电视临时开局域网服务并显示二维码，收到提交后回填输入框
    var qrMatrix by remember { mutableStateOf<Array<BooleanArray>?>(null) }
    var lanDisplay by remember { mutableStateOf<String?>(null) }
    var phoneHint by remember { mutableStateOf("正在准备手机填写…") }
    var phoneReceived by remember { mutableStateOf(false) }
    val nameRequester = remember { FocusRequester() }
    val apiRequester = remember { FocusRequester() }
    val cancelRequester = remember { FocusRequester() }
    val saveRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    DisposableEffect(Unit) {
        val server = LanInputServer(
            onReceive = { receivedName, receivedApi ->
                name = receivedName
                api = receivedApi
                errorHint = null
                phoneReceived = true
                phoneHint = "已收到手机发送的内容，请核对后保存"
            },
            kind = LanInputKind.CUSTOM_SOURCE,
        )
        if (server.start()) {
            val addr = server.address
            lanDisplay = addr?.substringBefore("/?")
            qrMatrix = addr?.let { QrCode.encodeM(it) }
            phoneHint = "扫码或在手机浏览器打开上方地址"
        } else {
            phoneHint = "局域网服务不可用，请直接用遥控器输入"
        }
        onDispose { server.stop() }
    }

    LaunchedEffect(Unit) {
        delay(120)
        runCatching { nameRequester.requestFocus() }
    }
    fun submit() {
        if (name.isBlank() || api.isBlank()) {
            errorHint = "名称和接口地址都不能为空"
            keyboard?.hide()
            runCatching { (if (name.isBlank()) nameRequester else apiRequester).requestFocus() }
            return
        }
        keyboard?.hide()
        onAdd(name.trim(), api.trim())
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.64f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 540.dp).fillMaxWidth()
                .clip(NovaDimens.ShapePanel)
                .background(Surface)
                .border(1.dp, Color.White.copy(alpha = 0.10f), NovaDimens.ShapePanel)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                Spacer(Modifier.width(8.dp))
                Text("添加自定义播放源", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            PhoneQrCard(
                qrMatrix = qrMatrix,
                lanDisplay = lanDisplay,
                phoneHint = phoneHint,
                phoneReceived = phoneReceived,
                desc = "扫码后在手机浏览器粘贴名称和接口地址，一键发送到电视",
            )
            Text("名称", color = TextSecondary, fontSize = 12.sp)
            PlainInput(
                value = name, onValueChange = { name = it; errorHint = null },
                placeholder = "例如：我的源", onEscape = onCancel,
                modifier = Modifier.focusRequester(nameRequester),
                onUpKey = { runCatching { nameRequester.requestFocus() } },
                onDownKey = { runCatching { apiRequester.requestFocus() } },
                onSubmit = { runCatching { apiRequester.requestFocus() } },
            )
            Text("接口地址（不要带 /api.php）", color = TextSecondary, fontSize = 12.sp)
            PlainInput(
                value = api, onValueChange = { api = it; errorHint = null },
                placeholder = "https://your-domain.example", onEscape = onCancel,
                modifier = Modifier.focusRequester(apiRequester),
                onUpKey = { runCatching { nameRequester.requestFocus() } },
                onDownKey = { runCatching { saveRequester.requestFocus() } },
                onSubmit = { submit() },
            )
            if (errorHint != null) {
                Text(errorHint!!, color = Color(0xFFFF6B6B), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = false, upBoundary = false, downBoundary = true,
                    onFocused = {}, onClick = {
                        keyboard?.hide()
                        onCancel()
                    },
                    requester = cancelRequester,
                    onUpKey = { runCatching { apiRequester.requestFocus() } },
                    shape = NovaDimens.ShapeControl, backgroundColor = SurfaceLight,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    modifier = Modifier.height(36.dp),
                ) { active ->
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "取消",
                            color = if (active) Color.White else OnSurface,
                            fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                }
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = false, rightBoundary = true, upBoundary = false, downBoundary = true,
                    onFocused = {}, onClick = { submit() },
                    requester = saveRequester,
                    onUpKey = { runCatching { apiRequester.requestFocus() } },
                    shape = NovaDimens.ShapeControl, backgroundColor = Accent,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    modifier = Modifier.height(36.dp),
                ) {
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("保存", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** 添加直播源弹层：填写名称与地址后保存，会自动加入源列表并立即切换过去 */
@Composable
private fun M3uDialog(
    onSave: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    var nameText by remember { mutableStateOf("") }
    var urlText by remember { mutableStateOf("") }
    // 手机扫码填写：电视临时开局域网服务并显示二维码，收到提交后回填输入框
    var qrMatrix by remember { mutableStateOf<Array<BooleanArray>?>(null) }
    var lanDisplay by remember { mutableStateOf<String?>(null) }
    var phoneHint by remember { mutableStateOf("正在准备手机填写…") }
    var phoneReceived by remember { mutableStateOf(false) }
    val nameRequester = remember { FocusRequester() }
    val inputRequester = remember { FocusRequester() }
    val cancelRequester = remember { FocusRequester() }
    val saveRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    DisposableEffect(Unit) {
        val server = LanInputServer(
            onReceive = { name, url ->
                nameText = name
                urlText = url
                phoneReceived = true
                phoneHint = "已收到手机发送的内容，请核对后保存"
            },
            kind = LanInputKind.LIVE_SOURCE,
        )
        if (server.start()) {
            val addr = server.address
            lanDisplay = addr?.substringBefore("/?")
            qrMatrix = addr?.let { QrCode.encodeM(it) }
            phoneHint = "扫码或在手机浏览器打开上方地址"
        } else {
            phoneHint = "局域网服务不可用，请直接用遥控器输入"
        }
        onDispose { server.stop() }
    }

    LaunchedEffect(Unit) {
        delay(120)
        runCatching { nameRequester.requestFocus() }
    }
    fun submit() {
        keyboard?.hide()
        if (urlText.isNotBlank()) onSave(nameText.trim(), urlText.trim())
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.64f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 540.dp).fillMaxWidth()
                .clip(NovaDimens.ShapePanel)
                .background(Surface)
                .border(1.dp, Color.White.copy(alpha = 0.10f), NovaDimens.ShapePanel)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                Spacer(Modifier.width(8.dp))
                Text("添加直播源", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "填写名称与完整 m3u/m3u8 地址，保存后会加入直播源列表并立即切换过去。",
                color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp,
            )
            PhoneQrCard(
                qrMatrix = qrMatrix,
                lanDisplay = lanDisplay,
                phoneHint = phoneHint,
                phoneReceived = phoneReceived,
                desc = "扫码后在手机浏览器粘贴长地址，一键发送到电视",
            )
            PlainInput(
                value = nameText, onValueChange = { nameText = it },
                placeholder = "名称，如：我的直播源",
                onEscape = onCancel,
                modifier = Modifier.focusRequester(nameRequester),
                onUpKey = { runCatching { nameRequester.requestFocus() } },
                onDownKey = { runCatching { inputRequester.requestFocus() } },
                onSubmit = { runCatching { inputRequester.requestFocus() } },
            )
            PlainInput(
                value = urlText, onValueChange = { urlText = it },
                placeholder = "https://example.com/playlist.m3u",
                onEscape = onCancel,
                modifier = Modifier.focusRequester(inputRequester),
                onUpKey = { runCatching { nameRequester.requestFocus() } },
                onDownKey = { runCatching { saveRequester.requestFocus() } },
                onSubmit = { submit() },
            )
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = false, upBoundary = false, downBoundary = true,
                    onFocused = {}, onClick = onCancel,
                    requester = cancelRequester,
                    onUpKey = { runCatching { inputRequester.requestFocus() } },
                    shape = NovaDimens.ShapeControl, backgroundColor = SurfaceLight,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    modifier = Modifier.height(36.dp),
                ) { active ->
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "取消",
                            color = if (active) Color.White else OnSurface,
                            fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                }
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = false, rightBoundary = true, upBoundary = false, downBoundary = true,
                    onFocused = {}, onClick = { submit() },
                    requester = saveRequester,
                    onUpKey = { runCatching { inputRequester.requestFocus() } },
                    shape = NovaDimens.ShapeControl, backgroundColor = Accent,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    modifier = Modifier.height(36.dp),
                ) {
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("保存", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * 设置页统一文本输入框（电视遥控器交互约定）：
 * - 进入输入框 = 文本输入态，软键盘弹出、方向键先交给 IME；
 * - 返回键：收键盘并退出输入态，焦点回到页面锚点（不退出设置页）；
 * - 上下键（键盘收起时）：优先交给弹层自定义的 onUpKey / onDownKey；否则移出到相邻控件，移不动同样回锚点；
 * - 确认键：有 onSubmit 时提交（保存 m3u / 表单），否则按普通输入处理。
 */
@Composable
private fun PlainInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onEscape: () -> Unit = {},
    onSubmit: (() -> Unit)? = null,
    onUpKey: (() -> Unit)? = null,
    onDownKey: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }
    val inputFocused by interactionSource.collectIsFocusedAsState()
    TextField(
        value = value, onValueChange = onValueChange, singleLine = true,
        interactionSource = interactionSource,
        placeholder = { Text(placeholder, color = TextSecondary, fontSize = 13.sp) },
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
        shape = NovaDimens.ShapePill,
        modifier = modifier.fillMaxWidth()
            // 输入框与弹窗底色区分开：浅一档填充 + 常驻描边，聚焦时描边切主题色
            .border(
                width = if (inputFocused) 1.5.dp else 1.dp,
                color = if (inputFocused) Accent else Color.White.copy(alpha = 0.22f),
                shape = NovaDimens.ShapePill,
            )
            // 输入框聚焦后不沿用上一个卡片的边界状态，避免左右键被 Activity 越界拦截误吞
            .onFocusChanged { state ->
                if (state.isFocused) {
                    FocusBoundaryState.update(left = true, right = true, up = true, down = true)
                }
            }
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    android.view.KeyEvent.KEYCODE_BACK -> {
                        keyboard?.hide()
                        onEscape()
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_UP,
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                        keyboard?.hide()
                        if (native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) {
                            val handler = onUpKey
                            if (handler != null) handler()
                            else if (!focusManager.moveFocus(FocusDirection.Up)) onEscape()
                        } else {
                            val handler = onDownKey
                            if (handler != null) handler()
                            else if (!focusManager.moveFocus(FocusDirection.Down)) onEscape()
                        }
                        true
                    }
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (onSubmit != null) {
                            onSubmit()
                            true
                        } else false
                    }
                    else -> false
                }
            },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = SurfaceLight, unfocusedContainerColor = SurfaceLight,
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            cursorColor = Accent, focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

/** 关于我们弹层：简介 / 版本 / 开源仓库 / 声明（参考旧项目设置页的关于弹窗内容） */
@Composable
private fun AboutUsDialog(
    appVersion: String,
    onClose: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.64f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .clip(NovaDimens.ShapePanel)
                .background(Surface)
                .border(1.dp, Color.White.copy(alpha = 0.10f), NovaDimens.ShapePanel)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                Spacer(Modifier.width(8.dp))
                Text("关于我们", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AboutInfoRow("简介") {
                    Text(
                        "NeoTV —— 一个免费电视应用，可观看电视直播和热门电影电视剧。",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                }
                AboutInfoRow("版本") {
                    Text(
                        "v$appVersion",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                AboutInfoRow("开源") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("GitHub", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text("[${AppConfig.REPO_OWNER}/${AppConfig.REPO_NAME}]", color = TextSecondary, fontSize = 12.5.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Gitee", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text("[${AppConfig.REPO_OWNER}/${AppConfig.REPO_NAME}]", color = TextSecondary, fontSize = 12.5.sp)
                        }
                    }
                }
                AboutInfoRow("声明") {
                    Text(
                        "该应用内容均来自网络，为非商业用途，仅用于学习和研究，开发者不对使用者任何自身行为承担任何责任。",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FocusableItem(
                    isFocusTarget = true,
                    leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = true,
                    onFocused = {}, onClick = onClose,
                    shape = NovaDimens.ShapeAction, backgroundColor = Accent,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    modifier = Modifier.height(38.dp),
                ) {
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 34.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("确定", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutInfoRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(52.dp),
        )
        Box(Modifier.weight(1f)) { content() }
    }
}

/** 发现新版本弹层：显示更新说明，App 内下载安装 / 稍后 */
@Composable
private fun UpdateFoundDialog(
    tag: String,
    currentVersion: String,
    changelog: String,
    progress: Int,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val downloading = progress >= 0
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.64f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth()
                .clip(NovaDimens.ShapePanel)
                .background(Surface)
                .border(1.dp, Color.White.copy(alpha = 0.10f), NovaDimens.ShapePanel)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Gold),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("↑", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(9.dp))
                Text("发现新版本 $tag", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(9.dp))
            Text(
                "当前版本 v$currentVersion，将直接在 App 内下载并安装。",
                color = TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp,
            )
            if (changelog.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Text("更新说明", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                Text(changelog, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 6)
            }
            if (downloading) {
                Spacer(Modifier.height(10.dp))
                Text(
                    if (progress >= 100) "下载完成，正在安装…" else "正在下载 $progress%",
                    color = Gold, fontSize = 12.sp,
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(SurfaceLight)) {
                    Box(
                        Modifier.fillMaxWidth(progress / 100f).fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp)).background(Accent),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = false, upBoundary = true, downBoundary = true,
                    onFocused = {}, onClick = onDismiss,
                    shape = NovaDimens.ShapeControl, backgroundColor = SurfaceLight,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    modifier = Modifier.height(36.dp),
                ) { active ->
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "稍后",
                            color = if (active) Color.White else OnSurface,
                            fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                }
                FocusableItem(
                    isFocusTarget = true,
                    leftBoundary = false, rightBoundary = true, upBoundary = true, downBoundary = true,
                    onFocused = {}, onClick = { if (!downloading) onDownload() },
                    shape = NovaDimens.ShapeControl, backgroundColor = Accent,
                    focusedBackgroundColor = Accent, focusColor = Color.White,
                    focusScale = TvFocus.SCALE_CONTROL,
                    modifier = Modifier.height(36.dp),
                ) {
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (downloading) "下载中…" else "立即更新",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

/** 更新地址工具已迁移到 data.UpdateManager（Gitee version.json 方案） */
