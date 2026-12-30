package com.neotv.app.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * NeoTV 焦点视觉规范。
 *
 * TV 交互的核心是「焦点即光标」——用户靠焦点位置判断当前操作对象。
 * 因此聚焦态必须在多个维度同时给出强反馈，任何单一维度（如只加边框）
 * 在 10 米外的电视屏幕上都不够明显。
 *
 * 所有可聚焦组件统一引用这里的常量，保证全局焦点语言一致。
 */
object TvFocus {
    /**
     * 聚焦放大：默认 1.04；调用方可以覆盖，但不低于 1.02，保证任何 hover/focus 都有浮起感。
     * 1.02 时通栏行（约 928dp 宽）左右各多 9dp，仍在 16dp Gutter 内，不会被裁切。
     */
    const val SCALE_FOCUSED = 1.04f
    const val SCALE_FOCUSED_MIN = 1.02f
    const val SCALE_NORMAL = 1.0f

    /**
     * 焦点缩放档位（按控件体量分级，替换各页面散落的魔法数；数值与各页面原值一致，不改视觉）：
     * 主档：超宽通栏 1.01 / 常规按钮与列表行 1.02 / 大卡片 1.06。
     */
    const val SCALE_WIDE = 1.01f
    const val SCALE_CONTROL = 1.02f
    const val SCALE_CARD = 1.06f
    /** 低频具名档：迷你播放器条 / 小按钮 / 标签 / 播放器控制 / 首页 Banner / 音乐主按钮 */
    const val SCALE_MINI_PLAYER = 1.012f
    const val SCALE_BUTTON = 1.03f
    const val SCALE_TAB = 1.04f
    const val SCALE_PLAYER_CONTROL = 1.05f
    const val SCALE_BANNER = 1.07f
    const val SCALE_ICON = 1.10f

    /**
     * 聚焦光晕：只保留主题色环境光（四边均匀），去掉黑色投影避免发暗。
     * ambientColor 做均匀发光，spotColor 透明以免出现方向性明暗。
     */
    val GLOW_ELEVATION_FOCUSED = 14.dp
    const val GLOW_ALPHA_FOCUSED = 0.8f

    /** 统一渐变焦点边框：白 → 主题色 → 白 */
    val BORDER_FOCUSED = 2.5.dp
    /** 未聚焦时的常驻淡边框（频道 tab 条） */
    val BORDER_IDLE = 1.dp
    val BORDER_NORMAL = 0.dp

    /** 聚焦时主色叠加透明度 */
    const val OVERLAY_ALPHA_FOCUSED = 0.12f

    /** 动画时长（毫秒）：比原来略长，配合贝塞尔曲线更顺滑 */
    const val ANIM_DURATION_MS = 220
    /** 焦点缩放/边框动画：Material 强调减速曲线，起手快、收尾稳 */
    val FOCUS_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** 列表/页面滚动动画曲线 */
    val SCROLL_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /**
     * 「灵动感」焦点弹簧：获焦时欠阻尼（dampingRatio < 1）→ 放大先略微冲过头再回弹落定，
     * 像奇异果 TV 那种有弹性的浮起；失焦用接近临界阻尼，快速收回不抖。
     */
    val FOCUS_SPRING: SpringSpec<Float> = spring(
        dampingRatio = 0.50f,
        stiffness = 320f,
    )
    /** 失焦收回：干净利落，不拖泥带水也不回弹 */
    val UNFOCUS_SPRING: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 400f,
    )
}
