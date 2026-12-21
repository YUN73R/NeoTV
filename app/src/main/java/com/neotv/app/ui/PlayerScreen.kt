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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.neotv.app.model.MediaItem
import com.neotv.app.player.PlayerListener
import com.neotv.app.player.PlayerManager
import com.neotv.app.theme.Accent
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.Surface
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.delay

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

    // 快进/快退的中央反馈提示（sign + id，连续按同方向也能重新计时）
    var seekHintDelta by remember { mutableStateOf(0) }
    var seekHintId by remember { mutableStateOf(0) }

    val playPauseRequester = remember { FocusRequester() }
    val restartRequester = remember { FocusRequester() }
    // 倍速：左右键在小胶囊上循环切换，告诉 PlayerManager 设置到播放器
    val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    var speedIndex by remember { mutableStateOf(2) }

    fun cycleSpeed(delta: Int) {
        speedIndex = (speedIndex + delta + speeds.size) % speeds.size
        playerManager.setSpeed(speeds[speedIndex])
        controlsVisible = true
        interactionTick++
    }
    // 续播提示：只有确实带进度进入时才出现；5 秒后或焦点离开「从头开始」立即销毁
    var resumeHintVisible by remember { mutableStateOf(startPositionMs > 0L) }
    var restartHasFocus by remember { mutableStateOf(false) }

    fun poke() {
        controlsVisible = true
        interactionTick++
    }

    fun seekWithHint(deltaMs: Long) {
        playerManager.seekBy(deltaMs)
        seekHintDelta = if (deltaMs >= 0) 1 else -1
        seekHintId++
        poke()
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
                if (isPlaying) playbackStarted = true
            }

            override fun onBufferingChanged(bufferingNow: Boolean) {
                buffering = bufferingNow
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
                    error = message
                    buffering = false
                }
            }
        })
        if (liveMode) {
            val startIndex = liveList.indexOfFirst { it.id == item.id }.let { if (it < 0) 0 else it }
            playLiveChannel(startIndex, showToast = false)
        } else {
            playerManager.play(item.sourceUrl, startPositionMs)
        }
        onDispose {
            // 记观看进度：刚开播(<10s)或已看到结尾(距结束<15s)不记，避免续播卡在片尾；直播不记
            if (!liveMode && playbackStarted) {
                val pos = playerManager.currentPositionMs
                val dur = playerManager.durationMs
                onSaveProgress(if (dur > 0 && pos > 10_000 && pos < dur - 15_000) pos else 0L, dur)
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
    LaunchedEffect(controlsVisible, playing, buffering, error, interactionTick) {
        if (!liveMode && controlsVisible && playing && !buffering && error == null) {
            delay(4500)
            controlsVisible = false
        }
    }

    // 快进/快退提示 950ms 后消失
    LaunchedEffect(seekHintId) {
        if (seekHintId > 0) {
            delay(950)
            seekHintDelta = 0
        }
    }

    // 点播：控制层显示时按返回键先隐藏控制层，再按一次才退出；直播：返回键直接退出
    BackHandler {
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
                        // 隐藏态：方向/确认直接唤出控制层；左右先执行 10s 快退/快进
                        when (native.keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                seekWithHint(-10_000L)
                                true
                            }
                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                seekWithHint(10_000L)
                                true
                            }
                            android.view.KeyEvent.KEYCODE_DPAD_UP,
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                            android.view.KeyEvent.KEYCODE_ENTER,
                            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                            android.view.KeyEvent.KEYCODE_MENU,
                            -> {
                                poke()
                                true
                            }
                            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                poke()
                                playerManager.togglePlayPause()
                                true
                            }
                            android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                                seekWithHint(-10_000L)
                                true
                            }
                            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                                seekWithHint(10_000L)
                                true
                            }
                            else -> false
                        }
                    } else {
                        // 显示态：任意按键刷新自动隐藏计时，按键交给焦点系统处理
                        if (native.keyCode != android.view.KeyEvent.KEYCODE_BACK) {
                            interactionTick++
                        }
                        false
                    }
                } else false
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = playerManager.player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = { it.player = playerManager.player },
            modifier = Modifier.fillMaxSize(),
        )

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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(22.dp)) {
                        Image(
                            painter = painterResource(R.drawable.player_brand),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(20.dp).graphicsLayer { alpha = 0.6f },
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "NeoTV", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                            modifier = Modifier.wrapContentHeight(Alignment.CenterVertically),
                        )
                    }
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
                            painter = painterResource(R.drawable.ic_play),
                            contentDescription = "已暂停",
                            tint = Color.White,
                            modifier = Modifier.offset(x = 2.dp).size(34.dp),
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
                    // 右上角品牌：logo + 文字，整体 60% 透明度；文字缩小并与图标中线对齐
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(22.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.player_brand),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { alpha = 0.6f },
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "NeoTV", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                            modifier = Modifier.wrapContentHeight(Alignment.CenterVertically),
                        )
                    }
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
                                onFocused = { restartHasFocus = true },
                                onLostFocus = {
                                    restartHasFocus = false
                                    resumeHintVisible = false
                                },
                                onClick = {
                                    playerManager.seekToStart()
                                    seekHintDelta = 0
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
                                focusScale = 1.05f,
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
                        onSeekBy = { delta -> seekWithHint(delta) },
                        onTogglePlay = { playerManager.togglePlayPause() },
                        onPlaybackProgress = { if (!playbackStarted) playbackStarted = true },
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
                                leftBoundary = true,
                            ) { active ->
                                SeekIcon(forward = false, active = active)
                            }
                            PlayerCircleButton(
                                onClick = { playerManager.togglePlayPause() },
                                size = 54.dp,
                                requester = playPauseRequester,
                            ) { _ ->
                                Icon(
                                    painter = painterResource(
                                        if (playing) R.drawable.ic_pause else R.drawable.ic_play
                                    ),
                                    contentDescription = if (playing) "暂停" else "播放",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .offset(x = if (playing) 0.dp else 2.dp)
                                        .size(if (playing) 24.dp else 26.dp),
                                )
                            }
                            PlayerCircleButton(
                                onClick = { seekWithHint(10_000L) },
                                size = 44.dp,
                                leftBoundary = false,
                            ) { active ->
                                SeekIcon(forward = true, active = active)
                            }
                        }
                        // 倍速胶囊放到这一行的最右侧边缘
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = false, rightBoundary = true,
                            upBoundary = false, downBoundary = true,
                            onFocused = {},
                            onClick = { cycleSpeed(1) },
                            shape = NovaDimens.ShapeControl,
                            backgroundColor = Color.White.copy(alpha = 0.15f),
                            focusedBackgroundColor = Accent,
                            focusColor = Color.White,
                            focusBorderEnabled = false,
                            focusScale = 1.06f,
                            modifier = Modifier.align(Alignment.CenterEnd).height(32.dp),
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
                        painter = painterResource(R.drawable.ic_play),
                        contentDescription = "已暂停",
                        tint = Color.White,
                        modifier = Modifier.offset(x = 2.dp).size(34.dp),
                    )
                }
            }

            // 快进 / 快退反馈胶囊
            if (seekHintDelta != 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.66f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SeekIcon(forward = seekHintDelta > 0, active = true, size = 24.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (seekHintDelta > 0) "快进 10 秒" else "快退 10 秒",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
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
                        error = null
                        buffering = true
                        controlsVisible = true
                        playerManager.retry()
                    },
                )
                Spacer(Modifier.height(14.dp))
                Text("按返回键退出播放", color = Color.White.copy(alpha = 0.45f), fontSize = 12.5.sp)
            }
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
    onSeekBy: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPlaybackProgress: () -> Unit,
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
        onSeekBy = onSeekBy,
        onTogglePlay = onTogglePlay,
    )
}

/** 无边框进度条：焦点态靠「轨道变粗 + 当前点变大 + 时间文字加粗」体现，不画整行白框 */
@Composable
private fun PlayerProgressRow(
    positionMs: Long,
    durationMs: Long,
    onSeekBy: (Long) -> Unit,
    onTogglePlay: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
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
                }
            }
            .onKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent false
                when (native.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onSeekBy(-10_000L)
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onSeekBy(10_000L)
                        true
                    }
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

/** 缓冲中的旋转圆弧指示器 + 文案，叠在视频画面上有暗底保证可见 */
@Composable
private fun BufferingIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "buffering")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
        ),
        label = "bufferingAngle",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 转圈与文字都不加背景底：直接叠在画面上，和暂停态图标保持一致的干净样式
        Box(
            modifier = Modifier.size(68.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier.size(44.dp).graphicsLayer { rotationZ = angle },
            ) {
                val stroke = 3.6.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(
                    color = Color.White.copy(alpha = 0.32f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = Accent,
                    startAngle = -90f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "正在缓冲…",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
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
