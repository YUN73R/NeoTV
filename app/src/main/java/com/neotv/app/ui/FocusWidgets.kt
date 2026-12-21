package com.neotv.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neotv.app.focus.FocusBoundaryState
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Gold
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 单个可聚焦项的长按计时状态（不触发重组） */
private class LongPressHold {
    var job: Job? = null
    var fired: Boolean = false
    /** 上一次确认键按下的时刻：部分遥控器/模拟器长按发出的重复 DOWN 的 repeatCount 始终是 0 */
    var lastDownAt: Long = 0L
}

private const val LONG_PRESS_MS = 480L
/** 这段间隔内的再次按下视为长按产生的重复事件，不当成新的一次点击 */
private const val REPEAT_DOWN_GUARD_MS = 300L

/**
 * TV 可聚焦项的统一外壳：把焦点视觉、边界拦截、确认键、焦点上报收敛到一处。
 *
 * 关键约定（踩过坑，别改顺序）：
 * - 单一焦点节点：不用 clickable，点击走 pointerInput + onKeyEvent
 * - focusProperties / onFocusChanged / onKeyEvent 必须在 focusable() 之前（外层）
 * - 越界方向双保险：focusProperties 指向 Cancel + Activity.dispatchKeyEvent 拦截
 *
 * @param isFocusTarget 是否需要作为初始/恢复焦点目标
 * @param bounds 四个方向是否到达边界（true = 越界要拦住）
 * @param onFocused 本项获得焦点时上报，父级据此做焦点记忆
 */
