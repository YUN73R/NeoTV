package com.neotv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.neotv.app.R
import com.neotv.app.focus.FocusBoundaryState
import com.neotv.app.model.Episode
import com.neotv.app.model.MediaItem
import com.neotv.app.player.PlayerListener
import com.neotv.app.player.PlayerManager
import com.neotv.app.theme.Accent
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.delay

/** 播放中可切换的一条线路：源名 + 对应剧集地址 */
data class PlayerLine(val label: String, val episode: Episode)

/** 播放器内的浮层面板：线路、选集、睡眠定时、画面比例与跳过片头片尾共用同一套打开/返回/焦点归位机制 */
private enum class PlayerPanel { Line, Episodes, Sleep, Ratio, Skip }

/** 连播模式：连播（播完自动下一集）/ 循环（重播当前集）/ 播完当前（结束即退出播放器） */
private enum class PlayerPlayMode(val id: String, val label: String, val iconRes: Int) {
    Next("next", "连播", R.drawable.ic_play_mode_next),
    Loop("loop", "循环", R.drawable.ic_play_mode_loop),
    Stop("stop", "播完当前", R.drawable.ic_play_mode_stop);

    companion object {
        fun fromId(id: String): PlayerPlayMode = entries.firstOrNull { it.id == id } ?: Next
    }
}

/** 画面比例选项：id 持久化到偏好，label 用于胶囊与弹窗 */
private val PictureRatioOptions = listOf(
    "fit" to "自动",
    "4:3" to "4:3",
    "16:9" to "16:9",
    "fill" to "铺满",
)

/**
 * TV 播放器（极光TV 风格）：
 * - 播放画面全屏，顶部标题渐变条 + 右上品牌，底部渐变压暗承载进度条与控制按钮
 * - 进度条可聚焦：左右键 ±10s；下方圆形控制键：快退 10s / 播放暂停 / 快进 10s（默认焦点）
 * - 播放中 4.5s 无操作自动隐藏控制层；隐藏时按左右键直接快退/快进并唤出控制层，
 *   按确认/上下键唤出控制层，暂停时控制层保持显示，中央显示半透明播放图标
 * - 缓冲为旋转指示器；失败为居中提示卡片 + 重试按钮
 * - 不设屏幕返回按钮：遥控器返回键直接回上一层（BackHandler）
 */
