package com.neotv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.neotv.app.R
import com.neotv.app.config.AppConfig
import com.neotv.app.model.MediaItem
import com.neotv.app.model.MediaRow
import com.neotv.app.theme.Accent
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.Gold
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.launch

/**
 * 首页（对照极光TV 实机界面重做）：
 *
 * 结构：
 *  - 顶栏第一行：NeoTV 品牌 + 右侧工具按钮（搜索 / 直播 / 收藏 / 历史 / 设置）
 *  - 顶栏第二行：频道胶囊条（精选 + 豆瓣各分类），选中=主色胶囊，点击平滑滚到对应分类
 *  - 内容区：沉浸式口碑榜 Banner → 多个横向内容行（132dp 宽 2:3 海报）
 *
 * 设计规范：所有元素左右边界统一 NovaDimens.Gutter（16dp），
 * 控件高度/圆角统一从 NovaDimens 取值，间距走 8pt 网格。
 *
 * 焦点：
 *  - focusTargetId 无 key 快照一次，切断「回写→滚动→跳变」闭环
 *  - 每个分类是一个横向 LazyRow（TV 标准：左右换片、上下换行），原生平滑滚动
 */
@Composable
fun HomeScreen(
    banner: List<MediaItem>,
    rows: List<MediaRow>,
    loading: Boolean,
    onItemClick: (MediaItem) -> Unit,
    onSearchClick: () -> Unit,
    onRecommendClick: () -> Unit = {},
    onLiveClick: () -> Unit,
    onMusicClick: () -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    activeTab: String = "精选",
    onActiveTabChange: (String) -> Unit = {},
    focusTargetId: String? = null,
    onFocusChanged: (String) -> Unit = {},
) {
    val initialTarget = remember { focusTargetId }
    val scope = rememberCoroutineScope()
    // 纵向跟随居中：单独按动带缓动，按住连发瞬时紧跟焦点
    val verticalFollower = rememberFocusCentering()

    // 焦点是否在下方内容列表（Banner / 海报卡）：只在这个布尔切换时触发重组
    var focusInList by remember { mutableStateOf(false) }
    var tabFocusTick by remember { mutableIntStateOf(0) }

    val rowColumnIndex = remember(rows, banner.isNotEmpty(), loading) {
        val base = (if (banner.isNotEmpty()) 1 else 0) + (if (loading) 1 else 0)
        rows.mapIndexed { index, row -> row.title to base + index }.toMap()
    }

    // 已经完成纵向居中的行：同一行内左右切换焦点时不再动纵向列表，只有换行才平滑居中
    var anchoredRow by remember { mutableStateOf<String?>(null) }

    val reportFocus: (String) -> Unit = { id ->
        val inList = id.startsWith("card_") || id.startsWith("banner_")
        if (focusInList != inList) focusInList = inList
        if (!inList) {
            // 焦点离开内容区（顶栏 / 频道条）后，下次回到列表重新对齐当前焦点行
            anchoredRow = null
            verticalFollower.cancel()
        } else {
            val rowTitle = if (id.startsWith("banner_")) {
                null
            } else {
                rows.firstOrNull { id.startsWith("card_${it.title}_") }?.title
            }
            val rowKey = if (id.startsWith("banner_")) "__hero__" else rowTitle?.let { "row_$it" }
            if (rowKey != null && rowKey != anchoredRow) {
                anchoredRow = rowKey
                val column = if (rowKey == "__hero__") 0 else rowColumnIndex[rowTitle]
                if (column != null) {
                    // 整行滚到可见区域正中：单次按动带缓动；按住连发时瞬时紧跟焦点，不卡顿不掉出视口
                    verticalFollower.centerList(listState, column)
                }
            }
        }
        onFocusChanged(id)
    }

    // 数据 / 加载态变化后列表结构变了，之前记录的行锚点失效
    LaunchedEffect(rows, banner, loading) { anchoredRow = null }
    // 行首/行尾左右循环时，等待目标卡片自己请求焦点
    var pendingFocusKey by remember { mutableStateOf<String?>(null) }

    fun scrollToTab(title: String) {
        val target = if (title == "精选") 0 else rowColumnIndex[title]
        if (target != null) scope.launch { listState.animateScrollToItem(target) }
        anchoredRow = null
    }

    // 跨行循环：必要时先纵向滚到目标行，再让该行首/尾卡片接管焦点
    fun requestCardFocus(rowTitle: String, key: String) {
        val column = rowColumnIndex[rowTitle] ?: return
        scope.launch {
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == column }
            if (!visible) listState.animateScrollToItem(column)
            pendingFocusKey = key
        }
    }

    // 返回键：焦点在内容列表上时回到当前选中的 Tab，并把列表滚回该分类顶部；
    // 焦点已在顶栏/Tab 时交给系统
    BackHandler(enabled = focusInList) {
        tabFocusTick++
        scrollToTab(activeTab)
    }

    // 顶栏 + 列表上下排布：列表的焦点分组必须从顶栏下方开始，否则二维焦点搜索从频道条
    // 按下键时，整屏 LazyColumn 的分组矩形与频道条重叠，会被判定为「不在下方」而移不出去。
    Column(
        modifier = modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(BackgroundTop, Background, Background))
        ),
    ) {
        HomeHeader(
            activeTab = activeTab,
            tabFocusTick = tabFocusTick,
            initialTarget = initialTarget,
            onSearch = onSearchClick,
            onRecommend = onRecommendClick,
            onContentTabClick = { title ->
                onActiveTabChange(title)
                scrollToTab(title)
            },
            onLive = onLiveClick,
            onMusic = onMusicClick,
            onFavorites = onFavoritesClick,
            onHistory = onHistoryClick,
            onSettings = onSettingsClick,
            onFocusChanged = reportFocus,
        )

        Box(Modifier.fillMaxWidth().weight(1f)) {
            // 禁用系统瞬时 bringIntoView，纵向居中由 reportFocus 里 animateCenterItem 平滑驱动
            ManualBringIntoView {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().verticalFocusFallback(listState),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(NovaDimens.SectionGap),
                ) {
                    if (banner.isNotEmpty()) {
                        item(key = "__hero__") {
                            HeroBanner(
                                items = banner,
                                focusTargetId = initialTarget,
                                onFocused = { reportFocus(it) },
                                onClick = { onItemClick(it) },
                            )
                        }
                    }

                    if (loading) {
                        item(key = "__loading__") {
                            HomeSkeleton()
                        }
                    } else if (rows.isEmpty()) {
                        item(key = "__empty__") {
                            Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("豆瓣暂时没有返回内容", color = OnSurface, fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium)
                                    Spacer(Modifier.height(6.dp))
                                    Text("检查网络后重新打开应用", color = TextSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                    } else {
                        rows.forEachIndexed { rowIndex, row ->
                            val prevRow = rows.getOrNull(rowIndex - 1)
                            val nextRow = rows.getOrNull(rowIndex + 1)
                            item(key = "row_${row.title}") {
                                ContentRow(
                                    title = row.title,
                                    count = row.items.size,
                                    items = row.items,
                                    initialTarget = initialTarget,
                                    pendingFocusKey = pendingFocusKey,
                                    onClearPendingFocus = { pendingFocusKey = null },
                                    onRequestFocus = { targetTitle, key -> requestCardFocus(targetTitle, key) },
                                    prevRowTitle = prevRow?.title,
                                    prevRowLastKey = prevRow?.let { pr ->
                                        pr.items.lastOrNull()?.let { "card_${pr.title}_${it.id}" }
                                    },
                                    nextRowTitle = nextRow?.title,
                                    nextRowFirstKey = nextRow?.let { nr ->
                                        nr.items.firstOrNull()?.let { "card_${nr.title}_${it.id}" }
                                    },
                                    onFocusChanged = reportFocus,
                                    onItemClick = onItemClick,
                                )
                            }
                        }
                    }
                }
            }

            // 顶栏下沿的细渐变分隔线（与 tab 边框同色系）：比阴影更干净，
            // 只轻轻勾出顶栏与滚动内容的边界
            Box(
                Modifier.fillMaxWidth()
                    .height(0.75.dp)
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0f to Color.White.copy(alpha = 0.03f),
                                0.22f to Accent.copy(alpha = 0.21f),
                                0.5f to Color.White.copy(alpha = 0.18f),
                                0.78f to Accent.copy(alpha = 0.21f),
                                1f to Color.White.copy(alpha = 0.03f),
                            )
                        )
                    )
            )
        }
    }
}

