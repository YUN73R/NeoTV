package com.neotv.demo.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * NeoTV 设计规范（间距 / 尺寸 / 圆角），全站统一引用，避免各页面各写一套。
 *
 * 间距：8pt 网格，页面左右统一 Gutter。
 * 圆角：
 *  - 按钮 / 频道 Tab / 胶囊 / 输入框：50% 全圆角（ShapePill）
 *  - 横向列表行卡片（收藏 / 历史 / 频道列表）：12dp（ShapeCard）
 *  - 海报：12dp（ShapePoster）；面板：16dp（ShapePanel）；徽标：6dp（ShapeBadge）
 * 高度只有四档：顶栏工具 32、频道条 38、胶囊 40、主按钮 46。
 */
object NovaDimens {
    /** 页面左右安全边界：所有页面、所有行、所有标题都从这条线开始 */
    val Gutter = 16.dp

    /** 大块内容之间的垂直间距 */
    val SectionGap = 22.dp

    /** 标题到其内容的间距 */
    val TitleGap = 12.dp

    /** 胶囊 / 小控件之间的间距 */
    val ItemGap = 10.dp

    /** 首页口碑榜 Banner 高度（含下方分页圆点） */
    val BannerHeight = 240.dp

    /** 纵向滚动焦点安全边距：聚焦内容不贴屏幕上下边 */
    val ScrollTopSafe = 12.dp
    val ScrollBottomSafe = 24.dp

    /** 首页纵向安全上边距：给行标题（标题 + 间距 + 卡片上留白）留出空间 */
    val HomeScrollTopSafe = 40.dp

    /** 控件高度档位 */
    val HeaderControlHeight = 32.dp
    val TabHeight = 38.dp
    val ChipHeight = 40.dp
    val ActionHeight = 46.dp

    /** 圆角档位 */
    val ShapeBadge = RoundedCornerShape(6.dp)
    val ShapePill = RoundedCornerShape(percent = 50)
    val ShapeControl = ShapePill
    val ShapeAction = ShapePill
    val ShapeCard = RoundedCornerShape(12.dp)
    val ShapePoster = RoundedCornerShape(12.dp)
    val ShapePanel = RoundedCornerShape(16.dp)
}