@Composable
fun PlayerScreen(
    item: MediaItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    startPositionMs: Long = 0L,
    onSaveProgress: (Long, Long) -> Unit = { _, _ -> },
    /** 视频真正开始播放时回调一次：用于把该项记入观看历史 */
    onPlaybackStarted: () -> Unit = {},
    /** 直播模式：无进度条/倍速/续播，上下键直接换台，确认键暂停/继续 */
    liveMode: Boolean = false,
    /** 直播频道列表（liveMode 时用于上下键换台与备用地址切换） */
    liveChannels: List<MediaItem> = emptyList(),
    /** 直播模式换台回调：用于记住上次观看的频道 */
    onLiveChannelChanged: (MediaItem) -> Unit = {},
    /** 点播当前剧集在各播放源下的可用线路（播放中按菜单键或「线路」按钮切换） */
    switchLines: List<PlayerLine> = emptyList(),
    /** 线路切换回调：通知外层同步更新当前剧集与进度 key */
    onLineChanged: (Episode) -> Unit = {},
    /** 上次为该影片记住的倍速（null 表示默认 1.0x） */
    preferredSpeed: Float? = null,
    /** 倍速切换回调（外层按影片记忆偏好） */
    onSpeedChanged: (Float) -> Unit = {},
    /** 本次播放使用的画面比例（fit / 4:3 / 16:9 / fill） */
    initialPictureRatio: String = "fit",
    /** 画面比例切换回调（全局记忆） */
    onPictureRatioChanged: (String) -> Unit = {},
    /** 上次为该影片记住的跳过片头秒数（0 = 关闭） */
    preferredSkipIntroSec: Int = 0,
    /** 上次为该影片记住的跳过片尾秒数（0 = 关闭） */
    preferredSkipOutroSec: Int = 0,
    /** 跳过片头秒数切换回调（按影片记忆） */
    onSkipIntroChanged: (Int) -> Unit = {},
    /** 跳过片尾秒数切换回调（按影片记忆） */
    onSkipOutroChanged: (Int) -> Unit = {},
    /** 点播真实观看时长回报：退出播放器时回调一次（毫秒） */
    onWatchTime: (Long) -> Unit = {},
    /** 当前播放源下的全部剧集（选集面板与连播用）；空或仅 1 集时隐藏选集入口、连播仅保留循环/播完当前 */
    episodes: List<Episode> = emptyList(),
    /** 选集 / 连播切到其它剧集回调：外层同步更新当前剧集与进度 key */
    onEpisodeChanged: (Episode) -> Unit = {},
    /** 上次记住的连播模式（next / loop / stop） */
    preferredPlayMode: String = "next",
    /** 连播模式切换回调（全局记忆） */
    onPlayModeChanged: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val playerManager = remember { PlayerManager(context) }

    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    // 只有真正开始播放过才算看过：失败/未起播就退出不写历史、不记进度
    var playbackStarted by remember { mutableStateOf(false) }

    LaunchedEffect(playbackStarted) {
        if (playbackStarted && !liveMode) onPlaybackStarted()
    }

    // ---- 直播模式状态 ----
    val liveList = remember(liveChannels, item.id, liveMode) {
        if (liveMode) liveChannels.ifEmpty { listOf(item) } else emptyList()
    }
    var liveIndex by remember(liveChannels, item.id) {
        mutableStateOf(liveList.indexOfFirst { it.id == item.id }.let { if (it < 0) 0 else it })
    }
    val liveChannel = liveList.getOrNull(liveIndex) ?: item
    var liveUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var liveUrlIndex by remember { mutableStateOf(0) }
    var liveToast by remember { mutableStateOf<String?>(null) }
    var liveToastTick by remember { mutableStateOf(0) }
    val liveRootRequester = remember { FocusRequester() }

    /** 播放/切换直播频道：主地址失败自动尝试备用地址，全部失败进入无信号错误态 */
    fun playLiveChannel(index: Int, showToast: Boolean) {
        val ch = liveList.getOrNull(index) ?: return
        val candidates = (listOf(ch.sourceUrl) + ch.altUrls).filter { it.isNotBlank() }
        liveIndex = index
        liveUrls = candidates
        liveUrlIndex = 0
        error = null
        buffering = candidates.isNotEmpty()
        playing = candidates.isNotEmpty()
        playbackStarted = false
        if (showToast) {
            liveToast = "${(ch.channelNo.takeIf { it > 0 } ?: (index + 1)).toString().padStart(2, '0')} · ${ch.title}"
            liveToastTick++
        }
        onLiveChannelChanged(ch)
        if (candidates.isNotEmpty()) playerManager.play(candidates[0]) else error = "该频道暂时无信号"
    }

    // 控制层显隐与自动隐藏计时
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableStateOf(0) }


    val playPauseRequester = remember { FocusRequester() }
    val restartRequester = remember { FocusRequester() }
    // 倍速：左右键在小胶囊上循环切换，告诉 PlayerManager 设置到播放器
    val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    val initialSpeedIndex = remember {
        preferredSpeed?.let { s -> speeds.indexOfFirst { it == s } }?.takeIf { it >= 0 } ?: 2
    }
    var speedIndex by remember { mutableStateOf(initialSpeedIndex) }

    fun cycleSpeed(delta: Int) {
        speedIndex = (speedIndex + delta + speeds.size) % speeds.size
        val speed = speeds[speedIndex]
        playerManager.setSpeed(speed)
        onSpeedChanged(speed)
        controlsVisible = true
        interactionTick++
    }

    // 画面比例：自动 / 4:3 / 16:9 / 铺满；仅点播控制条可切换，选择全局记忆
    var pictureRatio by remember {
        mutableStateOf(
            PictureRatioOptions.firstOrNull { it.first == initialPictureRatio }?.first ?: "fit"
        )
    }
    val ratioButtonRequester = remember { FocusRequester() }
    val ratioListRequester = remember { FocusRequester() }

    // 跳过片头 / 片尾：按影片记住秒数（0 = 关闭）；片头起播时自动跳过，片尾到点自动结束返回
    var skipIntroSec by remember(item.id) { mutableIntStateOf(preferredSkipIntroSec) }
    var skipOutroSec by remember(item.id) { mutableIntStateOf(preferredSkipOutroSec) }
    var outroSkipped by remember(item.id) { mutableStateOf(false) }
    val skipButtonRequester = remember { FocusRequester() }
    val skipIntroRequester = remember { FocusRequester() }
    val skipOutroRequester = remember { FocusRequester() }

    // 选集 / 连播：剧集列表随详情加载与切集更新，用 State 让一次性注册的播放监听回调总能读到最新值
    val episodesState = remember { mutableStateOf(episodes) }
    episodesState.value = episodes
    val episodeTitleState = remember { mutableStateOf(title) }
    episodeTitleState.value = title
    val hasMultiEpisodes = episodes.size > 1
    var playMode by remember(item.id) { mutableStateOf(PlayerPlayMode.fromId(preferredPlayMode)) }
    /** 单选集时没有「连播」可选：存的是连播也按「播完当前」处理并展示 */
    val effectivePlayMode = if (playMode == PlayerPlayMode.Next && !hasMultiEpisodes) PlayerPlayMode.Stop else playMode
    val episodeButtonRequester = remember { FocusRequester() }
    val playModeButtonRequester = remember { FocusRequester() }
    val episodeListRequester = remember { FocusRequester() }
    val episodePanelListState = rememberLazyListState()

    // 续播提示：只有确实带进度进入时才出现；5 秒后或焦点离开「从头开始」立即销毁
    var resumeHintVisible by remember { mutableStateOf(startPositionMs > 0L) }
    var restartHasFocus by remember { mutableStateOf(false) }
    val skipLabel = when {
        skipIntroSec == 0 && skipOutroSec == 0 -> "跳过"
        skipIntroSec > 0 && skipOutroSec > 0 -> "跳${skipIntroSec}/${skipOutroSec}s"
        skipIntroSec > 0 -> "跳片头${skipIntroSec}s"
        else -> "跳片尾${skipOutroSec}s"
    }

    // ---- 播放中浮层：线路 / 睡眠定时共用同一套打开、返回与焦点归位逻辑 ----
    val lineColumns = 3
    var activePanel by remember { mutableStateOf<PlayerPanel?>(null) }
    var panelJustClosed by remember { mutableStateOf(false) }
    /** 打开浮层前主控制区最后获焦的控件，关闭时把焦点原样还回去 */
    var focusBeforePanel by remember { mutableStateOf<FocusRequester?>(null) }
    /** 关闭浮层、把焦点还回去期间锁定记录，避免面板消失瞬间系统焦点落到进度条把记录覆盖 */
    var restoringPanelFocus by remember { mutableStateOf(false) }
    val lineButtonRequester = remember { FocusRequester() }
    val speedButtonRequester = remember { FocusRequester() }
    val sleepButtonRequester = remember { FocusRequester() }
    val progressRequester = remember { FocusRequester() }
    val rewindRequester = remember { FocusRequester() }
    val forwardRequester = remember { FocusRequester() }
    // 用 State 对象供 DisposableEffect 的 error 回调读取最新值，不取组合快照
    val activeLineUrlState = remember(item.id) { mutableStateOf(item.sourceUrl) }
    val switchLinesState = remember { mutableStateOf(switchLines) }
    switchLinesState.value = switchLines
    /** 自动切源已试过的线路地址：每条只自动试一次，全部失败才停在错误页 */
    val triedAutoLines = remember(item.id) { mutableSetOf<String>() }
    var lineToast by remember { mutableStateOf<String?>(null) }
    val lineListRequester = remember { FocusRequester() }
    val linePanelListState = rememberLazyListState()
    val currentLineIndex = switchLines.indexOfFirst { it.episode.url == activeLineUrlState.value }
        .let { if (it >= 0) it else 0 }
    val currentLineRow = currentLineIndex / lineColumns

    // ---- 睡眠定时：聚焦「定时」胶囊按 OK 打开选项弹窗，到时自动暂停 ----
    val sleepOptions = listOf(0, 15, 30, 45, 60, 90)
    var sleepMinutes by remember(item.id) { mutableIntStateOf(0) }
    val currentSleepIndex = sleepOptions.indexOf(sleepMinutes).let { if (it >= 0) it else 0 }
    val sleepListRequester = remember { FocusRequester() }
    val currentRatioIndex = PictureRatioOptions.indexOfFirst { it.first == pictureRatio }
        .let { if (it >= 0) it else 0 }

    fun rememberControlFocus(requester: FocusRequester) {
        if (activePanel == null && !restoringPanelFocus) focusBeforePanel = requester
    }

    fun closePanel() {
        if (activePanel == null) return
        panelJustClosed = true
        restoringPanelFocus = true
        activePanel = null
        controlsVisible = true
        interactionTick++
    }

    fun openPanel(panel: PlayerPanel) {
        if (panel == PlayerPanel.Line && switchLines.size <= 1) return
        if (panel == PlayerPanel.Episodes && episodesState.value.isEmpty()) return
        panelJustClosed = false
        restoringPanelFocus = false
        activePanel = panel
        controlsVisible = true
        interactionTick++
    }

    fun applySleepTimer(minutes: Int) {
        if (minutes == sleepMinutes) {
            // 已是当前设定：不重复操作，直接关闭弹窗
            closePanel()
            interactionTick++
            return
        }
        sleepMinutes = minutes
        restoringPanelFocus = true
        closePanel()
        lineToast = if (minutes == 0) "已关闭睡眠定时" else "睡眠定时：${minutes} 分钟后自动暂停"
        interactionTick++
        runCatching { (focusBeforePanel ?: sleepButtonRequester).requestFocus() }
        restoringPanelFocus = false
    }

    fun applyPictureRatio(id: String) {
        if (id == pictureRatio) {
            // 已是当前比例：不重复操作，直接关闭弹窗
            closePanel()
            interactionTick++
            return
        }
        pictureRatio = id
        onPictureRatioChanged(id)
        restoringPanelFocus = true
        closePanel()
        lineToast = "画面比例：${PictureRatioOptions.firstOrNull { it.first == id }?.second ?: id}"
        interactionTick++
        runCatching { (focusBeforePanel ?: ratioButtonRequester).requestFocus() }
        restoringPanelFocus = false
    }

    /** 选择跳过片头 / 片尾秒数：选中已是当前值的项直接关弹窗；换新值则保持面板打开便于连续设置 */
    fun applySkip(intro: Int? = null, outro: Int? = null) {
        if (intro != null && outro == null && intro == skipIntroSec) {
            closePanel()
            interactionTick++
            return
        }
        if (outro != null && intro == null && outro == skipOutroSec) {
            closePanel()
            interactionTick++
            return
        }
        if (intro != null) {
            skipIntroSec = intro
            onSkipIntroChanged(intro)
            lineToast = if (intro == 0) "已关闭跳过片头" else "跳过片头：起播跳到 $intro 秒"
        }
        if (outro != null) {
            skipOutroSec = outro
            onSkipOutroChanged(outro)
            lineToast = if (outro == 0) "已关闭跳过片尾" else "跳过片尾：剩余 $outro 秒时自动结束"
        }
        interactionTick++
    }

    /** 切到指定线路并保留进度；auto=true 用于播放失败自动切源，不抢焦点、不关弹窗 */
    fun applyLine(line: PlayerLine, auto: Boolean = false) {
        if (!auto && line.episode.url == activeLineUrlState.value) {
            // 已是当前线路：不重复切换，直接关闭弹窗
            closePanel()
            interactionTick++
            return
        }
        val pos = playerManager.currentPositionMs
        activeLineUrlState.value = line.episode.url
        error = null
        buffering = true
        controlsVisible = true
        playerManager.play(line.episode.url, pos)
        onLineChanged(line.episode)
        val sourceName = line.label.substringBefore(" · ")
        if (auto) {
            lineToast = "播放失败，自动切换至 $sourceName"
            interactionTick++
        } else {
            restoringPanelFocus = true
            closePanel()
            lineToast = "已切换线路 · ${line.label}"
            interactionTick++
            runCatching { (focusBeforePanel ?: playPauseRequester).requestFocus() }
            restoringPanelFocus = false
        }
    }

    fun selectLine(line: PlayerLine) = applyLine(line, auto = false)
    fun openLinePanel() = openPanel(PlayerPanel.Line)

    /** 有效连播模式（读 State，供一次性注册的播放监听回调使用）：单选集时「连播」按「播完当前」处理 */
    fun currentPlayMode(): PlayerPlayMode {
        val mode = playMode
        return if (mode == PlayerPlayMode.Next && episodesState.value.size <= 1) PlayerPlayMode.Stop else mode
    }

    /**
     * 切换到指定剧集：先按规则保存当前集进度，再从 0 起播（有跳过片头则从设定秒数开始），倍速保持不变；
     * 同时通知外层同步 route（更新当前剧集与进度 key）。
     */
    fun switchEpisode(ep: Episode, toast: String?) {
        val pos = playerManager.currentPositionMs
        val dur = playerManager.durationMs
        if (playbackStarted && dur > 0 && pos > 10_000 && pos < dur - 15_000) onSaveProgress(pos, dur)
        activeLineUrlState.value = ep.url
        error = null
        buffering = true
        playing = true
        playbackStarted = false
        outroSkipped = false
        resumeHintVisible = false
        controlsVisible = true
        if (toast != null) lineToast = toast
        interactionTick++
        val introSkipMs = if (skipIntroSec > 0) skipIntroSec * 1000L else 0L
        playerManager.play(ep.url, introSkipMs)
        onEpisodeChanged(ep)
    }

    /**
     * 当前集播完（自然结束或跳过片尾）：连播→自动下一集（已是最后一集则退出）；
     * 循环→重播当前集；播完当前→退出播放器返回详情。
     */
    fun handleEpisodeEnd() {
        if (liveMode) return
        when (currentPlayMode()) {
            PlayerPlayMode.Next -> {
                val list = episodesState.value
                val idx = list.indexOfFirst { it.name == episodeTitleState.value }
                val next = if (idx >= 0) list.getOrNull(idx + 1) else null
                if (next != null) switchEpisode(next, toast = "自动播放下一集 · ${next.name}")
                else onBack()
            }
            PlayerPlayMode.Loop -> {
                outroSkipped = false
                val introSkipMs = if (skipIntroSec > 0) skipIntroSec * 1000L else 0L
                playerManager.play(activeLineUrlState.value, introSkipMs)
                controlsVisible = true
                lineToast = if (introSkipMs > 0) "循环播放 · 已跳过片头 ${skipIntroSec} 秒" else "循环播放当前集"
                interactionTick++
            }
            PlayerPlayMode.Stop -> onBack()
        }
    }

    /** 选集面板选中：当前集再选直接关面板；选其它集切入该集并关闭 */
    fun selectEpisode(ep: Episode) {
        if (ep.url == activeLineUrlState.value || ep.name == episodeTitleState.value) {
            closePanel()
            interactionTick++
            return
        }
        restoringPanelFocus = true
        closePanel()
        switchEpisode(ep, toast = "已切换至 ${ep.name}")
        runCatching { (focusBeforePanel ?: playPauseRequester).requestFocus() }
        restoringPanelFocus = false
    }

    /** 连播模式胶囊：连播 → 循环 → 播完当前 循环切换；只有单集时只在 循环 / 播完当前 之间切换 */
    fun cyclePlayMode() {
        // 注意：必须在此刻读 State（playMode / episodesState），不要用组合期算好的 effectivePlayMode val——
        // 触摸点击闭包可能是首次组合捕获的，读捕获 val 会拿到旧值导致切错
        val multi = episodesState.value.size > 1
        val cur = if (playMode == PlayerPlayMode.Next && !multi) PlayerPlayMode.Stop else playMode
        val order = if (multi) {
            listOf(PlayerPlayMode.Next, PlayerPlayMode.Loop, PlayerPlayMode.Stop)
        } else {
            listOf(PlayerPlayMode.Loop, PlayerPlayMode.Stop)
        }
        val curIdx = order.indexOf(cur).let { if (it < 0) 0 else it }
        val next = order[(curIdx + 1) % order.size]
        playMode = next
        onPlayModeChanged(next.id)
        controlsVisible = true
        lineToast = when (next) {
            PlayerPlayMode.Next -> "连播：播完自动播放下一集"
            PlayerPlayMode.Loop -> "循环：播完重新播放当前集"
            PlayerPlayMode.Stop -> "播完当前：播完即退出播放器"
        }
        interactionTick++
    }

    /** 失败自动切源：从当前线路往后找第一条没试过的线路，全部试完返回 null */
    fun nextAutoLine(currentUrl: String): PlayerLine? {
        val lines = switchLinesState.value
        if (lines.size <= 1) return null
        val curIdx = lines.indexOfFirst { it.episode.url == currentUrl }.let { if (it >= 0) it else 0 }
        return (1..lines.lastIndex).map { lines[(curIdx + it) % lines.size] }
            .firstOrNull { it.episode.url !in triedAutoLines && it.episode.url != currentUrl }
    }

    LaunchedEffect(lineToast) {
        if (lineToast == null) return@LaunchedEffect
        delay(2600)
        lineToast = null
    }
    LaunchedEffect(activePanel) {
        when (activePanel) {
            PlayerPanel.Line -> {
                withFrameNanos { }
                if (currentLineRow > 1) {
                    runCatching { linePanelListState.animateScrollToItem(currentLineRow - 1) }
                }
                delay(80)
                runCatching { lineListRequester.requestFocus() }
            }
            PlayerPanel.Episodes -> {
                val list = episodesState.value
                val idx = list.indexOfFirst { it.name == episodeTitleState.value }
                    .let { if (it >= 0) it else 0 }
                val row = idx / episodePanelColumns
                withFrameNanos { }
                if (row > 1) {
                    runCatching { episodePanelListState.animateScrollToItem(row - 1) }
                }
                delay(80)
                runCatching { episodeListRequester.requestFocus() }
            }
            PlayerPanel.Sleep -> {
                withFrameNanos { }
                delay(80)
                runCatching { sleepListRequester.requestFocus() }
            }
            PlayerPanel.Ratio -> {
                withFrameNanos { }
                delay(80)
                runCatching { ratioListRequester.requestFocus() }
            }
            PlayerPanel.Skip -> {
                withFrameNanos { }
                delay(80)
                runCatching { skipIntroRequester.requestFocus() }
            }
            null -> if (panelJustClosed) {
                panelJustClosed = false
                // 等弹窗从组合中移除，再把焦点交回弹窗出现前的控件，避免落到进度条上
                withFrameNanos { }
                runCatching { (focusBeforePanel ?: playPauseRequester).requestFocus() }
                restoringPanelFocus = false
            }
        }
    }

    fun poke() {
        controlsVisible = true
        interactionTick++
    }

    fun seekWithHint(deltaMs: Long) {
        playerManager.seekBy(deltaMs)
        poke()
    }

    // 跳过片尾：剩余时间进入设定秒数时自动结束播放并返回上一层（只触发一次）
    LaunchedEffect(item.id, skipOutroSec) {
        if (liveMode || skipOutroSec <= 0) return@LaunchedEffect
        val thresholdMs = skipOutroSec * 1000L
        while (true) {
            delay(500)
            if (outroSkipped || !playbackStarted || !playing || buffering || error != null) continue
            val dur = playerManager.durationMs
            val pos = playerManager.currentPositionMs
            if (dur > 0 && pos > 0 && dur - pos in 1..thresholdMs) {
                outroSkipped = true
                val exiting = currentPlayMode() == PlayerPlayMode.Stop
                handleEpisodeEnd()
                if (exiting) return@LaunchedEffect
            }
        }
    }

    // 观看时长统计：仅点播真实播放时每秒累计 1 秒，退出时统一回报给外层累加
    val sessionWatchMs = remember(item.id) { longArrayOf(0L) }
    LaunchedEffect(item.id) {
        while (true) {
            delay(1000)
            if (!liveMode && playbackStarted && playing && !buffering && error == null) {
                sessionWatchMs[0] += 1000L
            }
        }
    }

    DisposableEffect(item.id) {
        view.keepScreenOn = true
        error = null
        buffering = true
        controlsVisible = true
        resumeHintVisible = startPositionMs > 0L
        // 播放页由自己接管方向键（隐藏态快捷快进/唤出），所以越界方向不再交给 Activity 拦截
        FocusBoundaryState.update(left = true, right = true, up = true, down = true)
        val raw = playerManager.addListener(object : PlayerListener {
            override fun onPlayStateChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) {
                    playbackStarted = true
                    // 成功起播后重置自动切源记录，后续偶发断流仍可再自动轮转一轮
                    triedAutoLines.clear()
                }
            }

            override fun onBufferingChanged(bufferingNow: Boolean) {
                buffering = bufferingNow
            }

            override fun onPlaybackEnded() {
                // 自然播完：与跳过片尾走同一套连播/循环/播完当前逻辑；切集瞬间旧媒体结束事件不再重复触发
                if (!liveMode && playbackStarted) handleEpisodeEnd()
            }

            override fun onError(message: String) {
                if (liveMode) {
                    // 主地址失败：自动切下一个备用地址；全部失败才提示无信号
                    if (liveUrlIndex < liveUrls.lastIndex) {
                        liveUrlIndex++
                        buffering = true
                        error = null
                        playerManager.play(liveUrls[liveUrlIndex])
                    } else {
                        error = "该频道暂时无信号"
                        buffering = false
                    }
                } else {
                    // 点播失败：按线路顺序自动切下一条，每条只试一次，全失败才显示错误页
                    val currentUrl = activeLineUrlState.value
                    val next = nextAutoLine(currentUrl)
                    if (next != null) {
                        triedAutoLines.add(currentUrl)
                        applyLine(next, auto = true)
                    } else {
                        error = message
                        buffering = false
                    }
                }
            }
        })
        if (liveMode) {
            val startIndex = liveList.indexOfFirst { it.id == item.id }.let { if (it < 0) 0 else it }
            playLiveChannel(startIndex, showToast = false)
        } else {
            // 应用按影片记住的倍速偏好，保证起播即为上次速度
            playerManager.setSpeed(speeds[speedIndex])
            // 跳过片头：起播位置落在片头区间内时直接从设定秒数开始播
            val introSkipMs = if (skipIntroSec > 0) skipIntroSec * 1000L else 0L
            val playStartMs = if (introSkipMs > 0 && startPositionMs < introSkipMs) introSkipMs else startPositionMs
            playerManager.play(item.sourceUrl, playStartMs)
            if (playStartMs > startPositionMs) {
                lineToast = "已跳过片头 ${skipIntroSec} 秒"
                interactionTick++
            }
        }
        onDispose {
            // 记观看进度：刚开播(<10s)或已看到结尾(距结束<15s)不记，避免续播卡在片尾；直播不记；
            // 片尾自动跳过退出视为已看完，进度记 0
            if (!liveMode && playbackStarted) {
                val pos = playerManager.currentPositionMs
                val dur = playerManager.durationMs
                val saved = if (!outroSkipped && dur > 0 && pos > 10_000 && pos < dur - 15_000) pos else 0L
                onSaveProgress(saved, dur)
                if (sessionWatchMs[0] > 0L) onWatchTime(sessionWatchMs[0])
            }
            view.keepScreenOn = false
            FocusBoundaryState.update(left = true, right = true, up = true, down = true)
            playerManager.removeListener(raw)
            playerManager.release()
        }
    }

    // 直播换台提示：1.8 秒后消失
    LaunchedEffect(liveToastTick) {
        if (liveToastTick > 0) {
            delay(1800)
            liveToast = null
        }
    }

    // 直播模式：出错态消失（重连成功/换台）后把焦点收回到根节点，保证上下键继续可用
    LaunchedEffect(error) {
        if (liveMode && error == null) {
            delay(80)
            runCatching { liveRootRequester.requestFocus() }
        }
    }

    // 续播提示 5 秒后自动销毁；焦点离开按钮时立即销毁（在按钮的 onLostFocus 里处理）
    LaunchedEffect(item.id, resumeHintVisible) {
        if (!resumeHintVisible || liveMode) return@LaunchedEffect
        delay(5000)
        if (resumeHintVisible) {
            resumeHintVisible = false
            // 提示消失时焦点还在「从头开始」上，把它交回播放键，避免焦点落在已销毁的控件上
            if (restartHasFocus) runCatching { playPauseRequester.requestFocus() }
        }
    }

    // 首次进入：直播模式聚焦根节点接管上下键；点播有续播提示时默认焦点给「从头开始」，否则给播放/暂停键
    LaunchedEffect(item.id) {
        delay(180)
        when {
            liveMode -> runCatching { liveRootRequester.requestFocus() }
            resumeHintVisible -> runCatching { restartRequester.requestFocus() }
            else -> runCatching { playPauseRequester.requestFocus() }
        }
    }

    // 播放中 4.5s 无操作自动隐藏控制层；暂停 / 缓冲 / 出错时不隐藏
    LaunchedEffect(controlsVisible, playing, buffering, error, activePanel, interactionTick) {
        if (!liveMode && controlsVisible && activePanel == null && playing && !buffering && error == null) {
            delay(4500)
            controlsVisible = false
        }
    }

    // 浮层打开时返回键只关面板；否则点播先隐藏控制层、再按一次退出，直播直接退出。
    // 两个 BackHandler 的 enabled 互斥，避免后注册的通用 BackHandler 抢先消费返回键。
    BackHandler(enabled = activePanel != null) { closePanel() }
    BackHandler(enabled = activePanel == null) {
        if (liveMode) onBack()
        else if (error == null && controlsVisible) controlsVisible = false
        else onBack()
    }

    // 用 State 对象在 graphicsLayer 的绘制阶段读取 alpha：淡入淡出每帧只更新图层属性，
    // 不会每帧重组整个播放器（原来 controlsAlpha 在组合中读取，淡出动画期间整页 60fps 重组）
    val controlsAlpha = animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = tween(220),
        label = "controlsAlpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(
                if (liveMode) Modifier.focusRequester(liveRootRequester).focusable() else Modifier
            )
            .onPreviewKeyEvent { event ->
                // 面板打开时在父级预览阶段直接拦截返回键，避免焦点落在面板项上被子节点消费
                if (activePanel != null && event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                    if (event.type == KeyEventType.KeyDown) closePanel()
                    return@onPreviewKeyEvent true
                }
                if (liveMode) {
                    if (event.type == KeyEventType.KeyDown) {
                        val native = event.nativeKeyEvent
                        when (native.keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                                if (liveList.size > 1) {
                                    playLiveChannel((liveIndex - 1 + liveList.size) % liveList.size, showToast = true)
                                }
                                true
                            }
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (liveList.size > 1) {
                                    playLiveChannel((liveIndex + 1) % liveList.size, showToast = true)
                                }
                                true
                            }
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                            android.view.KeyEvent.KEYCODE_ENTER,
                            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                            -> {
                                if (error != null) playLiveChannel(liveIndex, showToast = false)
                                else playerManager.togglePlayPause()
                                true
                            }
                            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                playerManager.togglePlayPause()
                                true
                            }
                            // 直播不支持快进/快退
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                            android.view.KeyEvent.KEYCODE_MEDIA_REWIND,
                            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> true
                            else -> false
                        }
                    } else if (event.type == KeyEventType.KeyUp) {
                        when (event.nativeKeyEvent.keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_UP,
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                            android.view.KeyEvent.KEYCODE_ENTER,
                            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                            -> true
                            else -> false
                        }
                    } else false
                } else {
                if (error != null) return@onPreviewKeyEvent false
                val native = event.nativeKeyEvent
                if (event.type == KeyEventType.KeyDown) {
                    if (!controlsVisible) {
                        // 隐藏态：方向/确认直接唤出控制层；左右只快退/快进 10s，不唤出控制层
                        when (native.keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                playerManager.seekBy(-10_000L)
                                true
                            }
                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                playerManager.seekBy(10_000L)
                                true
                            }
                            android.view.KeyEvent.KEYCODE_DPAD_UP,
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                            android.view.KeyEvent.KEYCODE_ENTER,
                            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                            android.view.KeyEvent.KEYCODE_MENU,
                            -> {
                                if (native.keyCode == android.view.KeyEvent.KEYCODE_MENU &&
                                    switchLines.size > 1
                                ) openLinePanel() else poke()
                                true
                            }
                            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                poke()
                                playerManager.togglePlayPause()
                                true
                            }
                            android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                                playerManager.seekBy(-10_000L)
                                true
                            }
                            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                                playerManager.seekBy(10_000L)
                                true
                            }
                            else -> false
                        }
                    } else {
                        // 显示态：浮层打开时菜单键关闭面板，其余按键交给面板焦点系统
                        if (activePanel != null) {
                            if (native.keyCode == android.view.KeyEvent.KEYCODE_MENU) {
                                closePanel()
                                true
                            } else false
                        } else if (native.keyCode == android.view.KeyEvent.KEYCODE_MENU) {
                            openLinePanel()
                            true
                        } else {
                            // 任意按键刷新自动隐藏计时，按键交给焦点系统处理
                            if (native.keyCode != android.view.KeyEvent.KEYCODE_BACK) {
                                interactionTick++
                            }
                            false
                        }
                    }
                } else false
                }
            },
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = playerManager.player
                        useController = false
                        resizeMode = if (pictureRatio == "fill") {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    }
                },
                update = { view ->
                    view.player = playerManager.player
                    view.resizeMode = if (pictureRatio == "fill") {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = when (pictureRatio) {
                    "4:3" -> Modifier.fillMaxHeight().aspectRatio(4f / 3f)
                    "16:9" -> Modifier.fillMaxHeight().aspectRatio(16f / 9f)
                    else -> Modifier.fillMaxSize()
                },
            )
        }

        if (liveMode) {
            // 直播模式：无进度条 / 倍速 / 续播，常驻顶部频道信息与底部快捷键提示
            if (error == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(150.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.78f),
                                    Color.Black.copy(alpha = 0.30f),
                                    Color.Transparent,
                                )
                            )
                        ),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val liveLabel =
                        "${(liveChannel.channelNo.takeIf { it > 0 } ?: (liveIndex + 1)).toString().padStart(2, '0')} · ${liveChannel.title}"
                    Text(
                        text = liveLabel,
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(16.dp))
                    Box(
                        Modifier.clip(NovaDimens.ShapeBadge)
                            .background(Accent.copy(alpha = 0.92f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("直播", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(18.dp))
                    PlayerBrandWatermark()
                }
                Text(
                    text = "上下键换台 · 确认键暂停 / 继续 · 返回键退出",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                )
                if (buffering) {
                    BufferingIndicator(modifier = Modifier.align(Alignment.Center))
                }
                if (!playing && !buffering) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_play_rounded),
                            contentDescription = "已暂停",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                val toast = liveToast
                if (toast != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 78.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 20.dp, vertical = 9.dp),
                    ) {
                        Text(toast, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // 直播错误态：该频道暂时无信号，可重新连接或上下键换台
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Surface.copy(alpha = 0.85f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("!", color = Accent, fontSize = 30.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("该频道暂时无信号", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = liveChannel.title,
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(22.dp))
                    RetryButton(
                        text = "重新连接",
                        autoFocus = true,
                        onClick = {
                            playLiveChannel(liveIndex, showToast = false)
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "按上下键切换其他频道 · 按返回键退出",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 12.5.sp,
                    )
                }
            }
        } else if (error == null) {
            // 控制层（顶部/底部压暗渐变 + 标题/按钮都随 controlsAlpha 一起淡出，
            // 隐藏后不能留下上下两片黑色渐变压在画面上）
            // 进度区自己轮询进度，只在进度条内部重组；控制层隐藏时停止轮询
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = controlsAlpha.value }) {
                // 顶部/底部压暗渐变：白底画面上文字与控件依然清晰
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(170.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.80f), Color.Black.copy(alpha = 0.32f), Color.Transparent)
                            )
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(300.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.52f), Color.Black.copy(alpha = 0.94f))
                            )
                        ),
                )

                // 顶部：标题 + 副标题 + 品牌
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 顶部只保留片名一行（小字号），不再显示剧集名/副标题
                    Text(
                        text = item.title,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(24.dp))
                    // 右上角品牌：与 loading 同款圆头几何字形
                    PlayerBrandWatermark()
                }

                // 底部：进度条 + 圆形控制键
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 18.dp),
                ) {
                    // 续播提示（进度条上方）：5 秒自动消失，焦点一离开「从头开始」立即销毁
                    if (resumeHintVisible) {
                        Row(
                            modifier = Modifier.padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "上次看到 ${formatTime(startPositionMs)}，继续观看",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(10.dp))
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = true, rightBoundary = true,
                                upBoundary = true, downBoundary = false,
                                onFocused = {
                                    restartHasFocus = true
                                    rememberControlFocus(restartRequester)
                                },
                                onLostFocus = {
                                    restartHasFocus = false
                                    resumeHintVisible = false
                                },
                                onClick = {
                                    playerManager.seekToStart()
                                    resumeHintVisible = false
                                    runCatching { playPauseRequester.requestFocus() }
                                },
                                requester = restartRequester,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = Color.White.copy(alpha = 0.16f),
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
                                focusBorderEnabled = true,
                                focusBorderWidth = 1.5.dp,
                                focusScale = TvFocus.SCALE_PLAYER_CONTROL,
                                modifier = Modifier.height(28.dp),
                            ) { active ->
                                Box(
                                    Modifier.fillMaxHeight().padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "从头开始", color = Color.White,
                                        fontSize = 11.5.sp, fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                    PlayerProgressSection(
                        itemId = item.id,
                        playerManager = playerManager,
                        controlsVisible = controlsVisible,
                        onTogglePlay = { playerManager.togglePlayPause() },
                        onPlaybackProgress = { if (!playbackStarted) playbackStarted = true },
                        progressRequester = progressRequester,
                        onProgressFocused = { rememberControlFocus(progressRequester) },
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth()) {
                        // 三个圆按钮整体居中
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerCircleButton(
                                onClick = { seekWithHint(-10_000L) },
                                size = 44.dp,
                                leftBoundary = false,
                                requester = rewindRequester,
                                onFocused = { rememberControlFocus(rewindRequester) },
                            ) { active ->
                                SeekIcon(forward = false, active = active)
                            }
                            PlayerCircleButton(
                                onClick = { playerManager.togglePlayPause() },
                                size = 54.dp,
                                requester = playPauseRequester,
                                onFocused = { rememberControlFocus(playPauseRequester) },
                            ) { _ ->
                                Icon(
                                    painter = painterResource(
                                        if (playing) R.drawable.ic_pause else R.drawable.ic_play_rounded
                                    ),
                                    contentDescription = if (playing) "暂停" else "播放",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(if (playing) 24.dp else 26.dp),
                                )
                            }
                            PlayerCircleButton(
                                onClick = { seekWithHint(10_000L) },
                                size = 44.dp,
                                leftBoundary = false,
                                requester = forwardRequester,
                                onFocused = { rememberControlFocus(forwardRequester) },
                            ) { active ->
                                SeekIcon(forward = true, active = active)
                            }
                        }
                        // 选集 + 连播模式胶囊：放在这一行的最左侧，后面的胶囊位置保持不动
                        Row(
                            modifier = Modifier.align(Alignment.CenterStart),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasMultiEpisodes) {
                                FocusableItem(
                                    isFocusTarget = false,
                                    leftBoundary = true, rightBoundary = false,
                                    upBoundary = false, downBoundary = true,
                                    onFocused = { rememberControlFocus(episodeButtonRequester) },
                                    onClick = { openPanel(PlayerPanel.Episodes) },
                                    requester = episodeButtonRequester,
                                    shape = NovaDimens.ShapeControl,
                                    backgroundColor = Color.White.copy(alpha = 0.15f),
                                    focusedBackgroundColor = Accent,
                                    focusColor = Color.White,
                                    focusBorderEnabled = false,
                                    focusScale = TvFocus.SCALE_CARD,
                                    modifier = Modifier.height(32.dp),
                                ) {
                                    Box(
                                        Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_episodes),
                                                contentDescription = "选集",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "选集",
                                                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = !hasMultiEpisodes, rightBoundary = false,
                                upBoundary = false, downBoundary = true,
                                onFocused = { rememberControlFocus(playModeButtonRequester) },
                                onClick = { cyclePlayMode() },
                                requester = playModeButtonRequester,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = Color.White.copy(alpha = 0.15f),
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
                                focusBorderEnabled = false,
                                focusScale = TvFocus.SCALE_CARD,
                                modifier = Modifier.height(32.dp),
                            ) {
                                Box(
                                    Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            painter = painterResource(effectivePlayMode.iconRes),
                                            contentDescription = effectivePlayMode.label,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = effectivePlayMode.label,
                                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                        // 线路 + 倍速 + 睡眠定时胶囊放到这一行的最右侧边缘
                        Row(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (switchLines.size > 1) {
                                FocusableItem(
                                    isFocusTarget = false,
                                    leftBoundary = false, rightBoundary = false,
                                    upBoundary = false, downBoundary = true,
                                    onFocused = { rememberControlFocus(lineButtonRequester) },
                                    onClick = { openLinePanel() },
                                    requester = lineButtonRequester,
                                    shape = NovaDimens.ShapeControl,
                                    backgroundColor = Color.White.copy(alpha = 0.15f),
                                    focusedBackgroundColor = Accent,
                                    focusColor = Color.White,
                                    focusBorderEnabled = false,
                                    focusScale = TvFocus.SCALE_CARD,
                                    modifier = Modifier.height(32.dp),
                                ) {
                                    Box(
                                        Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "线路 ${currentLineIndex + 1}/${switchLines.size}",
                                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = false, rightBoundary = false,
                                upBoundary = false, downBoundary = true,
                                onFocused = { rememberControlFocus(speedButtonRequester) },
                                onClick = { cycleSpeed(1) },
                                requester = speedButtonRequester,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = Color.White.copy(alpha = 0.15f),
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
                                focusBorderEnabled = false,
                                focusScale = TvFocus.SCALE_CARD,
                                modifier = Modifier.height(32.dp),
                            ) {
                                Box(
                                    Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${speeds[speedIndex]}x",
                                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = false, rightBoundary = false,
                                upBoundary = false, downBoundary = true,
                                onFocused = { rememberControlFocus(ratioButtonRequester) },
                                onClick = { openPanel(PlayerPanel.Ratio) },
                                requester = ratioButtonRequester,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = Color.White.copy(alpha = 0.15f),
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
                                focusBorderEnabled = false,
                                focusScale = TvFocus.SCALE_CARD,
                                modifier = Modifier.height(32.dp),
                            ) {
                                Box(
                                    Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_picture_ratio),
                                            contentDescription = "画面比例",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = PictureRatioOptions.getOrNull(currentRatioIndex)?.second ?: "自动",
                                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = false, rightBoundary = false,
                                upBoundary = false, downBoundary = true,
                                onFocused = { rememberControlFocus(skipButtonRequester) },
                                onClick = { openPanel(PlayerPanel.Skip) },
                                requester = skipButtonRequester,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = Color.White.copy(alpha = 0.15f),
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
                                focusBorderEnabled = false,
                                focusScale = TvFocus.SCALE_CARD,
                                modifier = Modifier.height(32.dp),
                            ) { active ->
                                // 与睡眠定时同款逻辑：纯图标无文字，仅图标颜色随状态变化——
                                // 已设置跳过（片头或片尾 >0）着强调色，未设置默认白色；获焦金底白图标
                                Box(
                                    Modifier.fillMaxHeight().padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_skip_intro_outro),
                                        contentDescription = skipLabel,
                                        tint = when {
                                            active -> Color.White
                                            skipIntroSec > 0 || skipOutroSec > 0 -> Accent
                                            else -> Color.White
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            SleepTimerButton(
                                minutes = sleepMinutes,
                                requester = sleepButtonRequester,
                                onFocused = { rememberControlFocus(sleepButtonRequester) },
                                onClick = { openPanel(PlayerPanel.Sleep) },
                                onExpired = {
                                    sleepMinutes = 0
                                    playerManager.pause()
                                    controlsVisible = true
                                    poke()
                                    lineToast = "睡眠定时已到，已暂停播放"
                                },
                            )
                        }
                    }
                }
            }

            // 缓冲指示器
            if (buffering) {
                BufferingIndicator(modifier = Modifier.align(Alignment.Center))
            }

            // 暂停态：中央白色播放三角（与底部主按钮的播放图标同一种，不套多余圆环）
            if (!playing && !buffering) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play_rounded),
                        contentDescription = "已暂停",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

        } else {
            // 错误态：居中提示 + 重试
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Surface.copy(alpha = 0.85f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("!", color = Accent, fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(16.dp))
                Text("播放失败", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error.orEmpty(),
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 640.dp),
                )
                Spacer(Modifier.height(22.dp))
                RetryButton(
                    text = "重新加载",
                    autoFocus = true,
                    onClick = {
                        triedAutoLines.clear()
                        error = null
                        buffering = true
                        controlsVisible = true
                        playerManager.retry()
                    },
                )
                if (switchLines.size > 1) {
                    Spacer(Modifier.height(14.dp))
                    RetryButton(
                        text = "换一条线路",
                        autoFocus = false,
                        onClick = { openLinePanel() },
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("按返回键退出播放", color = Color.White.copy(alpha = 0.45f), fontSize = 12.5.sp)
            }
        }

        // 播放中换线路浮层：透明面板 + 三列单行紧凑卡片（序号 / 线路名 / 当前线路标签）
        if (activePanel == PlayerPanel.Line && switchLines.size > 1) {
            val lineRows = remember(switchLines, lineColumns) { switchLines.chunked(lineColumns) }
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .pointerInput(Unit) {},
                contentAlignment = Alignment.Center,
            ) {
                Column(modifier = Modifier.width(760.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.width(4.dp).height(16.dp)
                                .clip(NovaDimens.ShapeBadge).background(Accent),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text("切换线路", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "共 ${switchLines.size} 条 · 菜单 / 返回关闭",
                            color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    LazyColumn(
                        state = linePanelListState,
                        modifier = Modifier.heightIn(max = 460.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(lineRows, key = { rowIdx, _ -> rowIdx }) { rowIdx, row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { colIdx, line ->
                                    val index = rowIdx * lineColumns + colIdx
                                    val isCurrent = index == currentLineIndex
                                    val sep = line.label.indexOf(" · ")
                                    val lineName = if (sep >= 0) line.label.substring(0, sep) else line.label
                                    FocusableItem(
                                        isFocusTarget = isCurrent,
                                        leftBoundary = colIdx == 0,
                                        rightBoundary = colIdx == row.lastIndex,
                                        upBoundary = rowIdx == 0,
                                        downBoundary = rowIdx == lineRows.lastIndex,
                                        onFocused = {},
                                        onClick = { selectLine(line) },
                                        requester = if (isCurrent) lineListRequester else null,
                                        shape = NovaDimens.ShapeControl,
                                        backgroundColor = if (isCurrent) {
                                            Accent.copy(alpha = 0.22f)
                                        } else {
                                            Color.White.copy(alpha = 0.10f)
                                        },
                                        focusedBackgroundColor = Accent,
                                        focusColor = Color.White,
                                        focusBorderEnabled = false,
                                        focusScale = 1f,
                                        modifier = Modifier.width(230.dp).height(48.dp),
                                    ) { active ->
                                        Row(
                                            Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "%02d".format(index + 1),
                                                color = if (active) Color.White.copy(alpha = 0.9f)
                                                else if (isCurrent) Accent
                                                else Color.White.copy(alpha = 0.5f),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = lineName,
                                                color = if (active) Color.White
                                                else Color.White.copy(alpha = 0.92f),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (isCurrent) {
                                                Spacer(Modifier.width(6.dp))
                                                Box(
                                                    Modifier.clip(NovaDimens.ShapeBadge)
                                                        .background(
                                                            if (active) Color.White.copy(alpha = 0.22f)
                                                            else Accent.copy(alpha = 0.24f),
                                                        )
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        "当前线路",
                                                        color = if (active) Color.White else Accent,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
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
            }
        }

        // 睡眠定时浮层：与线路弹窗同款透明遮罩 + 三列单行紧凑卡片
        if (activePanel == PlayerPanel.Sleep) {
            val sleepRows = remember(sleepOptions) { sleepOptions.chunked(lineColumns) }
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .pointerInput(Unit) {},
                contentAlignment = Alignment.Center,
            ) {
                Column(modifier = Modifier.width(760.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.width(4.dp).height(16.dp)
                                .clip(NovaDimens.ShapeBadge).background(Accent),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text("睡眠定时", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "共 ${sleepOptions.size} 项 · 菜单 / 返回关闭",
                            color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        sleepRows.forEachIndexed { rowIdx, row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { colIdx, minutes ->
                                    val index = rowIdx * lineColumns + colIdx
                                    val isSelected = index == currentSleepIndex
                                    val label = if (minutes == 0) "关闭定时" else "$minutes 分钟"
                                    FocusableItem(
                                        isFocusTarget = isSelected,
                                        leftBoundary = colIdx == 0,
                                        rightBoundary = colIdx == row.lastIndex,
                                        upBoundary = rowIdx == 0,
                                        downBoundary = rowIdx == sleepRows.lastIndex,
                                        onFocused = {},
                                        onClick = { applySleepTimer(minutes) },
                                        requester = if (isSelected) sleepListRequester else null,
                                        shape = NovaDimens.ShapeControl,
                                        backgroundColor = if (isSelected) {
                                            Accent.copy(alpha = 0.22f)
                                        } else {
                                            Color.White.copy(alpha = 0.10f)
                                        },
                                        focusedBackgroundColor = Accent,
                                        focusColor = Color.White,
                                        focusBorderEnabled = false,
                                        focusScale = 1f,
                                        modifier = Modifier.width(230.dp).height(48.dp),
                                    ) { active ->
                                        Row(
                                            Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "%02d".format(index + 1),
                                                color = if (active) Color.White.copy(alpha = 0.9f)
                                                else if (isSelected) Accent
                                                else Color.White.copy(alpha = 0.5f),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = label,
                                                color = if (active) Color.White
                                                else Color.White.copy(alpha = 0.92f),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (isSelected) {
                                                Spacer(Modifier.width(6.dp))
                                                Box(
                                                    Modifier.clip(NovaDimens.ShapeBadge)
                                                        .background(
                                                            if (active) Color.White.copy(alpha = 0.22f)
                                                            else Accent.copy(alpha = 0.24f),
                                                        )
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        "当前设置",
                                                        color = if (active) Color.White else Accent,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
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
            }
        }

        // 画面比例浮层：与睡眠定时同款透明遮罩 + 两列单行紧凑卡片
        if (activePanel == PlayerPanel.Ratio) {
            val ratioColumns = 2
            val ratioRows = remember(PictureRatioOptions) { PictureRatioOptions.chunked(ratioColumns) }
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .pointerInput(Unit) {},
                contentAlignment = Alignment.Center,
            ) {
                Column(modifier = Modifier.width(760.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.width(4.dp).height(16.dp)
                                .clip(NovaDimens.ShapeBadge).background(Accent),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text("画面比例", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "共 ${PictureRatioOptions.size} 项 · 菜单 / 返回关闭",
                            color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ratioRows.forEachIndexed { rowIdx, row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { colIdx, option ->
                                    val index = rowIdx * ratioColumns + colIdx
                                    val isSelected = index == currentRatioIndex
                                    FocusableItem(
                                        isFocusTarget = isSelected,
                                        leftBoundary = colIdx == 0,
                                        rightBoundary = colIdx == row.lastIndex,
                                        upBoundary = rowIdx == 0,
                                        downBoundary = rowIdx == ratioRows.lastIndex,
                                        onFocused = {},
                                        onClick = { applyPictureRatio(option.first) },
                                        requester = if (isSelected) ratioListRequester else null,
                                        shape = NovaDimens.ShapeControl,
                                        backgroundColor = if (isSelected) {
                                            Accent.copy(alpha = 0.22f)
                                        } else {
                                            Color.White.copy(alpha = 0.10f)
                                        },
                                        focusedBackgroundColor = Accent,
                                        focusColor = Color.White,
                                        focusBorderEnabled = false,
                                        focusScale = 1f,
                                        modifier = Modifier.width(375.dp).height(48.dp),
                                    ) { active ->
                                        Row(
                                            Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "%02d".format(index + 1),
                                                color = if (active) Color.White.copy(alpha = 0.9f)
                                                else if (isSelected) Accent
                                                else Color.White.copy(alpha = 0.5f),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = option.second,
                                                color = if (active) Color.White
                                                else Color.White.copy(alpha = 0.92f),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (isSelected) {
                                                Spacer(Modifier.width(6.dp))
                                                Box(
                                                    Modifier.clip(NovaDimens.ShapeBadge)
                                                        .background(
                                                            if (active) Color.White.copy(alpha = 0.22f)
                                                            else Accent.copy(alpha = 0.24f),
                                                        )
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        "当前设置",
                                                        color = if (active) Color.White else Accent,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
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
            }
        }

        // 跳过片头片尾浮层：两行胶囊（片头 / 片尾），选择后保持打开方便连续设置
        if (activePanel == PlayerPanel.Skip) {
            PlayerSkipPanel(
                introSeconds = skipIntroSec,
                outroSeconds = skipOutroSec,
                introRequester = skipIntroRequester,
                outroRequester = skipOutroRequester,
                onSelectIntro = { applySkip(intro = it) },
                onSelectOutro = { applySkip(outro = it) },
            )
        }

        // 选集浮层：网格卡片，当前集高亮并默认聚焦，选中其它集直接换集播放
        if (activePanel == PlayerPanel.Episodes) {
            PlayerEpisodePanel(
                episodes = episodesState.value,
                currentEpisodeName = episodeTitleState.value,
                onSelect = { selectEpisode(it) },
                listState = episodePanelListState,
                currentRequester = episodeListRequester,
            )
        }

        // 线路切换轻提示
        if (lineToast != null) {
            Box(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp)
                    .clip(NovaDimens.ShapeControl)
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(lineToast.orEmpty(), color = Color.White, fontSize = 13.sp)
            }
        }
    }
}

/**
 * 睡眠定时图标胶囊：倒计时状态隔离在此组件内，到点回调 onExpired 暂停播放。
 * 纯图标无文字；仅图标颜色随状态变化：定时开启着强调色，关闭时为默认白色；按钮背景与其他胶囊一致，获焦时金底白图标。
 */
@Composable
private fun SleepTimerButton(
    minutes: Int,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onExpired: () -> Unit,
) {
    var remainingSeconds by remember(minutes) { mutableIntStateOf(minutes * 60) }
    LaunchedEffect(minutes) {
        if (minutes <= 0) return@LaunchedEffect
        val endAt = System.currentTimeMillis() + minutes * 60_000L
        while (true) {
            remainingSeconds = ((endAt - System.currentTimeMillis()) / 1000)
                .coerceAtLeast(0L).toInt()
            if (remainingSeconds <= 0) {
                onExpired()
                break
            }
            delay(1000)
        }
    }
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = false, rightBoundary = true,
        upBoundary = false, downBoundary = true,
        onFocused = onFocused,
        onClick = onClick,
        requester = requester,
        shape = NovaDimens.ShapeControl,
        backgroundColor = Color.White.copy(alpha = 0.15f),
        focusedBackgroundColor = Accent,
        focusColor = Color.White,
        focusBorderEnabled = false,
        focusScale = TvFocus.SCALE_CARD,
        modifier = Modifier.height(32.dp),
    ) { active ->
        Box(
            Modifier.fillMaxHeight().padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sleep_timer),
                contentDescription = if (minutes <= 0) "定时已关闭"
                else "睡眠定时剩余 ${remainingSeconds / 60} 分 ${remainingSeconds % 60} 秒",
                tint = when {
                    active -> Color.White
                    minutes > 0 -> Accent
                    else -> Color.White
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

/**
 * 进度轮询隔离层：position/duration 状态只住在这里，每 500ms 更新时仅重组进度条自身，
 * 不会带着 PlayerScreen 整页（AndroidView、控制层、提示层）一起重组；
 * 控制层隐藏（active=false）或直播模式时不轮询，空闲零开销。
 */
@Composable
private fun PlayerProgressSection(
    itemId: String,
    playerManager: PlayerManager,
    controlsVisible: Boolean,
    onTogglePlay: () -> Unit,
    onPlaybackProgress: () -> Unit,
    progressRequester: FocusRequester? = null,
    onProgressFocused: (() -> Unit)? = null,
) {
    var positionMs by remember(itemId) { mutableStateOf(0L) }
    var durationMs by remember(itemId) { mutableStateOf(0L) }
    var startedReported by remember(itemId) { mutableStateOf(false) }

    LaunchedEffect(itemId, controlsVisible) {
        if (!controlsVisible) return@LaunchedEffect
        while (true) {
            val pos = playerManager.currentPositionMs
            positionMs = pos
            durationMs = playerManager.durationMs
            if (pos > 0L && !startedReported) {
                startedReported = true
                onPlaybackProgress()
            }
            delay(500)
        }
    }

    PlayerProgressRow(
        positionMs = positionMs,
        durationMs = durationMs,
        onTogglePlay = onTogglePlay,
        requester = progressRequester,
        onFocused = onProgressFocused,
    )
}

/** 无边框进度条：焦点态靠「轨道变粗 + 当前点变大 + 时间文字加粗」体现，不画整行白框 */
@Composable
private fun PlayerProgressRow(
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    requester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
) {
    val internalRequester = remember { FocusRequester() }
    val focusRequester = requester ?: internalRequester
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val progress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else 0f
    val trackHeight by animateDpAsState(
        targetValue = if (focused) 8.dp else 5.dp,
        animationSpec = tween(160),
        label = "trackHeight",
    )
    val handleSize by animateDpAsState(
        targetValue = if (focused) 18.dp else 11.dp,
        animationSpec = tween(160),
        label = "handleSize",
    )
    val timeColor = if (focused) Accent else Color.White.copy(alpha = 0.78f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .focusRequester(focusRequester)
            .focusProperties {
                up = FocusRequester.Cancel
            }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    FocusBoundaryState.update(left = true, right = true, up = true, down = true)
                    onFocused?.invoke()
                }
            }
            .onKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent false
                when (native.keyCode) {
                    // 控制层显示态下左右键只做焦点导航，不切进度；切进度仅限隐藏态快捷键与快退/快进按钮
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> false
                    android.view.KeyEvent.KEYCODE_DPAD_UP -> true
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                    -> {
                        onTogglePlay()
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTogglePlay() })
            }
            .hoverable(interactionSource)
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatTime(positionMs),
            color = timeColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(14.dp))
        BoxWithConstraints(
            modifier = Modifier.weight(1f).height(46.dp),
        ) {
            val fraction = progress
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f)),
            )
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(fraction)
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(AccentEnd, Accent))),
                )
            }
            if (durationMs > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (maxWidth - handleSize) * fraction)
                        .size(handleSize)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = if (durationMs > 0) formatTime(durationMs) else "--:--",
            color = timeColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** 播放器右上角品牌角标：TV. 图标 + 与 loading 同款圆头几何 NeoTV 字形，整体低透明度 */
@Composable
private fun PlayerBrandWatermark(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.graphicsLayer { alpha = 0.62f },
    ) {
        Image(
            painter = painterResource(R.drawable.player_brand),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(4.dp))
        Image(
            painter = painterResource(R.drawable.ic_brand_neo),
            contentDescription = "Neo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.width(28.dp).height(12.dp),
        )
        Icon(
            painter = painterResource(R.drawable.ic_brand_tv),
            contentDescription = "TV",
            tint = Accent,
            modifier = Modifier.width(21.dp).height(12.dp),
        )
    }
}

/**
 * 播放器圆形图标按钮：播放/暂停为主按钮（Accent 实心），快退/快进为玻璃拟态半透明圆。
 * 焦点态：放大 + 白色描边 + 投影；越界方向自己消费，避免焦点被系统清掉。
 */
@Composable
private fun PlayerCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    leftBoundary: Boolean = false,
    rightBoundary: Boolean = false,
    requester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    content: @Composable (active: Boolean) -> Unit,
) {
    val internalRequester = remember { FocusRequester() }
    val focusRequester = requester ?: internalRequester
    val interactionSource = remember { MutableInteractionSource() }

    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = isFocused || isHovered || isPressed

    // 去掉阴影模糊（TV 上开销大），缩放走弹簧并在 graphicsLayer 绘制阶段读取，避免每帧重组
    val scaleState = animateFloatAsState(
        targetValue = if (active) 1.12f else 1f,
        animationSpec = if (active) TvFocus.FOCUS_SPRING else TvFocus.UNFOCUS_SPRING,
        label = "playerBtnScale",
    )
    // 焦点态只给背景色，不画边框；平时统一半透明底
    val background by animateColorAsState(
        targetValue = if (active) Accent else Color.White.copy(alpha = 0.15f),
        animationSpec = tween(160),
        label = "playerBtnBg",
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scaleState.value
                scaleY = scaleState.value
            }
            .clip(CircleShape)
            .background(background)
            .then(
                if (active) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                else Modifier
            )
            .pointerInput(Unit) { detectTapGestures(onTap = { onClick() }) }
            .hoverable(interactionSource)
            .focusRequester(focusRequester)
            .focusProperties {
                down = FocusRequester.Cancel
                if (leftBoundary) left = FocusRequester.Cancel
                if (rightBoundary) right = FocusRequester.Cancel
            }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    FocusBoundaryState.update(left = true, right = true, up = true, down = true)
                    onFocused?.invoke()
                }
            }
            .onKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent false
                when (native.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                    -> {
                        onClick()
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> true
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> if (leftBoundary) true else false
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> if (rightBoundary) true else false
                    else -> false
                }
            }
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        content(active)
    }
}

/** 快退/快进 10s 图标：循环箭头 + 中央 10 */
@Composable
private fun SeekIcon(
    forward: Boolean,
    active: Boolean,
    size: Dp = 26.dp,
) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(R.drawable.ic_replay),
            contentDescription = if (forward) "快进 10 秒" else "快退 10 秒",
            tint = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = if (forward) -1f else 1f },
        )
        Text(
            text = "10",
            color = Color.White,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** 缓冲中的品牌光效 loading（与音乐模块统一） */
@Composable
private fun BufferingIndicator(modifier: Modifier = Modifier) {
    MusicLoading(modifier)
}

/** 错误态重试按钮：主色胶囊 + 白描边焦点态 */
@Composable
private fun RetryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = isFocused || isHovered || isPressed

    LaunchedEffect(Unit) {
        if (autoFocus) {
            delay(180)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val scaleState = animateFloatAsState(
        targetValue = if (active) 1.06f else 1f,
        animationSpec = if (active) TvFocus.FOCUS_SPRING else TvFocus.UNFOCUS_SPRING,
        label = "retryScale",
    )
    val retryBackground by animateColorAsState(
        targetValue = if (active) Accent else Accent.copy(alpha = 0.72f),
        animationSpec = tween(160),
        label = "retryBg",
    )

    Box(
        modifier = modifier
            .height(NovaDimens.ActionHeight)
            .graphicsLayer {
                scaleX = scaleState.value
                scaleY = scaleState.value
            }
            .clip(NovaDimens.ShapeAction)
            .background(retryBackground)
            .then(
                if (active) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.6f), NovaDimens.ShapeAction)
                else Modifier
            )
            .pointerInput(Unit) { detectTapGestures(onTap = { onClick() }) }
            .hoverable(interactionSource)
            .focusRequester(focusRequester)
            .focusProperties {
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    FocusBoundaryState.update(left = true, right = true, up = true, down = true)
                }
            }
            .onKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent false
                when (native.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                    -> {
                        onClick()
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_UP,
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                    -> true
                    else -> false
                }
            }
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