private data class HeaderAction(
    val title: String,
    val key: String,
    val iconRes: Int,
    val action: () -> Unit,
    val iconOnly: Boolean = false,
)

/** 顶部固定头部：第一行品牌 + 工具按钮，第二行极光TV 式频道胶囊条 */
@Composable
private fun HomeHeader(
    activeTab: String,
    tabFocusTick: Int,
    initialTarget: String?,
    onSearch: () -> Unit,
    onRecommend: () -> Unit,
    onContentTabClick: (String) -> Unit,
    onLive: () -> Unit,
    onMusic: () -> Unit,
    onFavorites: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onFocusChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().background(
            Brush.verticalGradient(listOf(BackgroundTop, Background))
        )
    ) {
        // 第一行：品牌 + 右侧工具按钮（图标 + 文字，紧凑胶囊）
        Row(
            Modifier.fillMaxWidth().padding(start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 品牌图标：仿 App 图标质感——主题色斜向渐变底（左上提亮、右下压深）+ 立体高光描边，内嵌白色 TV 标
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                lerp(Accent, Color.White, 0.24f),
                                Accent,
                                lerp(AccentEnd, Color.Black, 0.12f),
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.55f),
                                Color.White.copy(alpha = 0.14f),
                                Color.Black.copy(alpha = 0.20f),
                            )
                        ),
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.player_brand),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("Neo", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp)
            Text("TV", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.width(1.dp).height(12.dp).background(Color.White.copy(alpha = 0.16f)))
            Spacer(Modifier.width(12.dp))
            Text("豆瓣片库 · 全网片源", color = TextSecondary, fontSize = 11.5.sp)
            Spacer(Modifier.weight(1f))

            val utilities = listOf(
                HeaderAction("搜索", "__search__", R.drawable.ic_search, onSearch),
                HeaderAction("推荐", "__recommend__", R.drawable.ic_recommend, onRecommend),
                HeaderAction("直播", "__live__", R.drawable.ic_live, onLive),
                HeaderAction("音乐", "__music__", R.drawable.ic_music, onMusic),
                HeaderAction("收藏", "__favorites__", R.drawable.ic_favorite, onFavorites, iconOnly = true),
                HeaderAction("历史", "__history__", R.drawable.ic_history, onHistory, iconOnly = true),
                HeaderAction("设置", "__settings__", R.drawable.ic_settings, onSettings, iconOnly = true),
            )
            utilities.forEachIndexed { index, item ->
                if (index > 0) Spacer(Modifier.width(7.dp))
                val tint = OnSurface.copy(alpha = 0.86f)
                FocusableItem(
                    isFocusTarget = initialTarget == item.key,
                    leftBoundary = false,
                    rightBoundary = index == utilities.lastIndex,
                    upBoundary = true,
                    downBoundary = false,
                    onFocused = { onFocusChanged(item.key) },
                    onClick = item.action,
                    shape = NovaDimens.ShapeControl,
                    backgroundColor = SurfaceLight.copy(alpha = 0.95f),
                    focusedBackgroundColor = Accent,
                    modifier = Modifier.height(NovaDimens.HeaderControlHeight),
                ) { active ->
                    Row(
                        Modifier.fillMaxHeight().padding(horizontal = if (item.iconOnly) 11.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(item.iconRes),
                            contentDescription = item.title,
                            tint = if (active) Color.White else tint,
                            modifier = Modifier.size(if (item.iconOnly) 17.dp else 14.dp),
                        )
                        if (!item.iconOnly) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = item.title,
                                color = if (active) Color.White else tint,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // 第二行：频道条（左右边界与 Gutter 对齐，最后一项不会被屏幕边缘切掉）
        val contentTabs = listOf("精选") + AppConfig.DOUBAN_TABS.map { it.title }
        val tabRequesters = remember { mutableMapOf<String, FocusRequester>() }
        val tabListState = rememberLazyListState()
        // 未选中且未获焦 tab 的常驻淡渐变描边
        val tabIdleBorder = remember {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.20f),
                    Accent.copy(alpha = 0.20f),
                    Color.White.copy(alpha = 0.08f),
                )
            )
        }
        LaunchedEffect(tabFocusTick) {
            if (tabFocusTick > 0) {
                val target = contentTabs.indexOf(activeTab)
                if (target >= 0) {
                    val visible = tabListState.layoutInfo.visibleItemsInfo.any { it.index == target }
                    if (!visible) {
                        tabListState.animateScrollToItem(target)
                        delay(60)
                    }
                }
                runCatching { tabRequesters[activeTab]?.requestFocus() }
            }
        }
        PaddedBringIntoView {
        LazyRow(
            state = tabListState,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            contentPadding = PaddingValues(horizontal = NovaDimens.Gutter),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(contentTabs, key = { _, title -> "tab_$title" }) { index, title ->
                val selected = activeTab == title
                val tabRequester = tabRequesters.getOrPut(title) { FocusRequester() }
                FocusableItem(
                    // 首次进入默认聚焦「精选」胶囊；从其它页面返回时恢复到离开前聚焦的胶囊
                    isFocusTarget = initialTarget == "__tab_$title" ||
                        (initialTarget == null && title == "精选"),
                    leftBoundary = index == 0,
                    rightBoundary = false,
                    upBoundary = false,
                    downBoundary = false,
                    onFocused = { onFocusChanged("__tab_$title") },
                    onClick = { onContentTabClick(title) },
                    requester = tabRequester,
                    shape = NovaDimens.ShapeControl,
                    backgroundColor = if (selected) Accent else Color.Transparent,
                    // 选中的 tab 获焦时保留主色背景；未选中的 tab 获焦时不铺背景（只要渐变边框），
                    // 同时关掉外发光，因为 shadow 会把形状内部也铺一层半透明色（呈现为灰底）
                    focusedBackgroundColor = if (selected) Accent else Color.Transparent,
                    focusColor = Color.Transparent,
                    // 未选中且未获焦的 tab：常驻一圈淡淡的渐变边框
                    restingBorder = if (selected) null else tabIdleBorder,
                    modifier = Modifier.height(NovaDimens.TabHeight),
                ) { active ->
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = title,
                            color = if (active || selected) Color.White else OnSurface.copy(alpha = 0.74f),
                            fontSize = 14.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }
            }
        }
        }
        // 频道条与下方内容之间的留白
        Spacer(Modifier.height(14.dp))
    }
}

