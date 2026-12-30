package com.neotv.app.ui

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neotv.app.focus.FocusBoundaryState
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Gold
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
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

/** 撞边轻抖：半周期时长与段数（最后一段回零归位，总时长约 340ms，不会无限抖） */
private const val SHAKE_HALF_PERIOD_MS = 68
private const val SHAKE_STEPS = 5

/** 单个可聚焦项的交互态（聚焦/悬停/按下）：合并三条采集流，减少每个卡片启动的协程与状态对象 */
private class InteractionFlags {
    var focused by mutableStateOf(false)
    var hovered by mutableStateOf(false)
    var pressed by mutableStateOf(false)
}

@Composable
private fun rememberInteractionFlags(source: MutableInteractionSource): InteractionFlags {
    val flags = remember { InteractionFlags() }
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            when (interaction) {
                is FocusInteraction.Focus -> flags.focused = true
                is FocusInteraction.Unfocus -> flags.focused = false
                is HoverInteraction.Enter -> flags.hovered = true
                is HoverInteraction.Exit -> flags.hovered = false
                is PressInteraction.Press -> flags.pressed = true
                is PressInteraction.Release, is PressInteraction.Cancel -> flags.pressed = false
            }
        }
    }
    return flags
}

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
    /** 非空时，常态背景改用该画刷（如主题色→辅助色渐变） */
    backgroundBrush: Brush? = null,
    focusedBackgroundColor: Color = backgroundColor,
    /** 非空时，获焦背景改用该画刷（如主题色→辅助色渐变），优先于 focusedBackgroundColor */
    focusedBackgroundBrush: Brush? = null,
    /** 聚焦光晕颜色 */
    focusColor: Color = Color.White,
    /** 常驻霓虹边光（Banner 大卡）：>0 时在卡片外沿画柔和外发光 + 一圈渐变亮边，随卡片一起缩放 */
    edgeGlowRadius: Dp = 0.dp,
    /** 边光主色：淡香槟金；刻意不用主题色 */
    edgeGlowColor: Color = Color(0xFFEAD8AE),
    /** 未聚焦时常驻的淡边框（如频道 tab 条），聚焦时仍切到统一的焦点渐变边框 */
    restingBorder: Brush? = null,
    /** 焦点态是否画渐变边框；播放器控制按钮只要背景色，不要边框 */
    focusBorderEnabled: Boolean = true,
    /** 焦点态渐变边框宽度（默认 TvFocus.BORDER_FOCUSED；小控件可传更细的值） */
    focusBorderWidth: Dp = TvFocus.BORDER_FOCUSED,
    /** 非空时，按上键把焦点显式交给该 FocusRequester（用于把顶部导航的分页条指回搜索按钮） */
    upFocus: FocusRequester? = null,
    /** 非空时，按下键把焦点显式交给该 FocusRequester（用于让顶部搜索入口下键直达第一张卡片） */
    downFocus: FocusRequester? = null,
    /** 非空时，左右方向键交给回调处理（用于 Banner 轮播切图），不再参与焦点移动 */
    onLeftKey: (() -> Unit)? = null,
    onRightKey: (() -> Unit)? = null,
    /** 非空时，上方向键交给回调处理（上方已无焦点目标时用来把页面滚回顶部等），不再参与焦点移动 */
    onUpKey: (() -> Unit)? = null,
    /** 非空时，下方向键交给回调处理（例如列表最后一行向下进入底部迷你条），不再参与焦点移动 */
    onDownKey: (() -> Unit)? = null,
    /** 是否参与方向焦点搜索：悬浮/页脚控件可临时关闭，避免抢走列表向下滚动的焦点 */
    canFocusEnabled: Boolean = true,
    /**
     * 以 State 形式提供焦点资格：在 focusProperties lambda 里按需读取（焦点搜索时求值），
     * 状态变化不触发重组。适合整页播放器这类需要频繁整体开关焦点、又不想整树重组的场景。
     * 非空时优先于 canFocusEnabled。
     */
    canFocusEnabledState: State<Boolean>? = null,
    /** 是否响应触摸/鼠标点击：仅作为整体焦点容器、内部已有可点击子项时设为 false，避免父子重复点击 */
    tapEnabled: Boolean = true,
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
    val density = LocalDensity.current
    val longPressHold = remember { LongPressHold() }
    var hadFocus by remember { mutableStateOf(false) }

    // 撞边抖动提示（对齐奇异果 TV）：越界方向键被消费时，沿对应轴做小幅度、高频的有限次轻抖，
    // 抖完自动回零归位；按住连发时每轮结束后可再触发，松手即停。
    // 动画值只在 graphicsLayer lambda 内读取，不触发重组、不改焦点、不影响点击。
    val shakeX = remember { Animatable(0f) }
    val shakeY = remember { Animatable(0f) }
    val shakeToken = remember { Any() }
    val lastShakeAt = remember { longArrayOf(0L) }
    val shakeJob = remember { arrayOfNulls<Job>(1) }
    fun playBoundaryShake(keyCode: Int) {
        // 已在抖动中不重启，避免按住连发时相位反复重置
        if (shakeJob[0]?.isActive == true) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastShakeAt[0] < SHAKE_HALF_PERIOD_MS * SHAKE_STEPS - 40L) return
        lastShakeAt[0] = now
        val horizontal = keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
        // 撞右/下边界先往左/上偏，撞左/上边界先往右/下偏
        val sign = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN -> -1f
            else -> 1f
        }
        val amp = with(density) { 3.dp.toPx() }
        shakeJob[0] = scope.launch {
            val anim = if (horizontal) shakeX else shakeY
            var dir = sign
            for (step in 0 until SHAKE_STEPS) {
                val target = if (step == SHAKE_STEPS - 1) 0f else dir * amp
                anim.animateTo(target, tween(SHAKE_HALF_PERIOD_MS, easing = LinearEasing))
                dir = -dir
            }
        }
    }

    val flags = rememberInteractionFlags(interactionSource)
    val active = flags.focused || flags.hovered || flags.pressed

    LaunchedEffect(isFocusTarget) {
        if (isFocusTarget) {
            // 等首帧布局完成、focusRequester attach 后再请求，否则请求会丢
            delay(120)
            runCatching { focusRequester.requestFocus() }
        }
    }

    // 焦点缩放：获焦用欠阻尼弹簧（略微冲过头再回弹，产生「灵动」的弹性浮起），
    // 失焦用无回弹弹簧干脆收回。只保留放大弹簧，不做按压缩放。
    val scaleState = animateFloatAsState(
        // focusScale <= 1 表示该项不需要放大（例如进度条、通栏迷你条），按传入值尊重；其余仍保证浮起
        targetValue = if (active) focusScale.coerceAtLeast(1f) else TvFocus.SCALE_NORMAL,
        animationSpec = if (active) TvFocus.FOCUS_SPRING else TvFocus.UNFOCUS_SPRING,
        label = "tvScale",
    )
    // 边框不做宽度动画：失焦时立刻移除，避免缩到 0 之前出现一闪而过的 hairline
    // 焦点边框渐变：白高光 → 主强调 → 辅助色副强调 → 白高光，让每套主题的辅助色在焦点态里形成过渡
    // 按主题色缓存，避免每次卡片重组都重新分配画刷
    val focusBorderBrush = remember(Accent, Gold) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.95f),
                Accent.copy(alpha = 0.88f),
                Gold.copy(alpha = 0.78f),
                Color.White.copy(alpha = 0.95f),
            )
        )
    }
    Box(
        modifier = modifier
            // scale 只在 graphicsLayer 的绘制阶段读取：动画每帧只重绘，不触发重组，
            // 也不会带着卡片里的文字/图片一起重组（原来 3 个 animate 状态每帧整项重组）。
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
                translationX = shakeX.value
                translationY = shakeY.value
            }
            // 去掉 shadow() 光晕：RenderNode 阴影模糊是 TV 上焦点切换卡顿的最大来源。
            // 自定义边光用 drawBehind 多层路径叠出来，不走模糊阴影。
            .then(
                if (edgeGlowRadius > 0.dp) {
                    val glowColor = if (edgeGlowColor == Color.Unspecified) Color(0xFFEAD8AE) else edgeGlowColor
                    Modifier.drawBehind {
                        drawEdgeGlow(shape, glowColor, edgeGlowRadius.toPx())
                    }
                } else Modifier
            )
            .clip(shape)
            .then(
                run {
                    val brush = if (active) focusedBackgroundBrush else backgroundBrush
                    if (brush != null) Modifier.background(brush)
                    else Modifier.background(if (active) focusedBackgroundColor else backgroundColor)
                }
            )
            .then(
                when {
                    active && focusBorderEnabled -> Modifier.border(focusBorderWidth, focusBorderBrush, shape)
                    restingBorder != null -> Modifier.border(TvFocus.BORDER_IDLE, restingBorder, shape)
                    else -> Modifier
                }
            )
            .then(
                if (tapEnabled) {
                    Modifier.pointerInput(onLongClick) {
                        val longClick = onLongClick
                        detectTapGestures(
                            onTap = { onClick() },
                            onLongPress = if (longClick != null) {
                                { _ -> longClick() }
                            } else null,
                        )
                    }
                } else Modifier,
            )
            .hoverable(interactionSource)
            .focusRequester(focusRequester)
            .focusProperties {
                canFocus = canFocusEnabledState?.value ?: canFocusEnabled
                if (onLeftKey != null || leftBoundary) left = FocusRequester.Cancel
                if (onRightKey != null || rightBoundary) right = FocusRequester.Cancel
                // upFocus / downFocus 改由 onKeyEvent 安全调用：
                // 直接写进 focusProperties 时，目标尚未挂载会触发 Compose focusSearch
                // 的 "FocusRequester is not initialized" 崩溃（详情页条件渲染时常见）
                if (onUpKey != null || upFocus != null || upBoundary) up = FocusRequester.Cancel
                if (onDownKey != null || downFocus != null || downBoundary) down = FocusRequester.Cancel
            }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hadFocus = true
                    FocusBoundaryState.update(
                        // 有显式方向键回调时，键要交给 onKeyEvent 处理，不能被全局边界拦截吞掉
                        left = onLeftKey != null || !leftBoundary,
                        right = onRightKey != null || !rightBoundary,
                        up = onUpKey != null || upFocus != null || !upBoundary,
                        down = onDownKey != null || downFocus != null || !downBoundary,
                    )
                    FocusBoundaryState.registerShake(shakeToken) { keyCode -> playBoundaryShake(keyCode) }
                    onFocused()
                } else {
                    // 失焦只取消计时；fired 要留到这次按键抬起，否则长按弹按钮后焦点转移，
                    // 同一次按键的 UP 会因 fired 被清掉而被当成短按，误进详情页
                    longPressHold.job?.cancel()
                    longPressHold.job = null
                    FocusBoundaryState.unregisterShake(shakeToken)
                    shakeJob[0]?.cancel()
                    shakeJob[0] = null
                    scope.launch {
                        shakeX.stop()
                        shakeY.stop()
                        shakeX.snapTo(0f)
                        shakeY.snapTo(0f)
                    }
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
                        if (onUpKey != null) { onUpKey(); true }
                        else if (upFocus != null) { runCatching { upFocus.requestFocus() }; true }
                        else upBoundary
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onKeyEvent true
                        if (onDownKey != null) { onDownKey(); true }
                        else if (downFocus != null) { runCatching { downFocus.requestFocus() }; true }
                        else downBoundary
                    }
                    else -> false
                }
            }
            .focusable(interactionSource = interactionSource),
    ) { content(active) }
}

