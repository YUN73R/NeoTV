package com.neotv.app.ui

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import com.neotv.app.theme.TvFocus
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neotv.app.theme.NovaDimens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 带安全边距的焦点滚动规格（横向 / 纵向共用同一套计算）。
 *
 * 背景：LazyRow / LazyColumn 的 contentPadding 只影响首尾布局，不影响 Compose 默认的
 * 焦点 bringIntoView —— 默认策略只把聚焦项滚到「容器边缘」就算可见，于是：
 *  - 横向：翻动后卡片贴屏边，压掉 Gutter；最右侧也没有留白；
 *  - 纵向：聚焦行贴屏幕底边，没有下间距；向上翻时卡片贴住顶栏，行标题被顶掉。
 *
 * 做法：把聚焦项的「安全可视区」收缩为 [startPad, containerSize - endPad]，
 * 越界时按最近一侧对齐；已在安全区内则不动。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaddedAxisBringIntoView(
    startPadding: Dp,
    endPadding: Dp,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val startPx = with(density) { startPadding.toPx() }
    val endPx = with(density) { endPadding.toPx() }
    val spec = remember(startPx, endPx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float {
                val safeStart = startPx
                val safeEnd = containerSize - endPx
                if (safeEnd <= safeStart) return 0f
                val leading = offset
                val trailing = offset + size
                return when {
                    // 完整落在安全区内：不需要滚动
                    leading >= safeStart && trailing <= safeEnd -> 0f
                    // 项比安全区还大：无法完整容纳，保持不动
                    leading < safeStart && trailing > safeEnd -> 0f
                    // 前侧越界：前边对齐到安全线
                    leading < safeStart -> leading - safeStart
                    // 后侧越界：后边对齐到安全线
                    else -> trailing - safeEnd
                }
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/**
 * 关闭系统默认的「聚焦即滚动」自动 bringIntoView：
 * 默认行为是瞬时的像素跳变（没有过渡动画），且每次焦点变化（包括同一行左右
 * 切换卡片）都会触发滚动计算，导致画面频繁跳动。
 *
 * 首页内容区改用这里返回 0，滚多少、什么时候滚由业务代码基于焦点位置自行
 * 用 animateScrollBy 平滑驱动（见 animateCenterItem）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ManualBringIntoView(content: @Composable () -> Unit) {
    val spec = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float = 0f
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/** 聚焦项居中：animated=true 走 300ms 缓动；false 瞬时对齐（连发按键时用，紧跟焦点） */
suspend fun LazyListState.moveItemToCenter(
    index: Int,
    animated: Boolean,
    durationMs: Int = 300,
    topInsetPx: Float = 0f,
    bottomInsetPx: Float = 0f,
) {
    var info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: run {
        // 目标项还没组合（跨屏）：先把它滚进视口，等布局完成再居中
        scrollToItem(index)
        withFrameNanos { }
        info = layoutInfo
        info.visibleItemsInfo.firstOrNull { it.index == index }
    } ?: return
    val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f +
        topInsetPx / 2f - bottomInsetPx / 2f
    val delta = item.offset + item.size / 2f - viewportCenter
    if (abs(delta) <= 1f) return
    if (delta > 0f && !canScrollForward) return
    if (delta < 0f && !canScrollBackward) return
    if (animated) {
        animateScrollBy(
            value = delta,
            animationSpec = tween(durationMs, easing = TvFocus.SCROLL_EASING),
        )
    } else {
        // scroll {} 会顶掉正在跑的旧动画，再直接应用偏移（无缓动、不重启）
        scroll { scrollBy(delta) }
    }
}

/** 普通滚动容器（ScrollState）居中：target 为滚动内容里的绝对像素位置，animated=false 瞬时对齐 */
suspend fun ScrollState.scrollToCenter(
    target: Float,
    animated: Boolean,
    durationMs: Int = 300,
) {
    val max = maxValue.toFloat()
    if (max <= 0f) return
    val delta = target.coerceIn(0f, max) - value
    if (abs(delta) <= 1f) return
    if (delta > 0f && !canScrollForward) return
    if (delta < 0f && !canScrollBackward) return
    if (animated) {
        animateScrollBy(
            value = delta,
            animationSpec = tween(durationMs, easing = TvFocus.SCROLL_EASING),
        )
    } else {
        scroll { scrollBy(delta) }
    }
}

/** 网格纵向居中：animated=false 时瞬时对齐，连发按键时紧跟焦点不滞后 */
suspend fun LazyGridState.moveItemToCenter(
    index: Int,
    key: Any,
    animated: Boolean,
    durationMs: Int = 300,
) {
    var info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.key == key } ?: run {
        scrollToItem(index)
        withFrameNanos { }
        info = layoutInfo
        info.visibleItemsInfo.firstOrNull { it.key == key }
    } ?: return
    val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val delta = item.offset.y + item.size.height / 2f - viewportCenter
    if (abs(delta) <= 1f) return
    if (delta > 0f && !canScrollForward) return
    if (delta < 0f && !canScrollBackward) return
    if (animated) {
        animateScrollBy(
            value = delta,
            animationSpec = tween(durationMs, easing = TvFocus.SCROLL_EASING),
        )
    } else {
        scroll { scrollBy(delta) }
    }
}

/**
 * 聚焦居中跟随器：专职处理「按住方向键不松」时的滚动。
 *
 * 连发时焦点每隔几十毫秒就换一项，如果每次换项都启动 300ms 缓动动画：
 *  1. 上一段动画还没走完就被下一段取消，缓动反复从零速度重启 → 画面一顿一顿；
 *  2. 滚动速度远跟不上焦点移动 → 聚焦项被甩出可视区。
 *
 * 做法：与上一次焦点变化间隔 < RAPID_MS 视为连发，直接瞬时对齐居中位置紧跟焦点；
 * 间隔够久（单独按一下）才用缓动动画平滑居中。新请求总会覆盖上一次滚动。
 */
class FocusCentering(private val scope: CoroutineScope) {
    private var job: Job? = null
    private var lastChangeAt = 0L

    fun centerList(
        state: LazyListState,
        index: Int,
        durationMs: Int = 300,
        topInsetPx: Float = 0f,
        bottomInsetPx: Float = 0f,
    ) {
        val now = SystemClock.uptimeMillis()
        val rapid = now - lastChangeAt < RAPID_MS
        lastChangeAt = now
        job?.cancel()
        job = scope.launch {
            if (rapid) {
                state.moveItemToCenter(index, animated = false, topInsetPx = topInsetPx, bottomInsetPx = bottomInsetPx)
            } else {
                // 等一帧，确保新聚焦项已完成布局，visibleItemsInfo 里能取到准确偏移
                withFrameNanos { }
                state.moveItemToCenter(
                    index, animated = true, durationMs = durationMs,
                    topInsetPx = topInsetPx, bottomInsetPx = bottomInsetPx,
                )
            }
        }
    }

    /**
     * 普通纵向滚动容器（ScrollState）的居中跟随：语义与 [centerList] 一致——
     * 单独按动走 300ms 缓动，按住连发瞬时对齐；目标为滚动内容的绝对像素偏移。
     */
    fun centerScroll(
        state: ScrollState,
        target: Float,
        durationMs: Int = 300,
    ) {
        val now = SystemClock.uptimeMillis()
        val rapid = now - lastChangeAt < RAPID_MS
        lastChangeAt = now
        job?.cancel()
        job = scope.launch {
            state.scrollToCenter(target, animated = !rapid, durationMs = durationMs)
        }
    }

    fun centerGrid(
        state: LazyGridState,
        index: Int,
        key: Any,
        durationMs: Int = 300,
    ) {
        val now = SystemClock.uptimeMillis()
        val rapid = now - lastChangeAt < RAPID_MS
        lastChangeAt = now
        job?.cancel()
        job = scope.launch {
            if (rapid) {
                state.moveItemToCenter(index, key, animated = false)
            } else {
                withFrameNanos { }
                state.moveItemToCenter(index, key, animated = true, durationMs = durationMs)
            }
        }
    }

    /** 焦点离开列表 / 列表重建时取消跟随，避免旧动画继续拖滚动 */
    fun cancel() {
        job?.cancel()
        job = null
        lastChangeAt = 0L
    }

    private companion object {
        const val RAPID_MS = 240L
    }
}

@Composable
fun rememberFocusCentering(): FocusCentering {
    val scope = rememberCoroutineScope()
    return remember(scope) { FocusCentering(scope) }
}

/**
 * 把指定 index 的条目平滑滚到视口正中（横向 LazyRow / 纵向 LazyColumn 通用）。
 * 配合 ManualBringIntoView 使用：系统不自动滚，由这里统一做带缓动的过渡。
 * 条目不可见（未组合）时退化为 animateScrollToItem，先把它滚进视口。
 * 已基本居中，或已经到首/尾无法再滚时直接跳过，避免重复动画。
 *
 * @param topInsetPx 容器顶部被浮层（固定顶栏）盖住的高度（px）。居中目标会相应
 *   向下偏移一半，让焦点落在「顶栏以下实际可见区域」的中间。
 */
suspend fun LazyListState.animateCenterItem(
    index: Int,
    durationMs: Int = 300,
    topInsetPx: Float = 0f,
) {
    moveItemToCenter(index, animated = true, durationMs = durationMs, topInsetPx = topInsetPx)
}

/**
 * 网格（LazyVerticalGrid）版的纵向居中：按 key 找到当前聚焦卡片，
 * 把所在行平滑滚到视口正中（配合 ManualBringIntoView 使用）。
 * 已基本居中，或已到首/尾无法再滚时直接跳过，避免重复动画。
 */
suspend fun LazyGridState.animateCenterItem(
    key: Any,
    durationMs: Int = 300,
) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return
    val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val itemCenter = item.offset.y + item.size.height / 2f
    val delta = itemCenter - viewportCenter
    if (abs(delta) <= 2f) return
    if (delta > 0f && !canScrollForward) return
    if (delta < 0f && !canScrollBackward) return
    animateScrollBy(
        value = delta,
        animationSpec = tween(durationMs, easing = TvFocus.SCROLL_EASING),
    )
}

/** 横向安全区：左右各留 Gutter（LazyRow 用） */
@Composable
fun PaddedBringIntoView(
    horizontalPadding: Dp = NovaDimens.Gutter,
    content: @Composable () -> Unit,
) {
    PaddedAxisBringIntoView(
        startPadding = horizontalPadding,
        endPadding = horizontalPadding,
        content = content,
    )
}

/**
 * 纵向列表的「顶部回滚」控制器。
 *
 * 通用焦点约定（每个滚动页面都要有，按各自布局决定触发点，不是一律相同）：
 * 列表往下滚后，最上面的焦点项通常仍能获焦，但它上方的非焦点内容（页头标题 /
 * 说明 / 海报信息等）已被滚出屏幕。此时：
 *  - 焦点回到该页最上面的焦点区时，如果列表没有精确停在顶部，就把列表平滑滚回顶部；
 *  - 焦点停在最上面的焦点项上再按上键时，也滚回顶部，而不是停在半截、只剩空白。
 * 具体哪些算「顶部焦点区」由页面按自己的布局指定（如主题卡第一行 / 第一张卡片 / 主按钮行）。
 */
class TopScrollController(
    private val state: LazyListState,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    /** 列表是否已精确停在顶部（首项完整可见） */
    val isAtTop: Boolean
        get() = state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0

    /** 平滑滚回顶部；已在顶部时什么也不做；连续触发会取消上一次动画，避免叠加 */
    fun scrollToTop() {
        if (isAtTop) return
        job?.cancel()
        job = scope.launch {
            // 等系统本帧的聚焦 bringIntoView 先完成，否则会反过来取消这里刚启动的回顶动画
            withFrameNanos { }
            if (state.firstVisibleItemIndex != 0 || state.firstVisibleItemScrollOffset != 0) {
                state.animateScrollToItem(0)
            }
        }
    }
}

@Composable
fun rememberTopScroll(state: LazyListState): TopScrollController {
    val scope = rememberCoroutineScope()
    return remember(state, scope) { TopScrollController(state, scope) }
}

/** 纵向安全区：上下留白，聚焦项不再贴住屏幕顶/底边（LazyColumn / LazyVerticalGrid 用） */
@Composable
fun PaddedVerticalBringIntoView(
    topPadding: Dp = NovaDimens.ScrollTopSafe,
    bottomPadding: Dp = NovaDimens.ScrollBottomSafe,
    content: @Composable () -> Unit,
) {
    PaddedAxisBringIntoView(
        startPadding = topPadding,
        endPadding = bottomPadding,
        content = content,
    )
}

/**
 * 纵向列表跨屏焦点兜底。
 *
 * Compose 的 LazyColumn 只组合「可见项 + 下方相邻项」，屏幕上方已滚出的条目会被销毁；
 * 一旦焦点落在首行、上一屏又已经没有组合出来的可聚焦节点，按上键时焦点搜索找不到目标，
 * 列表也就不会滚动（卡住）。
 *
 * 这里挂在纵向滚动容器上（只接收容器内部的按键冒泡）：
 *  1. 先用 FocusManager.moveFocus 正常移动；
 *  2. 移不动且列表仍可滚动时，向目标方向平滑滚动一小段，让相邻条目进入组合，再重试移动焦点。
 * 每次最多滚动 3 段，期间锁住重复按键避免滚动叠加。
 */
@Composable
fun Modifier.verticalFocusFallback(
    state: ScrollableState,
    step: Dp = 64.dp,
): Modifier {
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { step.toPx() }
    var working by remember { mutableStateOf(false) }

    return this.onKeyEvent { event ->
        val native = event.nativeKeyEvent
        if (native.action != KeyEvent.ACTION_DOWN) return@onKeyEvent false
        val direction = when (native.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> FocusDirection.Up
            KeyEvent.KEYCODE_DPAD_DOWN -> FocusDirection.Down
            else -> return@onKeyEvent false
        }
        if (working) return@onKeyEvent true
        if (runCatching { focusManager.moveFocus(direction) }.getOrDefault(false)) return@onKeyEvent true

        val canScroll = if (direction == FocusDirection.Up) {
            state.canScrollBackward
        } else {
            state.canScrollForward
        }
        if (!canScroll) return@onKeyEvent false

        working = true
        scope.launch {
            try {
                repeat(3) {
                    val delta = if (direction == FocusDirection.Up) -stepPx else stepPx
                    val consumed = state.animateScrollBy(
                        value = delta,
                        animationSpec = tween(140, easing = FastOutSlowInEasing),
                    )
                    if (abs(consumed) < 1f) return@launch
                    withFrameNanos { }
                    if (runCatching { focusManager.moveFocus(direction) }.getOrDefault(false)) return@launch
                }
            } finally {
                working = false
            }
        }
        true
    }
}
