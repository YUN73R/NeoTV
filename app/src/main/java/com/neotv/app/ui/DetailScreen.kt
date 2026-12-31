package com.neotv.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.R
import com.neotv.app.model.Episode
import com.neotv.app.model.MediaDetail
import com.neotv.app.model.PlaySource
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.Gold
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary

/**
 * 详情页（极光TV 风格）：
 *  背景：海报高斯模糊 + 渐隐到页面底色
 *  首屏：左海报 + 右信息（标题 / 评分与年份地区类型 / 导演主演 / 简介 / 立即播放 + 收藏）
 *        → 播放源胶囊（渐进式出现）→ 选集胶囊
 *
 * 视觉规范：左右边界统一 NovaDimens.Gutter，海报宽 180dp、高度跟随右侧信息列，
 * 底边与播放/收藏按钮底边对齐（约 2:3）；主/次按钮统一 46dp 高、全圆角；
 * 播放源与选集胶囊统一 40dp 高、全圆角、10dp 间距。
 *
 * 没有屏幕返回按钮：遥控器返回键（BackHandler）就是返回，顶部不再浪费一整行。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    detail: MediaDetail,
    selectedSourceIndex: Int,
    onSourceSelect: (Int) -> Unit,
    onEpisodeClick: (Episode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    /** 点击卡片时同步取出的已显示海报位图；为空时回退常规异步加载 */
    backdrop: Bitmap? = null,
) {
    BackHandler { onBack() }

    val item = detail.item
    val sources = detail.sources
    val activeSource: PlaySource? = sources.getOrNull(selectedSourceIndex)
    val episodes = activeSource?.episodes.orEmpty()
    val canPlay = episodes.isNotEmpty()
    val listState = rememberLazyListState()
    // 顶部焦点区（主信息区的播放/收藏按钮）回到视野或继续按上键时，把海报标题区平滑滚回顶部
    val topScroll = rememberTopScroll(listState)
    // 主信息区各行高度全部固定（片名 38 + 8 + 元信息 28 + 10 + 导演 20 + 6 + 主演 20
    // + 10 + 简介 66 + 16 + 按钮 46 = 268dp），接口返回前后不产生任何高度跳变；
    // 海报固定 180 × 268dp（约 2:3），底边与播放/收藏按钮底边对齐。
    val posterHeight = 268.dp

    Box(modifier = modifier.fillMaxSize().background(Background)) {
        // ---- 背景：海报铺满整页 + 由上至下渐隐 ----
        // 海报比原版略明显一点（0.34 → 0.35），铺满整页；蒙层顶部较轻、越往下越浓，
        // 让图片从上到下逐渐淡出，底部收尾到稍淡的 BackgroundTop 并完全盖住图片。
        // 不用高斯模糊：TV GPU/低端盒子实时模糊开销极高，低透明海报 + 蒙层零模糊成本。
        // 直接复用点击瞬间从 Coil 内存缓存同步取出的位图绘制，首帧即有完整背景，
        // 不再依赖 AsyncImage 异步解码/淡入；缓存未命中时才回退常规加载。
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = 0.35f }
        ) {
            val backdropPainter = remember(backdrop) {
                runCatching { backdrop?.asImageBitmap()?.let(::BitmapPainter) }.getOrNull()
            }
            if (backdropPainter != null) {
                Image(
                    painter = backdropPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Poster(item.posterUrl, ContentScale.Crop)
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Background.copy(alpha = 0.38f),
                        0.45f to Background.copy(alpha = 0.56f),
                        0.82f to BackgroundTop.copy(alpha = 0.82f),
                        1f to BackgroundTop,
                    )
                )
            )
        )

        PaddedVerticalBringIntoView(
            topPadding = NovaDimens.ScrollTopSafe,
            bottomPadding = NovaDimens.ScrollBottomSafe,
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().verticalFocusFallback(listState),
            contentPadding = PaddingValues(
                start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 20.dp, bottom = 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(NovaDimens.SectionGap),
        ) {
            // ---- 主信息区 ----
            item(key = "__hero__") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier.width(180.dp).height(posterHeight)
                            .clip(NovaDimens.ShapePoster).background(Surface),
                    ) {
                        Poster(item.posterUrl, ContentScale.Crop)
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            lineHeight = 34.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.height(38.dp),
                        )
                        Spacer(Modifier.height(8.dp))

                        // 评分 + 年份 + 地区 + 类型：固定单行 28dp，不再用 FlowRow 换行撑高
                        val genreList = item.genres.split("/", " ", "·").map { it.trim() }
                            .filter { it.isNotBlank() }.take(3)
                        Row(
                            modifier = Modifier.fillMaxWidth().height(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (item.hasRating) {
                                Box(
                                    Modifier.clip(NovaDimens.ShapeBadge)
                                        .background(Color.Black.copy(alpha = 0.42f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text("★ ${item.rating}", color = Gold, fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            if (item.year.isNotBlank()) MetaChip(item.year)
                            if (item.region.isNotBlank()) MetaChip(item.region)
                            genreList.forEach { MetaChip(it, tint = Gold) }
                        }
                        Spacer(Modifier.height(10.dp))

                        DetailLine("导演", item.director)
                        Spacer(Modifier.height(6.dp))
                        DetailLine("主演", item.actors)
                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = item.intro.ifBlank { item.subtitle.ifBlank { "豆瓣暂无剧情简介" } },
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.height(66.dp),
                        )
                        Spacer(Modifier.height(16.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 主按钮：默认初始焦点停在这里（高度 46、圆角 12，与全站主按钮一致）
                            FocusableItem(
                                isFocusTarget = true,
                                leftBoundary = false, rightBoundary = false,
                                upBoundary = false, downBoundary = false,
                                onFocused = { topScroll.scrollToTop() },
                                onUpKey = { topScroll.scrollToTop() },
                                onClick = { episodes.firstOrNull()?.let(onEpisodeClick) },
                                shape = NovaDimens.ShapeAction,
                                backgroundColor = if (canPlay) Accent else Accent.copy(alpha = 0.42f),
                                focusedBackgroundColor = if (canPlay) Accent else Accent.copy(alpha = 0.42f),
                                focusColor = Color.White,
                                modifier = Modifier.height(NovaDimens.ActionHeight),
                            ) { active ->
                                Box(
                                    Modifier.fillMaxHeight().padding(horizontal = 24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val playLabel = when {
                                        detail.loadingSources && episodes.isEmpty() -> "正在搜索片源…"
                                        episodes.isEmpty() -> "暂无可播剧集"
                                        else -> null
                                    }
                                    if (playLabel != null) {
                                        Text(
                                            text = playLabel,
                                            color = Color.White.copy(alpha = if (canPlay) 1f else 0.82f),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_play_rounded),
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = if (canPlay) 1f else 0.82f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = "立即播放",
                                                color = Color.White.copy(alpha = if (canPlay) 1f else 0.82f),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }

                            // 次按钮：收藏
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = false, rightBoundary = false,
                                upBoundary = false, downBoundary = false,
                                onFocused = { topScroll.scrollToTop() },
                                onUpKey = { topScroll.scrollToTop() },
                                onClick = onToggleFavorite,
                                shape = NovaDimens.ShapeAction,
                                backgroundColor = if (isFavorite) Accent.copy(alpha = 0.20f) else Surface.copy(alpha = 0.5f),
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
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
                                        text = if (isFavorite) "♥ 已收藏" else "♡ 收藏",
                                        color = when {
                                            active -> Color.White
                                            isFavorite -> Gold
                                            else -> OnSurface.copy(alpha = 0.9f)
                                        },
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ---- 播放源 ----
            item(key = "__sources__") {
                // 不用 animateContentSize：它会把内容裁切到 Column 边界，
                // 靠左的焦点胶囊放大后被切掉左边；这里直接布局，溢出自然画进 Gutter。
                Column {
                    val hint = when {
                        detail.loadingSources ->
                            "正在搜索片源 ${detail.queriedSources}/${detail.totalSources}"
                        !detail.sourcesMatched -> "未匹配到可用片源"
                        else -> "已查询 ${detail.totalSources} 个源 · 命中 ${sources.size} 个"
                    }
                    SectionTitle("播放源", hint,
                        hintColor = if (detail.loadingSources || !detail.sourcesMatched) Gold else TextSecondary)
                    Spacer(Modifier.height(NovaDimens.TitleGap))

                    if (sources.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(NovaDimens.ItemGap),
                            verticalArrangement = Arrangement.spacedBy(NovaDimens.ItemGap),
                        ) {
                            sources.forEachIndexed { index, source ->
                                val selected = index == selectedSourceIndex
                                FocusableItem(
                                    isFocusTarget = false,
                                    leftBoundary = false, rightBoundary = false,
                                    upBoundary = false, downBoundary = false,
                                    onFocused = { onSourceSelect(index) },
                                    onClick = { onSourceSelect(index) },
                                    shape = NovaDimens.ShapeControl,
                                    backgroundColor = if (selected) Accent else Surface.copy(alpha = 0.5f),
                                    focusedBackgroundColor = if (selected) Accent else SurfaceLight.copy(alpha = 0.5f),
                                    focusColor = Color.White,
                                    restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                                    modifier = Modifier.height(NovaDimens.ChipHeight),
                                ) { active ->
                                    Row(
                                        Modifier.fillMaxHeight().padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = source.name,
                                            color = if (active || selected) Color.White else OnSurface.copy(alpha = 0.86f),
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                        if (source.episodes.isNotEmpty()) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "${source.episodes.size}集",
                                                color = if (active || selected) Color.White.copy(alpha = 0.75f)
                                                else TextSecondary,
                                                fontSize = 11.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (detail.loadingSources) {
                        Row(horizontalArrangement = Arrangement.spacedBy(NovaDimens.ItemGap)) {
                            repeat(3) {
                                Box(
                                    Modifier.width(92.dp).height(NovaDimens.ChipHeight)
                                        .clip(NovaDimens.ShapeControl)
                                        .background(Surface.copy(alpha = 0.55f))
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (detail.totalSources > 0)
                                "已查询 ${detail.totalSources} 个源，暂未找到《${item.title}》的可用播放源"
                            else "暂无可用的播放源",
                            color = TextSecondary, fontSize = 13.sp,
                        )
                    }
                }
            }

            // ---- 选集 ----
            item(key = "__episodes__") {
                Column {
                    val episodeHint = when {
                        episodes.isNotEmpty() -> activeSource?.let { "${it.name} · 共 ${episodes.size} 集" }
                        detail.loadingSources -> "片源返回后显示"
                        else -> null
                    }
                    SectionTitle("选集", episodeHint)
                    Spacer(Modifier.height(NovaDimens.TitleGap))

                    if (episodes.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(NovaDimens.ItemGap),
                            verticalArrangement = Arrangement.spacedBy(NovaDimens.ItemGap),
                        ) {
                            episodes.forEach { episode ->
                                FocusableItem(
                                    isFocusTarget = false,
                                    leftBoundary = false, rightBoundary = false,
                                    upBoundary = false, downBoundary = false,
                                    onFocused = {},
                                    onClick = { onEpisodeClick(episode) },
                                    shape = NovaDimens.ShapeControl,
                                    backgroundColor = Surface.copy(alpha = 0.5f),
                                    focusedBackgroundColor = Accent,
                                    focusColor = Color.White,
                                    restingBorder = remember { Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ) },
                                    modifier = Modifier.height(NovaDimens.ChipHeight).widthIn(min = 76.dp),
                                ) { active ->
                                    Box(
                                        Modifier.fillMaxHeight().padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = episode.name,
                                            color = if (active) Color.White else OnSurface.copy(alpha = 0.9f),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (!detail.loadingSources && activeSource?.errorMessage.isNullOrBlank().not()) {
                            Spacer(Modifier.height(8.dp))
                            Text(activeSource?.errorMessage.orEmpty(), color = TextSecondary, fontSize = 12.sp)
                        }
                    } else {
                        Text(
                            text = when {
                                detail.loadingSources -> "接着把剩余片源查完，命中的直播地址会自动出现在这里"
                                sources.isEmpty() -> "暂无可选剧集，未匹配到可用播放源"
                                else -> "当前片源暂无可播剧集，换一个播放源试试"
                            },
                            color = TextSecondary, fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SectionTitle(title: String, hint: String? = null, hintColor: Color = TextSecondary) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 小节标题色条用辅助色，与页面主标题的主色色条区分层级
        Box(Modifier.width(4.dp).height(16.dp).clip(NovaDimens.ShapeBadge).background(Gold))
        Spacer(Modifier.width(8.dp))
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (hint != null) {
            Spacer(Modifier.width(10.dp))
            Text(hint, color = hintColor, fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun MetaChip(text: String, color: Color = Color.White.copy(alpha = 0.88f), tint: Color? = null) {
    Box(
        Modifier.clip(NovaDimens.ShapeBadge)
            .background(if (tint != null) tint.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.085f))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            color = if (tint != null) tint.copy(alpha = 0.92f) else color,
            fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}

/** 固定单行 20dp：接口未返回时保持占位，避免导演/主演行出现后把下方内容挤下去 */
@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().height(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (value.isNotBlank()) {
            Text("$label  ", color = TextSecondary, fontSize = 12.5.sp, maxLines = 1)
            Text(
                value, color = Color.White.copy(alpha = 0.88f), fontSize = 12.5.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