/**
 * 卡片外沿常驻的霓虹边光：多层外扩的圆角矩形叠成柔和外发光，再描一圈渐变亮边。
 * 在 clip(shape) 之前 drawBehind 绘制，光晕不被卡片裁掉；跟着 graphicsLayer 缩放走。
 * 纯路径填充，不用 RenderEffect / 阴影模糊，TV 上焦点动画不掉帧。
 */
private fun DrawScope.drawEdgeGlow(shape: Shape, color: Color, radiusPx: Float) {
    val outline = shape.createOutline(size, layoutDirection, this)
    val rr = (outline as? Outline.Rounded)?.roundRect ?: return
    val corner = maxOf(
        rr.topLeftCornerRadius.x, rr.topRightCornerRadius.x,
        rr.bottomRightCornerRadius.x, rr.bottomLeftCornerRadius.x,
    )
    // 淡香槟金：主体用金，只在中段混一点白提亮，避免整圈发白发死
    val gold = color
    val warm = lerp(Color.White, gold, 0.80f)

    // 外发光：从最外层到最内层依次填充半透明圆角矩形叠出柔和光晕。
    // 光感来源：像光从卡片背后往左下角打——整圈光晕整体向左下偏移，
    // 左侧/下侧外扩多、右侧/上侧几乎不外扩，越靠近卡片左下边缘越亮。
    val steps = 8
    for (i in steps downTo 1) {
        val t = i / steps.toFloat()
        val spread = radiusPx * t
        val layerAlpha = 0.011f * (1.15f - 0.55f * t)
        // 偏左下：-22% 左移、+22% 下移；左下外扩 1.25 倍，右上只外扩 0.2 倍
        val offX = -spread * 0.34f
        val offY = spread * 0.34f
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    left = offX - spread * 1.25f,
                    top = offY - spread * 0.20f,
                    right = size.width + offX + spread * 0.20f,
                    bottom = size.height + offY + spread * 1.25f,
                    cornerRadius = CornerRadius(corner + spread),
                )
            )
        }
        drawPath(path, warm.copy(alpha = layerAlpha))
    }
    // 左下角背后透出来的一小团淡金光：贴着卡片左下角向外散开，强化「光从背后往左下打」
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                gold.copy(alpha = 0.10f),
                gold.copy(alpha = 0.045f),
                Color.Transparent,
            ),
            center = Offset(size.width * 0.14f, size.height * 0.94f),
            radius = radiusPx * 3.0f,
        ),
        radius = radiusPx * 3.0f,
        center = Offset(size.width * 0.14f, size.height * 0.94f),
    )

    // 沿边一圈极细的淡金亮边：多段低透明度过渡，避免生硬的一条白线；
    // 左上略亮、右下略收，跟随左下打光的方向。
    val rimPath = Path().apply { addRoundRect(rr) }
    val rimBrush = Brush.linearGradient(
        0f to gold.copy(alpha = 0.30f),
        0.28f to Color.White.copy(alpha = 0.16f),
        0.55f to gold.copy(alpha = 0.34f),
        0.80f to warm.copy(alpha = 0.20f),
        1f to gold.copy(alpha = 0.38f),
        start = Offset(size.width * 0.20f, 0f),
        end = Offset(size.width * 0.55f, size.height),
    )
    drawPath(rimPath, rimBrush, style = Stroke(width = 1.0.dp.toPx()))
}
