package com.neotv.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.neotv.app.R
import com.neotv.app.model.LyricLine
import com.neotv.app.model.MusicPlaySource
import com.neotv.app.model.MusicTrack
import com.neotv.app.player.PlayerManager
import com.neotv.app.theme.Accent
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.Gold
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt


/** 全屏播放器播放模式：列表循环 / 单曲循环 / 随机播放（点击按钮依次切换） */
enum class PlayMode(val label: String, val iconRes: Int) {
    LIST_LOOP("列表循环", R.drawable.ic_repeat_all),
    SINGLE_LOOP("单曲循环", R.drawable.ic_repeat_one),
    SHUFFLE("随机播放", R.drawable.ic_shuffle);

    fun next(): PlayMode = when (this) {
        LIST_LOOP -> SINGLE_LOOP
        SINGLE_LOOP -> SHUFFLE
        SHUFFLE -> LIST_LOOP
    }
}

/** 全屏播放器：封面唱片 + 歌词 + 控制条 + 播放队列 */
@Composable
internal fun MusicPlayerView(
    manager: PlayerManager,
    track: MusicTrack,
    queue: List<MusicTrack>,
    currentIndex: Int,
    isPlaying: Boolean,
    source: MusicPlaySource?,
    lyrics: List<LyricLine>,
    /** 播放进度/总时长以 State 传入：只在进度条与歌词面板内部读取，避免整页每 350ms 重组 */
    positionState: State<Long>,
    durationState: State<Long>,
    resolving: Boolean,
    error: String?,
    showQueue: Boolean,
    onToggleQueue: () -> Unit,
    playMode: PlayMode,
    onCyclePlayMode: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onPlayClick: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onBack: () -> Unit,
    onPlayMv: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenSinger: () -> Unit,
    queueButtonRequester: FocusRequester,
    modeButtonRequester: FocusRequester,
    playButtonRequester: FocusRequester,
    albumButtonRequester: FocusRequester,
    artistButtonRequester: FocusRequester,
    /** 播放器是否处于激活（全屏可见、未被 MV/抽屉遮挡）状态：以 State 下沉，
     *  焦点资格 / 进度刷新 / 歌词同步 / 唱片旋转都在内部按需读取，切换可见性不触发整树重组 */
    activeState: State<Boolean>,
) {
    val hasMv = !track.mvVid.isNullOrBlank()
    val mvRequester = remember { FocusRequester() }
    val closeRequester = remember { FocusRequester() }
    val prevRequester = remember { FocusRequester() }
    val nextRequester = remember { FocusRequester() }
    val sliderRequester = remember { FocusRequester() }

    // 每次展开全屏后把焦点落到播放键（预挂载期间 active=false 不会抢焦点）
    LaunchedEffect(activeState) {
        snapshotFlow { activeState.value }.collectLatest { active ->
            if (active) {
                delay(160)
                runCatching { playButtonRequester.requestFocus() }
            }
        }
    }

    // 播放队列焦点：打开落焦当前歌曲并居中，关闭回到队列按钮
    val queueListState = rememberLazyListState()
    val queueFollower = rememberFocusCentering()
    val currentSongRequester = remember { FocusRequester() }
    var queueWasShown by remember { mutableStateOf(false) }
    LaunchedEffect(showQueue) {
        if (showQueue) {
            queueWasShown = true
            delay(240)
            val target = currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            // 直接瞬时把当前歌曲滚到视口正中，落焦后不会贴底/贴顶
            runCatching { queueListState.moveItemToCenter(target, animated = false) }
            // 等入场动画把列表组合出来后请求焦点；一旦成功立刻停手，
            // 不能在后续几帧反复 requestFocus，否则用户刚按下方向键焦点又会被拽回当前歌曲
            for (attempt in 0 until 12) {
                delay(40)
                if (runCatching { currentSongRequester.requestFocus() }.isSuccess) break
            }
        } else if (queueWasShown) {
            queueWasShown = false
            queueFollower.cancel()
            // 队列关闭时立即把焦点交给队列按钮，不等出场动画结束，避免焦点先闪到收起按钮再跳回；
            // 成功后即停，避免在后续几帧把用户刚移走的方向焦点又拽回队列按钮
            if (!runCatching { queueButtonRequester.requestFocus() }.isSuccess) {
                for (attempt in 0 until 4) {
                    delay(40)
                    if (runCatching { queueButtonRequester.requestFocus() }.isSuccess) break
                }
            }
        }
    }

    // 唱片匀速旋转：暂停停在当前角度，恢复接着转；每圈 +360 避免回跳；切歌从 0 重新开始。
    // 预挂载隐藏期间不旋转，避免后台每帧刷新的无谓开销
    val discRotation = remember(track.id) { Animatable(0f) }
    LaunchedEffect(isPlaying, track.id, activeState) {
        snapshotFlow { activeState.value }.collectLatest { active ->
            if (isPlaying && active) {
                while (true) {
                    val start = discRotation.value
                    discRotation.animateTo(start + 360f, tween(24000, easing = LinearEasing))
                }
            } else {
                discRotation.stop()
            }
        }
    }

    val noSource = error != null && source == null
    val qualityText = when {
        noSource -> "无音源"
        source != null -> if (source.from == "qq") "QQ 音乐 · ${source.quality}" else source.quality
        else -> ""
    }
    // 顶栏状态：解析音源时直接把「正在解析」写在这里，解析完成 / 正常播放显示「正在播放」
    val statusText = when {
        source != null -> "正在播放"
        error != null -> "解析失败"
        resolving -> "正在解析音源…"
        else -> "正在播放"
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color(0xFF07070B))
            // 全屏播放器自身吃掉非按钮区域的点击：面板底层是全屏列表/迷你条，
            // 鼠标或触屏点空白处会穿透命中下层歌曲行，导致误切歌
            .pointerInput(Unit) { detectTapGestures(onTap = {}) },
    ) {
        PlayerBackdrop(track.coverUrl)

        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 10.dp)) {
            // ---- 顶栏：收起 | 正在播放 + 音质 | 队列位置 ----
            Box(Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.Center) {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = false,
                    canFocusEnabledState = activeState,
                    // 向下先到进度条（与从进度条按上键回收起按钮对称），不再直接跳到播放按钮
                    downFocus = sliderRequester,
                    requester = closeRequester,
                    onFocused = {}, onClick = { onBack() },
                    shape = CircleShape,
                    backgroundColor = Color.White.copy(alpha = 0.10f),
                    focusedBackgroundColor = Accent,
                    focusBorderWidth = 2.dp,
                    focusScale = TvFocus.SCALE_ICON,
                    modifier = Modifier.align(Alignment.CenterStart).size(30.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_down),
                            contentDescription = "收起播放器",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        statusText,
                        color = if (error != null && source == null) Color(0xFFFF8A8A) else Color.White.copy(alpha = 0.52f),
                        fontSize = 10.sp,
                        letterSpacing = 1.5.sp,
                    )
                    if (qualityText.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        val pillColor = if (noSource) Color(0xFFFF6B6B) else Accent
                        Row(
                            Modifier.clip(CircleShape)
                                .background(pillColor.copy(alpha = 0.16f))
                                .border(1.dp, pillColor.copy(alpha = 0.40f), CircleShape)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(4.dp).clip(CircleShape).background(pillColor))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                qualityText,
                                color = if (noSource) Color(0xFFFF8A8A) else Accent,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                if (queue.isNotEmpty()) {
                    Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${currentIndex + 1}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            " / ${queue.size}",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 10.sp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))

            // ---- 中部：左唱片 + 歌曲信息 / 右歌词 ----
            // 高分辨率 / 大屏设备上按可用高度、宽度等比放大唱片与文字，避免固定 dp 显得过小
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val discSize = minOf(maxHeight * 0.55f, maxWidth * 0.30f)
            val discScale = (discSize / 136.dp).coerceIn(1f, 1.8f)
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                Column(
                    Modifier.width(discSize * 1.18f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(discSize).drawBehind {
                            val glowR = size.minDimension * 0.80f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Accent.copy(alpha = 0.14f),
                                        Accent.copy(alpha = 0.04f),
                                        Color.Transparent,
                                    ),
                                    center = center,
                                    radius = glowR,
                                ),
                                radius = glowR,
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.fillMaxSize()
                                .graphicsLayer { rotationZ = discRotation.value }
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(Color(0xFF23232B), Color(0xFF14141A), Color(0xFF07070A)),
                                    ),
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                                .drawBehind {
                                    val r = size.minDimension / 2f
                                    listOf(0.93f, 0.85f, 0.78f).forEach { f ->
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.05f),
                                            radius = r * f,
                                            style = Stroke(width = 1.dp.toPx()),
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            MusicCover(
                                url = track.coverUrl,
                                modifier = Modifier.size(discSize * 0.72f),
                                shape = CircleShape,
                                iconSize = 24.dp * discScale,
                            )
                            Box(
                                Modifier.size(discSize * 0.72f).clip(CircleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                            )
                            Box(
                                Modifier.size(18.dp * discScale).clip(CircleShape)
                                    .background(Color(0xFF0B0B10))
                                    .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(4.dp * discScale).clip(CircleShape).background(Accent))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp * discScale))
                    Text(
                        track.title,
                        color = Color.White,
                        fontSize = 17.sp * discScale,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(2.dp * discScale))
                    Text(
                        track.artist,
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 11.5.sp * discScale,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Spacer(Modifier.height(3.dp * discScale))
                        Text(
                            error,
                            color = Color(0xFFFF8080),
                            fontSize = 10.sp * discScale,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))

                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                    // 当前歌词行由进度派生：进度 350ms 更新但行未变时不触发歌词区重组，
                    // 只有真正换行时才重组歌词区并触发滚动动画
                    val currentLine by remember(lyrics, activeState) {
                        derivedStateOf {
                            // 预挂载隐藏时不订阅进度：避免后台每 350ms 触发歌词区计算/重组
                            if (!activeState.value) return@derivedStateOf 0
                            val pos = positionState.value
                            var idx = -1
                            for (i in lyrics.indices) {
                                if (lyrics[i].timeMs <= pos) idx = i else break
                            }
                            idx
                        }
                    }
                    val density = LocalDensity.current
                    val viewportPx = constraints.maxHeight.toFloat()
                    val lineHeight = 34.dp
                    val linePx = with(density) { lineHeight.toPx() }
                    val padPx = ((viewportPx - linePx) / 2f).coerceAtLeast(0f)
                    val padDp = with(density) { padPx.toDp() }
                    // 只渲染当前行上下若干行：整首歌词几十行全部组合/排版在首次进入全屏时非常耗时，
                    // 窗口外本来就被上下渐隐遮罩盖住，按行高窗口化后组合量从几十行降到十几行
                    val lyricWindow = ((viewportPx / 2f) / linePx).toInt().coerceIn(4, 14) + 3
                    // 歌词滚动位置（px）：两层歌词共用同一个偏移，保证清晰层与模糊层完全对齐
                    val lyricOffset = remember { Animatable(0f) }

                    // 固定行高 + 上下半屏留白：当前行中心始终对齐歌词区中线
                    LaunchedEffect(lyrics, currentLine, viewportPx) {
                        if (lyrics.isNotEmpty() && viewportPx > 0f) {
                            val idx = currentLine.coerceIn(0, lyrics.lastIndex)
                            val target = (idx * linePx).roundToInt().toFloat()
                            runCatching {
                                if (currentLine <= 0) lyricOffset.snapTo(target)
                                else lyricOffset.animateTo(target, tween(320, easing = TvFocus.SCROLL_EASING))
                            }
                        }
                    }

                    if (lyrics.isEmpty()) {
                        Column(
                            Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 解析音源中：用主题色环形进度替代音符占位，和列表 / 搜索加载态一致
                            if (resolving && error == null) {
                                CircularProgressIndicator(
                                    color = Accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(30.dp),
                                )
                            } else {
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.06f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_music_note),
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.42f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                when {
                                    error != null -> error
                                    resolving -> "正在解析播放源…"
                                    else -> "暂无歌词"
                                },
                                color = if (error != null) Color(0xFFFF8080) else Color.White.copy(alpha = 0.68f),
                                fontSize = 12.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 240.dp),
                            )
                            if (error != null || !resolving) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (error != null) "按确定键重试" else "纯音乐，请欣赏",
                                    color = Color.White.copy(alpha = 0.34f),
                                    fontSize = 10.5.sp,
                                )
                            }
                        }
                    } else {
                        // 上下两端渐隐：文字保持清晰，只通过竖向透明度蒙版让靠近上/下
                        // 两端的行逐渐变淡直至透明（不做高斯模糊，避免文字糊成一片）
                        val safeViewportPx = viewportPx.coerceAtLeast(1f)
                        val ramp = with(density) { 96.dp.toPx() }.coerceAtMost(safeViewportPx * 0.32f)
                        val rampFraction = (ramp / safeViewportPx).coerceIn(0.05f, 0.45f)
                        val edgeMask = Brush.verticalGradient(
                            0f to Color.Transparent,
                            rampFraction to Color.Black,
                            1f - rampFraction to Color.Black,
                            1f to Color.Transparent,
                        )
                        Box(
                            Modifier.fillMaxSize().clipToBounds()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(brush = edgeMask, blendMode = BlendMode.DstIn)
                                },
                        ) {
                            Column(
                                Modifier.fillMaxWidth()
                                    // 内容总高超过视口（上下各半屏留白）：必须解除高度限制，
                                    // 否则 Column 只布局第一屏的行，上移后整列都看不见
                                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                    .offset { IntOffset(0, -lyricOffset.value.roundToInt()) }
                                    .padding(horizontal = 4.dp),
                            ) {
                                val winStart = (currentLine - lyricWindow).coerceAtLeast(0)
                                val winEnd = (currentLine + lyricWindow).coerceAtMost(lyrics.lastIndex)
                                // 用留白补齐窗口外的行高，保证当前行和整列偏移对齐不变
                                val topPadDp = with(density) { (padPx + winStart * linePx).toDp() }
                                val bottomPadDp = with(density) {
                                    (padPx + (lyrics.lastIndex - winEnd) * linePx).toDp()
                                }
                                Spacer(Modifier.height(topPadDp))
                                for (index in winStart..winEnd) {
                                    val line = lyrics[index]
                                    val active = index == currentLine
                                    Box(
                                        Modifier.fillMaxWidth().height(lineHeight),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            line.text,
                                            color = if (active) Color.White else Color.White.copy(alpha = 0.38f),
                                            fontSize = if (active) 17.sp else 12.5.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(bottomPadDp))
                            }
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(2.dp))

            // ---- 底部控制台：时间轴 + 播放控制 + 队列 ----
            // 进度条与时间显示单独成组件：只有它订阅 positionState / durationState，
            // 进度刷新和滑块平滑动画不会重组整页播放器
            PlayerProgressRow(
                manager = manager,
                positionState = positionState,
                durationState = durationState,
                activeState = activeState,
                sliderRequester = sliderRequester,
                upFocus = closeRequester,
                downFocus = playButtonRequester,
                onPlayClick = onPlayClick,
            )
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(46.dp)) {
                // 左侧：专辑 / 歌手入口（对应极简TV 点击歌名/歌手进入的详情页）
                Row(
                    Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = true, rightBoundary = false,
                        upBoundary = false, downBoundary = false,
                        canFocusEnabledState = activeState,
                        upFocus = sliderRequester,
                        onRightKey = { runCatching { artistButtonRequester.requestFocus() } },
                        requester = albumButtonRequester,
                        onFocused = {},
                        onClick = onOpenAlbum,
                        shape = CircleShape,
                        backgroundColor = Color.White.copy(alpha = 0.08f),
                        focusedBackgroundColor = Accent,
                        focusBorderWidth = 2.dp,
                        focusScale = TvFocus.SCALE_CARD,
                        modifier = Modifier.width(42.dp).height(30.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_album),
                                contentDescription = "专辑",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = false, rightBoundary = false,
                        upBoundary = false, downBoundary = false,
                        canFocusEnabledState = activeState,
                        upFocus = sliderRequester,
                        onLeftKey = { runCatching { albumButtonRequester.requestFocus() } },
                        onRightKey = { runCatching { prevRequester.requestFocus() } },
                        requester = artistButtonRequester,
                        onFocused = {},
                        onClick = onOpenSinger,
                        shape = CircleShape,
                        backgroundColor = Color.White.copy(alpha = 0.08f),
                        focusedBackgroundColor = Accent,
                        focusBorderWidth = 2.dp,
                        focusScale = TvFocus.SCALE_CARD,
                        modifier = Modifier.width(42.dp).height(30.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_artist),
                                contentDescription = "歌手",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerCircleButton(
                        iconRes = R.drawable.ic_skip_back, desc = "上一首",
                        size = 34.dp, iconSize = 15.dp,
                        requester = prevRequester,
                        leftBoundary = false,
                        canFocusEnabledState = activeState,
                        upFocus = sliderRequester,
                        onLeftKey = { runCatching { artistButtonRequester.requestFocus() } },
                        onRightKey = { runCatching { playButtonRequester.requestFocus() } },
                    ) { onPrev() }
                    Spacer(Modifier.width(16.dp))
                    PlayerCircleButton(
                        iconRes = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_rounded,
                        desc = if (isPlaying) "暂停" else "播放",
                        size = 46.dp, iconSize = 20.dp, primary = true,
                        requester = playButtonRequester,
                        canFocusEnabledState = activeState,
                        upFocus = sliderRequester,
                        onLeftKey = { runCatching { prevRequester.requestFocus() } },
                        onRightKey = { runCatching { nextRequester.requestFocus() } },
                    ) { onPlayClick() }
                    Spacer(Modifier.width(16.dp))
                    PlayerCircleButton(
                        iconRes = R.drawable.ic_skip_forward, desc = "下一首",
                        size = 34.dp, iconSize = 15.dp,
                        requester = nextRequester,
                        canFocusEnabledState = activeState,
                        upFocus = sliderRequester,
                        onLeftKey = { runCatching { playButtonRequester.requestFocus() } },
                        onRightKey = {
                            runCatching {
                                (if (hasMv) mvRequester else modeButtonRequester).requestFocus()
                            }
                        },
                    ) { onNext() }
                }
                Row(
                    Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasMv) {
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = false, rightBoundary = false,
                            upBoundary = false, downBoundary = false,
                            canFocusEnabledState = activeState,
                            upFocus = sliderRequester,
                            requester = mvRequester,
                            onFocused = {},
                            onLeftKey = { runCatching { nextRequester.requestFocus() } },
                            onRightKey = { runCatching { modeButtonRequester.requestFocus() } },
                            onClick = onPlayMv,
                            shape = CircleShape,
                            // 主题色 50% → 辅助色 50% 渐变背景，获焦时同一渐变提亮
                            backgroundColor = Color.Transparent,
                            backgroundBrush = Brush.linearGradient(
                                colorStops = arrayOf(
                                    0f to Accent,
                                    0.50f to Accent,
                                    1f to Gold,
                                )
                            ),
                            focusedBackgroundBrush = Brush.linearGradient(
                                colorStops = arrayOf(
                                    0f to androidx.compose.ui.graphics.lerp(Accent, Color.White, 0.14f),
                                    0.50f to androidx.compose.ui.graphics.lerp(Accent, Color.White, 0.14f),
                                    1f to androidx.compose.ui.graphics.lerp(Gold, Color.White, 0.14f),
                                )
                            ),
                            focusBorderWidth = 2.dp,
                            focusScale = TvFocus.SCALE_CARD,
                            modifier = Modifier.width(52.dp).height(32.dp),
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(R.drawable.ic_mv),
                                    contentDescription = "播放MV",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.width(26.dp).height(13.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    // 播放模式切换：列表循环 → 单曲循环 → 随机播放
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = false, rightBoundary = false,
                        upBoundary = false, downBoundary = false,
                        canFocusEnabledState = activeState,
                        upFocus = sliderRequester,
                        requester = modeButtonRequester,
                        onFocused = {},
                        onLeftKey = {
                            runCatching {
                                (if (hasMv) mvRequester else nextRequester).requestFocus()
                            }
                        },
                        onRightKey = { runCatching { queueButtonRequester.requestFocus() } },
                        onClick = { onCyclePlayMode() },
                        shape = CircleShape,
                        backgroundColor = if (playMode == PlayMode.LIST_LOOP) Color.White.copy(alpha = 0.08f)
                        else Accent.copy(alpha = 0.26f),
                        focusedBackgroundColor = Accent,
                        focusBorderWidth = 2.dp,
                        focusScale = TvFocus.SCALE_CARD,
                        modifier = Modifier.width(42.dp).height(30.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(playMode.iconRes),
                                contentDescription = playMode.label,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = false, rightBoundary = true,
                        upBoundary = false, downBoundary = false,
                        canFocusEnabledState = activeState,
                        upFocus = sliderRequester,
                        requester = queueButtonRequester,
                        onFocused = {},
                        onLeftKey = {
                            runCatching { modeButtonRequester.requestFocus() }
                        },
                        onClick = { onToggleQueue() },
                        shape = CircleShape,
                        backgroundColor = if (showQueue) Accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                        focusedBackgroundColor = Accent,
                        focusBorderWidth = 2.dp,
                        focusScale = TvFocus.SCALE_CARD,
                        modifier = Modifier.height(32.dp),
                    ) {
                        Row(
                            Modifier.fillMaxHeight().padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_queue_list),
                                contentDescription = "播放队列",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("${queue.size}", color = Color.White.copy(alpha = 0.78f), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // ---- 播放队列抽屉：浮层，收起后焦点回到队列按钮 ----
        AnimatedVisibility(
            visible = showQueue,
            // 从屏幕右侧滑入 / 滑出，配合轻微淡入淡出
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(260, easing = LinearOutSlowInEasing),
            ) + fadeIn(tween(220)),
            exit = slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(220, easing = FastOutLinearInEasing),
            ) + fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Box(
                Modifier.fillMaxHeight().width(252.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
            ) {
                PanelBackdrop(Modifier.matchParentSize())
                Column(
                    Modifier.fillMaxSize()
                        .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
                ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("播放队列", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text("${queue.size}", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("返回键收起", color = Color.White.copy(alpha = 0.36f), fontSize = 9.5.sp)
                }
                Spacer(Modifier.height(6.dp))
                ManualBringIntoView {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = queueListState,
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(queue, key = { index, item -> "queue_${index}_${item.id}" }) { index, item ->
                        val isCurrent = index == currentIndex
                        // 当前播放行：主题色 → 辅助色 50/50 渐变底（带透明度透出面板）
                        val currentBrush = remember {
                            Brush.linearGradient(
                                colorStops = arrayOf(
                                    0f to Accent.copy(alpha = 0.80f),
                                    0.50f to Accent.copy(alpha = 0.80f),
                                    1f to Gold.copy(alpha = 0.80f),
                                )
                            )
                        }
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = true,
                            upBoundary = index == 0, downBoundary = index == queue.lastIndex,
                            canFocusEnabledState = activeState,
                            requester = if (isCurrent) currentSongRequester else null,
                            // 焦点上下居中：与音乐首页同一套跟随器（单按走缓动、连发瞬时对齐）
                            onFocused = { queueFollower.centerList(queueListState, index) },
                            onClick = { onSelectTrack(index) },
                            shape = RoundedCornerShape(8.dp),
                            backgroundColor = Color.Transparent,
                            backgroundBrush = if (isCurrent) currentBrush else null,
                            focusedBackgroundColor = SurfaceLight,
                            focusBorderWidth = 2.dp,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                        ) { active ->
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.width(18.dp), contentAlignment = Alignment.Center) {
                                    if (isCurrent) {
                                        PlayingIndicator(active = isPlaying && !active)
                                    } else {
                                        Text(
                                            "${index + 1}",
                                            color = Color.White.copy(alpha = 0.38f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(4.dp))
                                MusicCover(
                                    url = item.coverUrl,
                                    modifier = Modifier.size(32.dp),
                                    shape = RoundedCornerShape(5.dp),
                                    iconSize = 13.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                                    // 去掉字体默认上下留白（includeFontPadding=false），
                                    // 歌名和歌手间距只由 Spacer 控制，不再被行高拉开
                                    Text(
                                        item.title,
                                        color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.88f),
                                        fontSize = 11.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        style = TextStyle(
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            lineHeightStyle = LineHeightStyle(
                                                LineHeightStyle.Alignment.Center,
                                                LineHeightStyle.Trim.None,
                                            ),
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        item.artist,
                                        // 当前播放行歌手名稍亮一些，其他行保持原来的弱化灰
                                        color = Color.White.copy(alpha = if (isCurrent) 0.80f else 0.46f),
                                        fontSize = 10.sp,
                                        lineHeight = 10.5.sp,
                                        style = TextStyle(
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            lineHeightStyle = LineHeightStyle(
                                                LineHeightStyle.Alignment.Center,
                                                LineHeightStyle.Trim.None,
                                            ),
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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

/**
 * 全屏播放器进度条 + 左右时间：独立小组件，只在这里读取 positionState / durationState；
 * 滑块平滑动画与填充比例都在绘制/布局 lambda 内读取，动画帧不触发重组。
 */
@Composable
private fun PlayerProgressRow(
    manager: PlayerManager,
    positionState: State<Long>,
    durationState: State<Long>,
    activeState: State<Boolean>,
    sliderRequester: FocusRequester,
    upFocus: FocusRequester,
    downFocus: FocusRequester,
    onPlayClick: () -> Unit,
) {
    var sliderFocused by remember { mutableStateOf(false) }
    // 预挂载隐藏时不订阅进度，避免每 350ms 后台重组
    val active = activeState.value
    val positionMs = if (active) positionState.value else 0L
    val durationMs = if (active) durationState.value else 0L
    val ratio = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    // 350ms 轮询的进度用 320ms 线性动画追上，避免进度条一跳一跳
    val smoothRatio = remember { Animatable(ratio) }
    LaunchedEffect(ratio, active) {
        if (!active) return@LaunchedEffect
        runCatching { smoothRatio.animateTo(ratio, tween(320, easing = LinearEasing)) }
    }
    val timeColor by animateColorAsState(
        targetValue = if (sliderFocused) Accent else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(180, easing = TvFocus.FOCUS_EASING),
        label = "sliderTimeColor",
    )
    Row(
        Modifier.fillMaxWidth().height(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            formatTime(positionMs),
            color = timeColor,
            fontSize = 10.5.sp,
            fontWeight = if (sliderFocused) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(36.dp),
        )
        Spacer(Modifier.width(8.dp))
        // 进度条可聚焦：左右键 ±5s；确定键播放/暂停；菜单键 -10s。
        // 聚焦不做整体缩放（长度不变），只放大滑块、加粗轨道，时间数字变主题色
        FocusableItem(
            isFocusTarget = false,
            leftBoundary = false, rightBoundary = false,
            upBoundary = false, downBoundary = false,
            canFocusEnabledState = activeState,
            upFocus = upFocus, downFocus = downFocus,
            onLeftKey = { manager.seekBy(-5_000L) },
            onRightKey = { manager.seekBy(5_000L) },
            onFocused = { sliderFocused = true },
            onLostFocus = { sliderFocused = false },
            onClick = { onPlayClick() },
            onMenuKey = { manager.seekBy(-10_000L) },
            requester = sliderRequester,
            shape = RoundedCornerShape(8.dp),
            backgroundColor = Color.Transparent,
            focusedBackgroundColor = Color.Transparent,
            focusBorderEnabled = false,
            focusScale = 1f,
            modifier = Modifier.weight(1f).height(22.dp),
        ) { active ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val focusSpec = tween<Dp>(180, easing = TvFocus.FOCUS_EASING)
                val thumb by animateDpAsState(
                    targetValue = if (active) 15.dp else 8.dp,
                    animationSpec = focusSpec,
                    label = "sliderThumb",
                )
                val trackHeight by animateDpAsState(
                    targetValue = if (active) 6.dp else 3.dp,
                    animationSpec = focusSpec,
                    label = "sliderTrackHeight",
                )
                val trackColor by animateColorAsState(
                    targetValue = Color.White.copy(alpha = if (active) 0.22f else 0.14f),
                    animationSpec = tween(180, easing = TvFocus.FOCUS_EASING),
                    label = "sliderTrackColor",
                )
                val density = LocalDensity.current
                val thumbPx = with(density) { thumb.toPx() }
                val trackPx = constraints.maxWidth.toFloat()
                Box(
                    Modifier.align(Alignment.Center).fillMaxWidth()
                        .height(trackHeight)
                        .clip(RoundedCornerShape(3.dp))
                        .background(trackColor),
                ) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth()
                            .graphicsLayer {
                                scaleX = smoothRatio.value.coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(Brush.horizontalGradient(listOf(Accent, AccentEnd))),
                    )
                }
                Box(
                    Modifier.align(Alignment.CenterStart)
                        .offset {
                            IntOffset(
                                ((trackPx - thumbPx) * smoothRatio.value.coerceIn(0f, 1f)).roundToInt(),
                                0,
                            )
                        }
                        .size(thumb)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatTime(durationMs),
            color = timeColor,
            fontSize = 10.5.sp,
            fontWeight = if (sliderFocused) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.End,
            modifier = Modifier.width(36.dp),
        )
    }
}

/** 全屏播放器背景：封面小图取样放大成柔和虚化底，再叠暗角与左右压暗保证文字对比度 */
@Composable
private fun PlayerBackdrop(coverUrl: String) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        // 与视频模块一致的纯代码影院氛围底图（不使用图片资源）
        CinemaBackdrop(Modifier.fillMaxSize())
        if (coverUrl.isNotBlank()) {
            // 用 48px 小图拉满全屏：低分辨率放大本身即平滑虚化，避免 TV 上重模糊卡顿
            AsyncImage(
                model = ImageRequest.Builder(context).data(coverUrl).size(48, 48).crossfade(false).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.5f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.74f),
                    0.42f to Color.Black.copy(alpha = 0.50f),
                    1f to Color.Black.copy(alpha = 0.94f),
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.58f),
                    0.52f to Color.Black.copy(alpha = 0.08f),
                    1f to Color.Black.copy(alpha = 0.40f),
                ),
            ),
        )
    }
}

/** 圆形图标按钮：primary 为渐变主按钮并带环境光，其余为半透明玻璃圆钮 */
@Composable
private fun PlayerCircleButton(
    iconRes: Int,
    desc: String,
    size: Dp,
    iconSize: Dp,
    primary: Boolean = false,
    requester: FocusRequester? = null,
    leftBoundary: Boolean = false,
    upFocus: FocusRequester? = null,
    onLeftKey: (() -> Unit)? = null,
    onRightKey: (() -> Unit)? = null,
    canFocusEnabledState: State<Boolean>? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(size).drawBehind {
            if (primary) {
                // 极淡的环境光，只给主按钮一点点浮起感，不要抢过焦点边框
                val r = this.size.minDimension * 0.78f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Accent.copy(alpha = 0.16f), Color.Transparent),
                        center = center,
                        radius = r,
                    ),
                    radius = r,
                )
            }
        },
    ) {
        FocusableItem(
            isFocusTarget = false,
            leftBoundary = leftBoundary, rightBoundary = false,
            upBoundary = false, downBoundary = false,
            canFocusEnabledState = canFocusEnabledState,
            upFocus = upFocus,
            onLeftKey = onLeftKey, onRightKey = onRightKey,
            requester = requester,
            onFocused = {}, onClick = onClick,
            shape = CircleShape,
            backgroundColor = if (primary) Color.Transparent else Color.White.copy(alpha = 0.09f),
            focusedBackgroundColor = if (primary) Color.Transparent else Accent,
            focusBorderWidth = if (primary) 2.5.dp else 2.dp,
            focusScale = TvFocus.SCALE_ICON,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier.fillMaxSize().then(
                    if (primary) Modifier.background(Brush.linearGradient(listOf(Accent, AccentEnd))) else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = desc,
                    tint = Color.White,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

/** 播放中的跳动音柱（用于队列当前曲目指示） */
@Composable
private fun PlayingIndicator(active: Boolean, color: Color = Accent) {
    if (!active) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(color))
        return
    }
    val transition = rememberInfiniteTransition(label = "playing")
    val h1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "bar1",
    )
    val h2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "bar2",
    )
    val h3 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse),
        label = "bar3",
    )
    Row(
        Modifier.height(11.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf(h1, h2, h3).forEach { h ->
            Box(
                Modifier.width(2.5.dp).fillMaxHeight(h).clip(RoundedCornerShape(2.dp)).background(color),
            )
        }
    }
}


private fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}