/**
 * 首页双列沉浸式 Banner 轮播（口碑榜列表）：
 * 每屏并排两张 16:9 剧照卡，单张图不再被拉得过宽而裁切变形；
 * 左右键先在两张卡之间移动焦点，越过首尾时整页翻到上一/下一组（循环），
 * 下方圆点指示当前页。
 */
@Composable
private fun HeroBanner(
    items: List<MediaItem>,
    focusTargetId: String?,
    onFocused: (String) -> Unit,
    onClick: (MediaItem) -> Unit,
) {
    if (items.isEmpty()) return
    val pageCount = (items.size + 1) / 2
    val initialIndex = remember(items, focusTargetId) {
        items.indexOfFirst { "banner_${it.id}" == focusTargetId }
    }
    var page by remember { mutableIntStateOf(if (initialIndex >= 0) initialIndex / 2 else 0) }
    var direction by remember { mutableIntStateOf(1) }
    var focusTarget by remember { mutableStateOf(initialIndex.takeIf { it >= 0 }) }
    val safePage = if (page in 0 until pageCount) page else 0

    fun moveTo(target: Int) {
        if (target !in items.indices) return
        val targetPage = target / 2
        if (targetPage != safePage) {
            direction = if (targetPage > safePage) 1 else -1
            page = targetPage
        }
        focusTarget = target
    }

    Column(
        Modifier.fillMaxWidth().height(NovaDimens.BannerHeight)
            .padding(horizontal = NovaDimens.Gutter)
    ) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AnimatedContent(
                targetState = safePage,
                transitionSpec = {
                    val dir = direction
                    (slideInHorizontally(tween(360, easing = TvFocus.SCROLL_EASING)) { full -> dir * full } +
                        fadeIn(tween(240)))
                        .togetherWith(
                            slideOutHorizontally(tween(360, easing = TvFocus.SCROLL_EASING)) { full -> -dir * full } +
                                fadeOut(tween(180))
                        )
                },
                modifier = Modifier.fillMaxSize(),
                label = "heroCarousel",
            ) { pg ->
                val start = pg * 2
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    for (slot in 0 until 2) {
                        val idx = start + slot
                        val item = items.getOrNull(idx)
                        if (item == null) {
                            // 末页只有一张时，用占位保持左卡半宽
                            Spacer(Modifier.weight(1f))
                        } else {
                            val isLeft = slot == 0
                            val goLeft = if (isLeft) {
                                if (pg > 0) pg * 2 - 1 else items.lastIndex
                            } else idx - 1
                            val goRight = if (isLeft && idx + 1 < items.size) {
                                idx + 1
                            } else if (idx == items.lastIndex) {
                                0
                            } else {
                                (pg + 1) * 2
                            }
                            FocusableItem(
                                isFocusTarget = focusTarget == idx,
                                leftBoundary = false, rightBoundary = false,
                                upBoundary = false, downBoundary = false,
                                onLeftKey = { moveTo(goLeft) },
                                onRightKey = { moveTo(goRight) },
                                onFocused = {
                                    if (focusTarget != null) focusTarget = null
                                    onFocused("banner_${item.id}")
                                },
                                onClick = { onClick(item) },
                                shape = NovaDimens.ShapePanel,
                                backgroundColor = Surface,
                                // 卡片改用细白边，不用发光；间距加大让边框不贴邻卡
                                focusColor = Color.Transparent,
                                focusScale = 1.04f,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            ) { active ->
                                HeroCard(item, active)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().height(12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pageCount > 1) {
                repeat(pageCount) { i ->
                    val selected = i == safePage
                    Box(
                        Modifier.padding(horizontal = 2.5.dp).height(5.dp)
                            .width(if (selected) 18.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (selected) Accent else Color.White.copy(alpha = 0.35f))
                    )
                }
            }
        }
    }
}

/** 单张轮播剧照卡：底图 + 暗角渐变 + 口碑/评分徽标 + 标题元信息 + 播放圆钮 */
@Composable
private fun HeroCard(item: MediaItem, active: Boolean) {
    val context = LocalContext.current
    // 记住图片请求：避免每次重组都重新 new ImageRequest.Builder（会反复做 header 校验与缓存 key 计算）
    val imageRequest = remember(context, item.posterUrl) {
        ImageRequest.Builder(context).data(item.posterUrl)
            .addHeader("Referer", AppConfig.DOUBAN_REFERER)
            .addHeader("User-Agent", AppConfig.UA)
            .crossfade(false)
            .build()
    }
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // 左侧压暗保证文字可读（用主题底色，避免蓝黑脏色）
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to Background.copy(alpha = 0.85f),
                        0.45f to Background.copy(alpha = 0.5f),
                        0.78f to Background.copy(alpha = 0.12f),
                        1f to Color.Transparent,
                    )
                )
            )
        )
        // 底部压暗过渡
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.48f to Background.copy(alpha = 0.1f),
                        0.78f to Background.copy(alpha = 0.6f),
                        1f to Background.copy(alpha = 0.93f),
                    )
                )
            )
        )

        // 左上：口碑榜 + 评分徽标
        Row(
            Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.clip(NovaDimens.ShapeBadge).background(Accent)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text("豆瓣口碑榜", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            if (item.hasRating) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.clip(NovaDimens.ShapeBadge)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text("★ ${item.rating}", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 左下：标题 + 元信息（右侧给播放圆钮留位）
        Column(
            Modifier.align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 62.dp, bottom = 14.dp)
        ) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 28.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            val meta = listOfNotNull(
                item.year.takeIf { it.isNotBlank() },
                item.region.takeIf { it.isNotBlank() },
                item.genres.replace("/", " · ").takeIf { it.isNotBlank() },
            ).joinToString(" · ").ifBlank { item.subtitle }
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 右下：播放圆钮
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp)
                .size(40.dp).clip(CircleShape).background(Accent),
            contentAlignment = Alignment.Center,
        ) {
            Text("▶", color = Color.White, fontSize = 15.sp)
        }

    }
}