@Composable
fun FocusableItem(
    isFocusTarget: Boolean,
    leftBoundary: Boolean,
    rightBoundary: Boolean,
    upBoundary: Boolean,
    downBoundary: Boolean,
    onFocused: () -> Unit,
    /** 焦点从本项移走时回调（用于一次性提示在失去焦点后立即销毁） */
    onLostFocus: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape,
    backgroundColor: Color,
    focusedBackgroundColor: Color = backgroundColor,
    /** 聚焦光晕颜色 */
    focusColor: Color = Color.White,
    /** 未聚焦时常驻的淡边框（如频道 tab 条），聚焦时仍切到统一的焦点渐变边框 */
    restingBorder: Brush? = null,
    /** 焦点态是否画渐变边框；播放器控制按钮只要背景色，不要边框 */
    focusBorderEnabled: Boolean = true,
    /** 焦点态渐变边框宽度（默认 TvFocus.BORDER_FOCUSED；小控件可传更细的值） */
    focusBorderWidth: Dp = TvFocus.BORDER_FOCUSED,
    /** 非空时，按上键把焦点显式交给该 FocusRequester（用于把顶部导航的分页条指回搜索按钮） */
    upFocus: FocusRequester? = null,
    /** 非空时，左右方向键交给回调处理（用于 Banner 轮播切图），不再参与焦点移动 */
    onLeftKey: (() -> Unit)? = null,
    onRightKey: (() -> Unit)? = null,
    /** 非空时，上方向键交给回调处理（上方已无焦点目标时用来把页面滚回顶部等），不再参与焦点移动 */
    onUpKey: (() -> Unit)? = null,
    /** 长按确定键（约 480ms）；设置后单击改为抬起时触发，避免长按误触单击 */
    onLongClick: (() -> Unit)? = null,
    /** 遥控器长按确认键专用回调；页面可在这里屏蔽按键仍未松开期间的重复事件（鼠标长按仍走 onLongClick） */
    onLongKey: (() -> Unit)? = null,
    /** 遥控器菜单键 */
    onMenuKey: (() -> Unit)? = null,
    /** 外部可持有的 FocusRequester（例如从频道条按上键时把焦点交回搜索胶囊） */
    requester: FocusRequester? = null,
    /** 聚焦缩放倍率；最低会被钳制到 TvFocus.SCALE_FOCUSED_MIN，保证总有放大反馈 */
    focusScale: Float = TvFocus.SCALE_FOCUSED,
    content: @Composable (active: Boolean) -> Unit,
) {
    val internalRequester = remember { FocusRequester() }
    val focusRequester = requester ?: internalRequester
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val longPressHold = remember { LongPressHold() }
    var hadFocus by remember { mutableStateOf(false) }

    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = isFocused || isHovered || isPressed

    LaunchedEffect(isFocusTarget) {
        if (isFocusTarget) {
            // 等首帧布局完成、focusRequester attach 后再请求，否则请求会丢
            delay(120)
            runCatching { focusRequester.requestFocus() }
        }
    }

    // 焦点缩放：获焦用欠阻尼弹簧（略微冲过头再回弹，产生「灵动」的弹性浮起），
    // 按下再微微内收、松手弹回；失焦用无回弹弹簧干脆收回。
    val targetScale = when {
        isPressed -> focusScale.coerceAtLeast(TvFocus.SCALE_FOCUSED_MIN) * TvFocus.PRESS_SCALE_FACTOR
        active -> focusScale.coerceAtLeast(TvFocus.SCALE_FOCUSED_MIN)
        else -> TvFocus.SCALE_NORMAL
    }
    val scaleSpec = when {
        isPressed -> TvFocus.PRESS_SPRING
        active -> TvFocus.FOCUS_SPRING
        else -> TvFocus.UNFOCUS_SPRING
    }
    val scaleState = animateFloatAsState(
        targetValue = targetScale,
        animationSpec = scaleSpec,
        label = "tvScale",
    )
    // 边框不做宽度动画：失焦时立刻移除，避免缩到 0 之前出现一闪而过的 hairline
    // 焦点边框渐变：白高光 → 主强调 → 辅助色副强调 → 白高光，让每套主题的辅助色在焦点态里形成过渡
    val focusBorderBrush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.95f),
            Accent.copy(alpha = 0.88f),
            Gold.copy(alpha = 0.78f),
            Color.White.copy(alpha = 0.95f),
        )
    )
    Box(
        modifier = modifier
            // scale 只在 graphicsLayer 的绘制阶段读取：动画每帧只重绘，不触发重组，
            // 也不会带着卡片里的文字/图片一起重组（原来 3 个 animate 状态每帧整项重组）。
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            // 去掉 shadow() 光晕：RenderNode 阴影模糊是 TV 上焦点切换卡顿的最大来源，
            // 改用描边外圈一层主题色半透明「实色光晕」，零模糊成本。
            .clip(shape)
            .background(if (active) focusedBackgroundColor else backgroundColor)
            .then(
                when {
                    active && focusBorderEnabled -> Modifier
                        .border(focusBorderWidth * 1.8f, focusColor.copy(alpha = 0.16f), shape)
                        .border(focusBorderWidth, focusBorderBrush, shape)
                    active && focusColor != Color.Transparent ->
                        Modifier.border(focusBorderWidth, focusColor.copy(alpha = 0.2f), shape)
                    restingBorder != null -> Modifier.border(TvFocus.BORDER_IDLE, restingBorder, shape)
                    else -> Modifier
                }
            )
            .pointerInput(onLongClick) {
                val longClick = onLongClick
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = if (longClick != null) {
                        { _ -> longClick() }
                    } else null,
                )
            }
            .hoverable(interactionSource)
            .focusRequester(focusRequester)
            .focusProperties {
                if (leftBoundary) left = FocusRequester.Cancel
                if (rightBoundary) right = FocusRequester.Cancel
                if (onUpKey != null) up = FocusRequester.Cancel
                else if (upFocus != null) up = upFocus else if (upBoundary) up = FocusRequester.Cancel
                if (downBoundary) down = FocusRequester.Cancel
            }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                    FocusBoundaryState.update(
                        left = !leftBoundary,
                        right = !rightBoundary,
                        up = onUpKey != null || !upBoundary,
                        down = !downBoundary,
                    )
                    onFocused()
                } else {
                    // 失焦只取消计时；fired 要留到这次按键抬起，否则长按弹按钮后焦点转移，
                    // 同一次按键的 UP 会因 fired 被清掉而被当成短按，误进详情页
                    longPressHold.job?.cancel()
                    longPressHold.job = null
                    if (hadFocus) {
                        hadFocus = false
                        onLostFocus?.invoke()
                    }
                }
            }
            .onKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != android.view.KeyEvent.ACTION_DOWN &&
                    native.action != android.view.KeyEvent.ACTION_UP
                ) return@onKeyEvent false
                when (native.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                    -> {
                        if (native.action == android.view.KeyEvent.ACTION_DOWN) {
                            val now = SystemClock.uptimeMillis()
                            // 部分遥控器/模拟器的长按重复 DOWN 的 repeatCount 始终为 0，
                            // 用按下间隔兜底识别：短间隔内的再次按下不当成新的一次点击
                            val isRepeat = native.repeatCount > 0 ||
                                (longPressHold.lastDownAt > 0 &&
                                    now - longPressHold.lastDownAt < REPEAT_DOWN_GUARD_MS)
                            longPressHold.lastDownAt = now
                            val hasLong = onLongClick != null || onLongKey != null
                            if (!hasLong) {
                                // 长按产生的重复 DOWN 不再触发点击
                                if (!isRepeat) onClick()
                                true
                            } else if (isRepeat) {
                                // 遥控器长按重复事件：首次重复即触发长按，太晚释放也能识别
                                if (!longPressHold.fired) {
                                    longPressHold.job?.cancel()
                                    longPressHold.job = null
                                    longPressHold.fired = true
                                    if (onLongKey != null) onLongKey() else onLongClick?.invoke()
                                }
                                true
                            } else {
                                longPressHold.job?.cancel()
                                longPressHold.fired = false
                                longPressHold.job = scope.launch {
                                    delay(LONG_PRESS_MS)
                                    if (!longPressHold.fired) {
                                        longPressHold.fired = true
                                        if (onLongKey != null) onLongKey() else onLongClick?.invoke()
                                    }
                                }
                                true
                            }
                        } else { // ACTION_UP
                            longPressHold.lastDownAt = 0L
                            if (onLongClick == null && onLongKey == null) {
                                true
                            } else {
                                longPressHold.job?.cancel()
                                longPressHold.job = null
                                val fired = longPressHold.fired
                                longPressHold.fired = false
                                if (!fired) onClick()
                                true
                            }
                        }
                    }
                    android.view.KeyEvent.KEYCODE_MENU -> {
                        if (onMenuKey != null) {
                            if (native.action == android.view.KeyEvent.ACTION_DOWN && native.repeatCount == 0) {
                                onMenuKey()
                            }
                            true
                        } else false
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent true
                        if (onLeftKey != null) { onLeftKey(); true } else leftBoundary
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent true
                        if (onRightKey != null) { onRightKey(); true } else rightBoundary
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                        if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent true
                        if (onUpKey != null) { onUpKey(); true } else upBoundary
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent true
                        downBoundary
                    }
                    else -> false
                }
            }
            .focusable(interactionSource = interactionSource),
    ) { content(active) }
}
