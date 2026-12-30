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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.R
import com.neotv.app.model.MusicCatalogPage
import com.neotv.app.model.MusicTrack
import com.neotv.app.theme.Accent
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.Gold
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
    /** 底部为迷你播放器预留的高度（歌单详情全屏显示迷你条时传入） */
    bottomInset: Dp = 0.dp,
    /** 列表尾部留白：内容延伸到迷你条下方时，保证末行仍能滚到迷你条上方 */
    bottomSpacer: Dp = 14.dp,
    /** 最后一行再按下时进入迷你条；无迷你条时留空吃掉下键防止穿透到下层 */
    onBottomReached: (() -> Unit)? = null,
    /** 全屏播放器 / 抽屉覆盖时关闭详情页焦点资格，避免与上层争抢方向焦点 */
    focusEnabled: Boolean = true,
    /** 抽屉形态：用与播放队列一致的纯色背景，不再铺 CinemaBackdrop 图片 */
    solidBackground: Boolean = false,
    /** 抽屉形态：所有可聚焦项锁死左右方向，与播放队列一样只能上下移动焦点 */
    horizontalLocked: Boolean = false,
) {
    val compact = solidBackground
    val follower = rememberFocusCentering()
    val topScroll = rememberTopScroll(listState)
    DisposableEffect(Unit) { onDispose { follower.cancel() } }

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
        if (solidBackground) {
            // 抽屉：与播放队列同一套淡淡底图 + 深色底
            PanelBackdrop(Modifier.fillMaxSize())
        } else {
            CinemaBackdrop(Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
        }
        Column(Modifier.fillMaxSize().padding(bottom = bottomInset)) {
            // 返回交给遥控器返回键，不放界面返回按钮
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MusicLoading()
                }
                error != null || page == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error ?: "加载失败", color = Color(0xFFFF8080), fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("按返回键返回", color = TextSecondary, fontSize = 12.sp)
                    }
                }
                else -> {
                    ManualBringIntoView {
                        // 滚动容器上下各内缩 14dp：任意滚动态内容都不会贴到屏幕上下边被裁；
                        // 首尾项再各留 12/14dp，聚焦放大+光晕也有余量
                        Box(Modifier.fillMaxSize().padding(vertical = 14.dp)) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().verticalFocusFallback(listState),
                                contentPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                            item(key = "catalog_header") {
                                Column {
                                    // 信息头部：抽屉形态用更紧凑的尺寸，右侧 Column 与封面同高 + SpaceBetween，
                                    // 使顶端标题、底端「播放全部 / 播放热门」按钮与封面上下齐平
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .height(if (compact) 112.dp else 154.dp)
                                            .padding(bottom = 10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        val coverShape = if (page.isSinger) CircleShape else RoundedCornerShape(10.dp)
                                        MusicCover(
                                            url = page.coverUrl,
                                            modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                                            shape = coverShape,
                                            iconSize = if (compact) 30.dp else 40.dp,
                                        )
                                        Spacer(Modifier.width(if (compact) 14.dp else 16.dp))
                                        Column(
                                            Modifier.weight(1f).fillMaxHeight(),
                                            verticalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column {
                                                val singerLine = page.subtitle
                                                val inlineSinger = !page.isSinger &&
                                                    singerLine.isNotBlank() && page.singerMid.isNotBlank()
                                                if (inlineSinger) {
                                                    // 专辑页：歌手名紧跟在专辑名后面，字体样式不变、仍可点进歌手页
                                                    Row(
                                                        Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.Bottom,
                                                    ) {
                                                        Text(
                                                            page.title,
                                                            color = Color.White,
                                                            fontSize = if (compact) 18.sp else 20.sp,
                                                            lineHeight = if (compact) 22.sp else 24.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        FocusableItem(
                                                            isFocusTarget = false,
                                                            leftBoundary = horizontalLocked, rightBoundary = horizontalLocked,
                                                            upBoundary = true, downBoundary = false,
                                                            canFocusEnabled = focusEnabled,
                                                            onFocused = { topScroll.scrollToTop() },
                                                            onUpKey = { topScroll.scrollToTop() },
                                                            onClick = onOpenSinger,
                                                            shape = RoundedCornerShape(6.dp),
                                                            backgroundColor = Color.Transparent,
                                                            focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
                                                            focusScale = TvFocus.SCALE_CONTROL,
                                                        ) {
                                                            Text(
                                                                singerLine,
                                                                color = TextSecondary,
                                                                fontSize = 13.sp,
                                                                lineHeight = 16.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Text(
                                                        page.title,
                                                        color = Color.White,
                                                        fontSize = if (compact) 18.sp else 20.sp,
                                                        lineHeight = if (compact) 22.sp else 24.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    if (singerLine.isNotBlank()) {
                                                        Spacer(Modifier.height(3.dp))
                                                        Text(
                                                            singerLine,
                                                            color = TextSecondary,
                                                            fontSize = 13.sp,
                                                            lineHeight = 16.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                // 发行等元信息：去掉字体默认上下留白、行高居中，上下间距对称
                                                page.meta.forEach { line ->
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        line,
                                                        color = TextSecondary,
                                                        fontSize = 12.sp,
                                                        lineHeight = 16.sp,
                                                        maxLines = 1,
                                                        style = TextStyle(
                                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                                            lineHeightStyle = LineHeightStyle(
                                                                LineHeightStyle.Alignment.Center,
                                                                LineHeightStyle.Trim.None,
                                                            ),
                                                        ),
                                                    )
                                                }
                                                Spacer(Modifier.height(4.dp))
                                            }
                                            if (page.songs.isNotEmpty()) {
                                                FocusableItem(
                                                    isFocusTarget = false,
                                                    leftBoundary = horizontalLocked, rightBoundary = horizontalLocked,
                                                    upBoundary = true, downBoundary = false,
                                                    // 简介已不参与焦点，下键直接落到第一首歌
                                                    downFocus = rowRequester(0),
                                                    requester = actionRequester,
                                                    canFocusEnabled = focusEnabled,
                                                    onFocused = {
                                                        onBackToHeader()
                                                        // 焦点回到顶部焦点区时，若列表未到顶则平滑回顶
                                                        topScroll.scrollToTop()
                                                    },
                                                    onUpKey = { topScroll.scrollToTop() },
                                                    onClick = onPlayAll,
                                                    shape = RoundedCornerShape(22.dp),
                                                    backgroundColor = Color.Transparent,
                                                    backgroundBrush = activeGradient,
                                                    focusedBackgroundBrush = activeGradientFocused,
                                                    focusScale = TvFocus.SCALE_CONTROL,
                                                    modifier = Modifier
                                                        .width(if (compact) 152.dp else 126.dp)
                                                        .height(if (compact) 44.dp else 36.dp),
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
                                                            modifier = Modifier.size(if (compact) 19.dp else 16.dp),
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            page.actionText,
                                                            color = Color.White,
                                                            fontSize = if (compact) 15.sp else 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    // 简介：默认只留两行、不参与遥控器焦点；保留点击展开/收起，无背景无边框
                                    if (page.desc.isNotBlank()) {
                                        Box(
                                            Modifier.fillMaxWidth()
                                                .padding(top = 6.dp, bottom = 2.dp)
                                                // 用 pointerInput 而非 clickable，避免被系统纳入焦点链
                                                .pointerInput(Unit) {
                                                    detectTapGestures(onTap = {
                                                        // 展开只向下生长：取消居中动画并锁回顶部，
                                                        // 这样不管简介多长，上方封面/标题/播放按钮都不会被推走
                                                        follower.cancel()
                                                        descExpanded = !descExpanded
                                                        topScroll.scrollToTop()
                                                    })
                                                },
                                        ) {
                                            Text(
                                                page.desc,
                                                color = TextSecondary,
                                                fontSize = 12.sp,
                                                lineHeight = 18.sp,
                                                maxLines = if (descExpanded) Int.MAX_VALUE else 2,
                                                overflow = TextOverflow.Ellipsis,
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
                                    canFocusEnabled = focusEnabled,
                                    // 专辑页与歌手页统一用封面左下角数字角标，不显示左侧序号
                                    detailRow = true,
                                    showRankBadge = true,
                                    showOrderNumber = false,
                                    onFocused = {
                                        onRowFocused()
                                        follower.centerList(listState, index + 1)
                                    },
                                    // 有迷你条时最后一行下键进入迷你条；否则吃掉下键防穿透到下层
                                    onDownKey = if (index == page.songs.lastIndex) (onBottomReached ?: {}) else null,
                                    onPlay = { onPlay(page.songs, index) },
                                )
                            }
                            // 尾部留白作为普通项：内容延伸到迷你条下方，但末行仍可滚到迷你条上方
                            item(key = "catalog_bottom_space") {
                                Spacer(Modifier.height(bottomSpacer))
                            }
                            }
                        }
                    }
                }
            }
        }
    }
}
