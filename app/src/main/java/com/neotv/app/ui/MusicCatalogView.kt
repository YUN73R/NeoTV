package com.neotv.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.R
import com.neotv.app.model.MusicCatalogPage
import com.neotv.app.model.MusicTrack
import com.neotv.app.theme.Accent
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.Gold
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import com.neotv.app.theme.TvFocus

/**
 * 专辑 / 歌手详情页：参考极简TV Album.tsx / Singer.tsx 的主要布局，
 * 焦点、渐变按钮、曲目行、返回逻辑全部沿用本项目组件。
 */
@Composable
internal fun MusicCatalogView(
    page: MusicCatalogPage?,
    loading: Boolean,
    error: String?,
    listState: LazyListState,
    actionRequester: androidx.compose.ui.focus.FocusRequester,
    rowRequester: (Int) -> androidx.compose.ui.focus.FocusRequester,
    backToHeaderTick: Int,
    onBackToHeader: () -> Unit,
    onRowFocused: () -> Unit,
    onPlayAll: () -> Unit,
    onPlay: (List<MusicTrack>, Int) -> Unit,
    onOpenSinger: () -> Unit,
    playingId: String?,
) {
    val follower = rememberFocusCentering()
    val topScroll = rememberTopScroll(listState)
    DisposableEffect(Unit) { onDispose { follower.cancel() } }

    val idleBorder = remember {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.20f),
                Accent.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        )
    }
    val activeGradient = remember {
        Brush.linearGradient(colorStops = arrayOf(0f to Accent, 0.50f to Accent, 1f to Gold))
    }
    val activeGradientFocused = remember {
        Brush.linearGradient(
            colorStops = arrayOf(
                0f to androidx.compose.ui.graphics.lerp(Accent, Color.White, 0.14f),
                0.50f to androidx.compose.ui.graphics.lerp(Accent, Color.White, 0.14f),
                1f to androidx.compose.ui.graphics.lerp(Gold, Color.White, 0.14f),
            )
        )
    }
    var descExpanded by remember(page?.mid) { mutableStateOf(false) }

    // 列表上按返回：先滚回顶部并聚焦「播放全部 / 播放热门」，再按一次才退回播放器
    androidx.compose.runtime.LaunchedEffect(backToHeaderTick) {
        if (backToHeaderTick <= 0) return@LaunchedEffect
        runCatching { listState.scrollToItem(0) }
        requestFocusWithRetry(actionRequester, attempts = 14, intervalMs = 40)
    }
    androidx.compose.runtime.LaunchedEffect(page?.mid, loading) { follower.cancel() }

    Box(
        Modifier.fillMaxSize()
            // 详情页吃掉非按钮区域点击，避免鼠标/触屏穿透到下层全屏播放器或列表
            .pointerInput(Unit) { detectTapGestures(onTap = {}) },
    ) {
        CinemaBackdrop(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
        Column(Modifier.fillMaxSize()) {
            // 返回交给遥控器返回键，不放界面返回按钮
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MusicLoading()
                }
                error != null || page == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error ?: "加载失败", color = Color(0xFFFF8080), fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("按返回键回到播放器", color = TextSecondary, fontSize = 12.sp)
                    }
                }
                else -> {
                    ManualBringIntoView {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().verticalFocusFallback(listState),
                            // 横向 20dp 与排行榜详情页一致；顶部留 14dp 避免标题贴边，
                            // 底部留白仍用尾部占位项，避免 contentPadding.bottom 把居中视口算偏
                            contentPadding = PaddingValues(start = 20.dp, top = 14.dp, end = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            item(key = "catalog_header") {
                                Column {
                                    // 信息头部：封面 120dp；右侧文字行高压紧，使「文字 + 按钮」自然高度
                                    // 不超过封面高度，SpaceBetween 才能保证顶端标题、底端按钮与封面严格齐平
                                    Row(
                                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        val coverShape = if (page.isSinger) CircleShape else RoundedCornerShape(12.dp)
                                        MusicCover(
                                            url = page.coverUrl,
                                            modifier = Modifier.size(120.dp),
                                            shape = coverShape,
                                            iconSize = 34.dp,
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Column(
                                            Modifier.weight(1f).defaultMinSize(minHeight = 120.dp),
                                            verticalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column {
                                                Text(
                                                    page.title,
                                                    color = Color.White,
                                                    fontSize = 20.sp,
                                                    lineHeight = 24.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (page.subtitle.isNotBlank()) {
                                                    Spacer(Modifier.height(3.dp))
                                                    if (!page.isSinger && page.singerMid.isNotBlank()) {
                                                        FocusableItem(
                                                            isFocusTarget = false,
                                                            leftBoundary = false, rightBoundary = false,
                                                            upBoundary = true, downBoundary = false,
                                                            onFocused = { topScroll.scrollToTop() },
                                                            onUpKey = { topScroll.scrollToTop() },
                                                            onClick = onOpenSinger,
                                                            shape = RoundedCornerShape(6.dp),
                                                            backgroundColor = Color.Transparent,
                                                            focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
                                                            focusScale = 1.02f,
                                                        ) {
                                                            Text(
                                                                page.subtitle,
                                                                color = TextSecondary,
                                                                fontSize = 13.sp,
                                                                lineHeight = 16.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    } else {
                                                        Text(
                                                            page.subtitle,
                                                            color = TextSecondary,
                                                            fontSize = 13.sp,
                                                            lineHeight = 16.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                page.meta.forEach { line ->
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        line, color = TextSecondary,
                                                        fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1,
                                                    )
                                                }
                                                Spacer(Modifier.height(4.dp))
                                            }
                                            if (page.songs.isNotEmpty()) {
                                                FocusableItem(
                                                    isFocusTarget = false,
                                                    leftBoundary = false, rightBoundary = false,
                                                    upBoundary = true, downBoundary = false,
                                                    // 有专辑介绍时让下键自然落到简介，而不是直接跳到第一首歌
                                                    downFocus = if (page.desc.isNotBlank()) null else rowRequester(0),
                                                    requester = actionRequester,
                                                    onFocused = {
                                                        onBackToHeader()
                                                        // 焦点回到顶部焦点区时，若列表未到顶则平滑回顶
                                                        topScroll.scrollToTop()
                                                    },
                                                    onUpKey = { topScroll.scrollToTop() },
                                                    onClick = onPlayAll,
                                                    shape = RoundedCornerShape(18.dp),
                                                    backgroundColor = Color.Transparent,
                                                    backgroundBrush = activeGradient,
                                                    focusedBackgroundBrush = activeGradientFocused,
                                                    focusScale = 1.02f,
                                                    modifier = Modifier.width(126.dp).height(36.dp),
                                                ) {
                                                    Row(
                                                        Modifier.fillMaxSize(),
                                                        horizontalArrangement = Arrangement.Center,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.ic_play_rounded),
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            page.actionText,
                                                            color = Color.White,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    // 简介：点击展开/收起
                                    if (page.desc.isNotBlank()) {
                                        FocusableItem(
                                            isFocusTarget = false,
                                            leftBoundary = true, rightBoundary = true,
                                            upBoundary = false, downBoundary = false,
                                            onFocused = { topScroll.scrollToTop() },
                                            // 展开只向下生长：取消可能在进行中的居中动画，并把列表锁回顶部，
                                            // 这样不管简介多长，上方封面/标题/播放按钮都不会被推着往上滚走
                                            onClick = {
                                                follower.cancel()
                                                descExpanded = !descExpanded
                                                topScroll.scrollToTop()
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            backgroundColor = Surface.copy(alpha = 0.5f),
                                            focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
                                            restingBorder = idleBorder,
                                            focusScale = 1.01f,
                                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                                        ) {
                                            Text(
                                                page.desc,
                                                color = TextSecondary,
                                                fontSize = 12.sp,
                                                lineHeight = 18.sp,
                                                maxLines = if (descExpanded) Int.MAX_VALUE else 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxSize().padding(10.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "${page.sectionTitle}（${page.songs.size}）",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }
                            itemsIndexed(
                                page.songs,
                                key = { index, item -> "catalog_${index}_${item.id}" },
                            ) { index, item ->
                                MusicSongRow(
                                    song = item, index = index,
                                    requester = rowRequester(index),
                                    upBoundary = false,
                                    playing = playingId == item.id,
                                    // 专辑页与歌手页统一用封面左下角数字角标，不显示左侧序号
                                    detailRow = true,
                                    showRankBadge = true,
                                    showOrderNumber = false,
                                    onFocused = {
                                        onRowFocused()
                                        follower.centerList(listState, index + 1)
                                    },
                                    // 详情页叠在全屏播放器之上、底部 mini 条不可见：最后一行吃掉下键防穿透
                                    onDownKey = if (index == page.songs.lastIndex) ({}) else null,
                                    onPlay = { onPlay(page.songs, index) },
                                )
                            }
                            // 与排行榜详情页一致：尾部 14dp 占位代替纵向底 padding，保证居中视口不偏
                            item(key = "catalog_bottom_space") {
                                Spacer(Modifier.height(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