/** 横向内容行：一行一个分类，左右换片 */
@Composable
private fun ContentRow(
    title: String,
    count: Int,
    items: List<MediaItem>,
    initialTarget: String?,
    pendingFocusKey: String?,
    onClearPendingFocus: () -> Unit,
    onRequestFocus: (rowTitle: String, key: String) -> Unit,
    prevRowTitle: String?,
    prevRowLastKey: String?,
    nextRowTitle: String?,
    nextRowFirstKey: String?,
    onFocusChanged: (String) -> Unit,
    onItemClick: (MediaItem) -> Unit,
) {
    val rowState = rememberLazyListState()
    val rowFollower = rememberFocusCentering()

    fun cardKey(index: Int): String = "card_${title}_${items[index].id}"

    // 返回首页恢复现场：目标卡不在首屏组合内时先平滑滚过去，
    // 卡片组合后 FocusableItem 自己会请求焦点，再触发上面的居中滚动
    LaunchedEffect(initialTarget) {
        if (initialTarget == null) return@LaunchedEffect
        val prefix = "card_${title}_"
        if (!initialTarget.startsWith(prefix)) return@LaunchedEffect
        while (rowState.layoutInfo.totalItemsCount == 0) withFrameNanos { }
        val index = items.indexOfFirst { "card_${title}_${it.id}" == initialTarget }
        if (index >= 0 && rowState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            rowState.animateScrollToItem(index)
        }
    }

    // 跨行循环时目标可能在行尾未组合：先把目标卡滚进组合，FocusableItem 再请求焦点
    LaunchedEffect(pendingFocusKey) {
        val target = pendingFocusKey ?: return@LaunchedEffect
        val prefix = "card_${title}_"
        if (!target.startsWith(prefix)) return@LaunchedEffect
        val index = items.indexOfFirst { "card_${title}_${it.id}" == target }
        if (index >= 0 && rowState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            rowState.animateScrollToItem(index)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = NovaDimens.Gutter, end = NovaDimens.Gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(4.dp).height(16.dp).clip(NovaDimens.ShapeBadge).background(Gold)
            )
            Spacer(Modifier.width(8.dp))
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("$count 部", color = TextSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        // 上下各留 8dp：吸收聚焦放大后的溢出，避免卡片/边框被 LazyRow 裁切；
        // 不再使用系统自动 bringIntoView，改由 focusedIndex 变化时平滑居中滚动
        ManualBringIntoView {
        LazyRow(
            state = rowState,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(
                start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 8.dp, bottom = 8.dp,
            ),
        ) {
            itemsIndexed(items, key = { _, item -> "card_${title}_${item.id}" }) { index, item ->
                val key = cardKey(index)
                val canWrapLeft = index == 0 && prevRowTitle != null && prevRowLastKey != null
                val canWrapRight = index == items.lastIndex && nextRowTitle != null && nextRowFirstKey != null
                PosterCard(
                    item = item,
                    isFocusTarget = key == initialTarget || key == pendingFocusKey,
                    isFirst = index == 0,
                    isLast = index == items.lastIndex,
                    onFocused = {
                        if (pendingFocusKey == key) onClearPendingFocus()
                        // 直接驱动居中跟随，不再写局部 state 触发整行重组：
                        // 左右换卡每按一次只做滚动计算，不重组这一行所有卡片
                        rowFollower.centerList(rowState, index)
                        onFocusChanged(key)
                    },
                    onClick = { onItemClick(item) },
                    onLeftKey = if (canWrapLeft) {
                        { onRequestFocus(prevRowTitle!!, prevRowLastKey!!) }
                    } else null,
                    onRightKey = if (canWrapRight) {
                        { onRequestFocus(nextRowTitle!!, nextRowFirstKey!!) }
                    } else null,
                )
            }
        }
        }
    }
}

/**
 * 海报卡（首页行 / 搜索网格共用）：
 * 2:3 海报 + 底部渐变标题压在图上 + 左上角金色评分徽标；聚焦放大 + 白框 + 居中主色播放圆标。
 */
@Composable
fun PosterCard(
    item: MediaItem,
    isFocusTarget: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(132.dp),
    onLeftKey: (() -> Unit)? = null,
    onRightKey: (() -> Unit)? = null,
) {
    FocusableItem(
        isFocusTarget = isFocusTarget,
        leftBoundary = isFirst && onLeftKey == null,
        rightBoundary = isLast && onRightKey == null,
        upBoundary = false, downBoundary = false,
        onFocused = onFocused, onClick = onClick,
        onLeftKey = onLeftKey, onRightKey = onRightKey,
        shape = NovaDimens.ShapePoster, backgroundColor = Surface,
        // 对齐奇异果 TV：细白边 + 更大卡间距，不要发光
        focusColor = Color.Transparent, focusScale = 1.06f,
        modifier = modifier.aspectRatio(2f / 3f),
    ) { active ->
        Box(Modifier.fillMaxSize().clip(NovaDimens.ShapePoster)) {
            Poster(item.posterUrl, ContentScale.Crop)

            // 底部渐变 + 片名/国别/演员压在图上（极光TV 式）
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(106.dp).background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.42f to Color(0x73000000),
                            1f to Color(0xF2000000),
                        )
                    )
                )
            )
            // 左下角主题色柔光：从卡片左下角向中心淡出，与右上角评分角标呼应
            // ShaderBrush 内部按卡片尺寸缓存 shader，绘制时不再每帧重新创建径向渐变
            val glowBrush = remember(Accent, AccentEnd) {
                object : ShaderBrush() {
                    override fun createShader(size: Size): Shader = RadialGradientShader(
                        center = Offset(0f, size.height),
                        radius = size.width * 0.95f,
                        colors = listOf(
                            Accent.copy(alpha = 0.34f),
                            AccentEnd.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                    )
                }
            }
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(brush = glowBrush)
                }
            )
            Column(
                Modifier.align(Alignment.BottomStart)
                    .padding(start = 10.dp, end = 10.dp, bottom = 9.dp),
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOf(item.region, item.actors)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = meta,
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.hasRating) {
                // 评分角标：紧贴卡片右上角（无外边距），只把朝内的一角（左下角）做圆角；
                // 黑色半透明底 + 辅助色文字，尺寸收紧、字号略放大
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(bottomStart = 8.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 5.dp, vertical = 2.5.dp),
                ) {
                    Text(
                        text = "★ ${item.rating}",
                        color = Gold,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (active) {
                Box(
                    Modifier.align(Alignment.Center).size(40.dp).clip(CircleShape)
                        .background(Accent.copy(alpha = 0.95f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▶", color = Color.White, fontSize = 16.sp)
                }
            }
        }
    }
}

/** 首屏加载骨架：两行占位卡片，避免加载时页面空荡突兀 */
@Composable
private fun HomeSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(NovaDimens.SectionGap)) {
        Box(
            Modifier.padding(horizontal = NovaDimens.Gutter).fillMaxWidth()
                .height(NovaDimens.BannerHeight)
        ) {
            Row(
                Modifier.fillMaxWidth().height(NovaDimens.BannerHeight - 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(2) {
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .clip(NovaDimens.ShapePanel).background(Surface.copy(alpha = 0.55f))
                    )
                }
            }
        }
        repeat(2) {
            Column {
                Box(
                    Modifier.padding(start = NovaDimens.Gutter).width(96.dp).height(18.dp)
                        .clip(NovaDimens.ShapeBadge).background(Surface.copy(alpha = 0.6f))
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.padding(horizontal = NovaDimens.Gutter),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    repeat(6) {
                        Box(
                            Modifier.width(132.dp).aspectRatio(2f / 3f)
                                .clip(NovaDimens.ShapePoster).background(Surface.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Poster(url: String, contentScale: ContentScale) {
    if (url.isBlank()) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Surface, BackgroundTop))
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text("无封面", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    } else {
        val context = LocalContext.current
        val imageRequest = remember(context, url) {
            ImageRequest.Builder(context).data(url)
                .addHeader("Referer", AppConfig.DOUBAN_REFERER)
                .addHeader("User-Agent", AppConfig.UA)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = null, contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
