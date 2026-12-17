package com.neotv.demo.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * 一套完整的界面配色。四个基准色（主强调 / 副强调 / 底色 / 卡片）来自设计方案，
 * 其余色值按同一套深色影院风格配套派生：顶部渐亮、浮起卡片、正文与次要文字、渐变尾色。
 */
data class ThemePalette(
    val id: String,
    val name: String,
    /** 主强调：选中胶囊 / 主按钮 / 焦点渐变中段 */
    val accent: Color,
    /** 主强调渐变尾色（按钮/进度条） */
    val accentEnd: Color,
    /** 副强调：标签 / 次要点缀 / 评分 */
    val secondary: Color,
    /** 页面底色 */
    val background: Color,
    /** 顶部渐亮色 */
    val backgroundTop: Color,
    /** 卡片底 */
    val surface: Color,
    /** 浮起卡片 / 聚焦背景 */
    val surfaceLight: Color,
    /** 主文字 */
    val onSurface: Color,
    /** 次要文字 */
    val textSecondary: Color,
)

/**
 * 主题注册表：支持 6 套备选配色，设置页可实时切换并持久化。
 * 当前主题用 Compose State 持有，所有颜色通过下面的 getter 读取，
 * 切换后所有读取到颜色的 Composable 会自动重组刷新。
 */
object NovaTheme {
    // 顺序即设置页展示顺序：霓虹玫红(1) → 星云紫(2) → 极光橙(3) → 翡翠绿(4) → 黑金(5) → 深海蓝(6)
    // 第一个为默认主题
    val presets: List<ThemePalette> = listOf(
        ThemePalette(
            id = "neon_rose", name = "霓虹玫红",
            accent = Color(0xFFFF3D7F), accentEnd = Color(0xFFE11D62), secondary = Color(0xFFFFB86B),
            background = Color(0xFF120A12), backgroundTop = Color(0xFF21121F),
            surface = Color(0xFF221520), surfaceLight = Color(0xFF311C2C),
            onSurface = Color(0xFFFAF0F4), textSecondary = Color(0xFFA48B99),
        ),
        ThemePalette(
            id = "nebula_purple", name = "星云紫",
            accent = Color(0xFF8B5CF6), accentEnd = Color(0xFF6D3EE0), secondary = Color(0xFFF6C453),
            background = Color(0xFF0C0A19), backgroundTop = Color(0xFF16112C),
            surface = Color(0xFF191531), surfaceLight = Color(0xFF28214B),
            onSurface = Color(0xFFF1EEFC), textSecondary = Color(0xFF9C94B9),
        ),
        ThemePalette(
            id = "aurora_orange", name = "极光橙",
            accent = Color(0xFFFF6B1A), accentEnd = Color(0xFFE0550D), secondary = Color(0xFFFFC24B),
            background = Color(0xFF0A101E), backgroundTop = Color(0xFF121B30),
            surface = Color(0xFF151F35), surfaceLight = Color(0xFF24324F),
            onSurface = Color(0xFFF7F2EA), textSecondary = Color(0xFF98A4B8),
        ),
        ThemePalette(
            id = "emerald", name = "翡翠绿",
            accent = Color(0xFF12C98E), accentEnd = Color(0xFF0BA475), secondary = Color(0xFFFFC857),
            background = Color(0xFF06110F), backgroundTop = Color(0xFF0B1E1A),
            surface = Color(0xFF0E1E18), surfaceLight = Color(0xFF18342C),
            onSurface = Color(0xFFECF7F2), textSecondary = Color(0xFF89A79B),
        ),
        ThemePalette(
            id = "black_gold", name = "黑金",
            accent = Color(0xFFE8B348), accentEnd = Color(0xFFC7912C), secondary = Color(0xFFFF7A45),
            background = Color(0xFF0D0C0A), backgroundTop = Color(0xFF1A1712),
            surface = Color(0xFF1B1916), surfaceLight = Color(0xFF2C2720),
            onSurface = Color(0xFFFAF4E8), textSecondary = Color(0xFFA69C8A),
        ),
        ThemePalette(
            id = "deep_blue", name = "深海蓝",
            accent = Color(0xFF2F7BFF), accentEnd = Color(0xFF1E5BD6), secondary = Color(0xFF5CE1E6),
            background = Color(0xFF070C16), backgroundTop = Color(0xFF0E182B),
            surface = Color(0xFF111A2B), surfaceLight = Color(0xFF1C2A44),
            onSurface = Color(0xFFEDF3FD), textSecondary = Color(0xFF8D9DB8),
        ),
    )

    private val selectedId = mutableStateOf(presets.first().id)

    /** 当前主题 id（State 读取，设置页据此刷新选中态） */
    val currentId: String
        get() = selectedId.value

    /** 当前主题色板 */
    val palette: ThemePalette
        get() = presets.firstOrNull { it.id == selectedId.value } ?: presets.first()

    /** 切换主题；未知 id（如首次启动的空白值）直接忽略，保持默认 */
    fun select(id: String) {
        if (presets.any { it.id == id }) selectedId.value = id
    }
}

// ---- 全局语义色：都从当前主题读取，切换主题后 Composable 自动重组 ----
val Accent: Color get() = NovaTheme.palette.accent
val AccentEnd: Color get() = NovaTheme.palette.accentEnd
/** 辅助色（副强调）：用于评分 / 收藏 / 小标题色条 / 状态提示等次级点缀 */
val Gold: Color get() = NovaTheme.palette.secondary
val Background: Color get() = NovaTheme.palette.background
val BackgroundTop: Color get() = NovaTheme.palette.backgroundTop
val Surface: Color get() = NovaTheme.palette.surface
val SurfaceLight: Color get() = NovaTheme.palette.surfaceLight
val OnSurface: Color get() = NovaTheme.palette.onSurface
val TextSecondary: Color get() = NovaTheme.palette.textSecondary

@Composable
fun NeoTVTheme(content: @Composable () -> Unit) {
    // TV 恒定深色；M3 色板跟随当前主题
    val palette = NovaTheme.palette
    val darkColors = darkColorScheme(
        primary = palette.accent,
        secondary = palette.secondary,
        background = palette.background,
        surface = palette.surface,
        onPrimary = Color.White,
        onBackground = palette.onSurface,
        onSurface = palette.onSurface,
    )
    MaterialTheme(colorScheme = darkColors, content = content)
}
