package com.neotv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.R
import com.neotv.app.data.MediaRepository
import com.neotv.app.data.RecommendPager
import com.neotv.app.model.MediaItem
import com.neotv.app.model.RecommendCategory
import com.neotv.app.model.RecommendMeta
import com.neotv.app.model.RecommendSort
import com.neotv.app.theme.TvFocus
import com.neotv.app.theme.Accent
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.Gold
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 推荐页状态：提到 NeoTVApp 顶层持有，进入详情再返回时保留筛选条件、
 * 已加载列表与滚动位置。
 */
class RecommendScreenState {
    var meta by mutableStateOf(RecommendMeta.fallback())
    internal var metaLoaded by mutableStateOf(false)
    var categoryId by mutableStateOf(RecommendCategory.MOVIE.id)
    var type by mutableStateOf("全部")
    var area by mutableStateOf("全部")
    var year by mutableStateOf("全部")
    var sort by mutableStateOf("T")
    var items by mutableStateOf<List<MediaItem>>(emptyList())
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var hasMore by mutableStateOf(true)
    var loadMoreError by mutableStateOf(false)
    var error by mutableStateOf(false)
    // 当前筛选条件对应的多子查询分页器（突破豆瓣单条件 500 条上限）
    internal var pager: RecommendPager? = null
    var reloadTick by mutableIntStateOf(0)
    /** 已加载的筛选条件：返回本页时条件未变就不清空列表重载，保住滚动位置与焦点 */
    internal var loadedQueryKey: List<String>? = null
}

/**
 * 发现推荐（对应旧项目 RecommendPage / 更多推荐）：
 * 一级分类 + 类型 / 地区 / 年代 / 排序 多维筛选，五列海报网格；
 * 支持返回键先回顶部、筛选切换取消旧请求、滚到底部自动加载更多。
 */
@Composable
fun RecommendScreen(
    repository: MediaRepository,
    state: RecommendScreenState,
    gridState: LazyGridState,
    onItemClick: (MediaItem) -> Unit,
    onBack: () -> Unit,
    focusTargetId: String? = null,
    onFocusChanged: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    /** 从详情返回时的网格滚动位置：首帧瞬时复位，避免先顶部再等焦点恢复滚回 */
    restoreScrollIndex: Int = 0,
    restoreScrollOffset: Int = 0,
) {
    val initialTarget = remember { focusTargetId }
    LaunchedEffect(Unit) {
        if (restoreScrollIndex <= 0 && restoreScrollOffset <= 0) return@LaunchedEffect
        withFrameNanos { }
        gridState.scrollToItem(restoreScrollIndex, restoreScrollOffset)
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val topThresholdPx = with(density) { 80.dp.toPx() }
    val categoryRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val luckyRequester = remember { FocusRequester() }
    // 片库盲盒：从当前筛选结果里随机开一部，尽量避免连续两次抽到同一部
    var lastLuckyId by remember { mutableStateOf<String?>(null) }
    val onLuckyClick: (() -> Unit)? = if (!state.loading && state.items.isNotEmpty()) {
        {
            val pool = state.items.filter { it.id != lastLuckyId }.ifEmpty { state.items }
            val pick = pool.random()
            lastLuckyId = pick.id
            onItemClick(pick)
        }
    } else null
    // 纵向跟随居中：单独按动带缓动，按住连发瞬时紧跟焦点，不卡顿也不掉出视口
    val focusCentering = rememberFocusCentering()

    // 初始/恢复目标焦点只请求一次：懒加载项滚出视口再回到组合时，不能再次抢焦点
    var initialFocusArmed by remember { mutableStateOf(true) }
    // 已纵向居中的行（卡片 index / 6）：同一行内左右切换不再滚动，换行才平滑居中
    var anchoredRow by remember { mutableIntStateOf(-1) }
    // 行首/行尾左右循环时要接管焦点的目标卡片 key
    var pendingFocusKey by remember { mutableStateOf<String?>(null) }
    // 回到顶部滚动去重：连续按上键时取消上一次，避免多个动画叠加
    var scrollTopJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // 网格是否已精确停在顶部（标题 + 筛选面板完整可见）
    fun gridAtExactTop(): Boolean =
        gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0

    fun scrollGridToTop() {
        if (gridAtExactTop()) return
        scrollTopJob?.cancel()
        scrollTopJob = scope.launch { gridState.animateScrollToItem(0) }
    }

    fun isFilterKey(key: String): Boolean =
        key.startsWith("rec_cat_") || key.startsWith("rec_type_") ||
            key.startsWith("rec_area_") || key.startsWith("rec_year_") ||
            key.startsWith("rec_sort_")

    val reportFocus: (String) -> Unit = { key ->
        initialFocusArmed = false
        onFocusChanged(key)
        if (key.startsWith("rec_card_")) {
            if (pendingFocusKey == key) pendingFocusKey = null
            val cardIndex = state.items.indexOfFirst { "rec_card_${it.id}" == key }
            if (cardIndex >= 0) {
                val row = cardIndex / 6
                if (row != anchoredRow) {
                    anchoredRow = row
                    // 网格第 0 项是标题、第 1 项是筛选面板，卡片从第 2 项开始
                    focusCentering.centerGrid(gridState, 2 + cardIndex, key)
                }
            }
        } else {
            // 焦点离开卡片网格（筛选面板等）后，下次回到网格重新对齐当前行
            anchoredRow = -1
            focusCentering.cancel()
            // 筛选面板是网格里的单个大项，向上移动焦点时即使项被滚出屏幕上半部也仍在组合内，
            // 系统不会自动滚动；这里主动平滑回顶，保证聚焦的筛选胶囊可见且页面回到顶部
            if (isFilterKey(key)) scrollGridToTop()
        }
    }

    // 跨行循环：目标卡可能还没组合（在可视区外），先滚过去再让目标卡接管焦点
    fun requestCardFocus(index: Int) {
        val item = state.items.getOrNull(index) ?: return
        val key = "rec_card_${item.id}"
        scope.launch {
            val visible = gridState.layoutInfo.visibleItemsInfo.any { it.key == key }
            if (!visible) {
                // 网格第 0 项是标题、第 1 项是筛选面板，卡片从第 2 项开始
                gridState.animateScrollToItem(2 + index)
            }
            pendingFocusKey = key
        }
    }

    // 返回键：页面不在顶部时先平滑回顶并把焦点交回当前分类，已在顶部才返回首页（与旧页面一致）
    BackHandler {
        val info = gridState.layoutInfo
        val atTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset <= topThresholdPx
        if (!atTop) {
            scope.launch {
                gridState.animateScrollToItem(0)
                delay(80)
                runCatching { categoryRequesters[state.categoryId]?.requestFocus() }
            }
        } else {
            onBack()
        }
    }

    // 筛选元数据只拉一次，失败时保留内置兜底选项
    LaunchedEffect(Unit) {
        if (!state.metaLoaded) {
            state.meta = repository.getRecommendMeta()
            state.metaLoaded = true
        }
    }

    // 任意筛选条件变化：清空列表并拉第一页（旧请求随 key 变化自动取消）
    val queryKey = listOf(state.categoryId, state.type, state.area, state.year, state.sort, state.reloadTick.toString())
    LaunchedEffect(queryKey) {
        // 从详情/播放器返回本页时筛选条件未变且已有数据，直接保留列表与滚动位置，不清空重载
        if (state.loadedQueryKey == queryKey && state.items.isNotEmpty()) return@LaunchedEffect
        state.loadedQueryKey = queryKey
        // 换了筛选条件：列表重建，之前记录的行锚点与待接管焦点失效
        anchoredRow = -1
        focusCentering.cancel()
        pendingFocusKey = null
        state.loading = true
        state.loadingMore = false
        state.loadMoreError = false
        state.error = false
        state.items = emptyList()
        state.hasMore = true
        val pager = RecommendPager(
            categoryId = state.categoryId,
            type = state.type,
            area = state.area,
            year = state.year,
            sortName = state.sort,
            sorts = state.meta.filtersOf(state.categoryId).sorts.map { it.name },
            years = state.meta.years,
            load = { c, t, a, y, s, st, cnt ->
                repository.getRecommendPage(c, t, a, y, s, st, cnt)
            },
        )
        state.pager = pager
        val result = runCatching { pager.loadPage() }
        result.onSuccess { page ->
            state.items = page.items
            state.hasMore = page.hasMore && page.items.isNotEmpty()
        }.onFailure {
            state.error = true
            state.hasMore = false
        }
        state.loading = false
    }

    fun loadMore() {
        if (state.loading || state.loadingMore || state.loadMoreError || !state.hasMore) return
        val categoryId = state.categoryId
        val type = state.type
        val area = state.area
        val year = state.year
        val sort = state.sort
        val pager = state.pager ?: return
        state.loadingMore = true
        scope.launch {
            val result = runCatching { pager.loadPage() }
            val sameQuery = state.categoryId == categoryId && state.type == type &&
                state.area == area && state.year == year && state.sort == sort &&
                state.pager === pager
            if (sameQuery) {
                result.onSuccess { page ->
                    val seen = state.items.map { it.id }.toHashSet()
                    val fresh = page.items.filter { seen.add(it.id) }
                    state.items = state.items + fresh
                    state.hasMore = page.hasMore
                    state.loadMoreError = false
                }.onFailure {
                    state.loadMoreError = true
                }
                state.loadingMore = false
            }
        }
    }

    // 滚到接近底部（最后 6 个条目以内）自动加载下一页
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            !state.loading && !state.loadingMore && !state.loadMoreError &&
                state.hasMore && state.items.isNotEmpty() &&
                info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 7
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) loadMore()
    }

    // 骨架呼吸动画只在加载时创建：加载完成后动画随组合销毁，不再空转占用每帧回调。
    // 返回 State 而不是解包后的值：骨架格子在 graphicsLayer 绘制阶段读取 alpha，
    // 动画每帧只更新图层透明度，不触发列表/页面重组。
    val skeletonPulse = if (state.loading) {
        rememberInfiniteTransition(label = "recSkeleton").animateFloat(
            initialValue = 0.34f,
            targetValue = 0.62f,
            animationSpec = infiniteRepeatable(
                animation = tween(820), repeatMode = RepeatMode.Reverse,
            ),
            label = "recSkeletonAlpha",
        )
    } else null

    val filters = state.meta.filtersOf(state.categoryId)
    val types = filters.types.ifEmpty { listOf("全部") }
    val areas = filters.areas.ifEmpty { listOf("全部") }
    val years = state.meta.years.ifEmpty { listOf("全部") }
    val sorts = filters.sorts.ifEmpty { listOf(RecommendSort("T", "综合排序")) }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        // 禁用系统默认 bringIntoView（焦点即贴边/瞬时跳变），纵向居中由 reportFocus 里
        // gridState.animateCenterItem 平滑驱动；筛选行的横向 LazyRow 内部自行恢复安全区滚动
        ManualBringIntoView {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                state = gridState,
                modifier = Modifier.fillMaxSize().verticalFocusFallback(gridState),
                contentPadding = PaddingValues(
                    start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 10.dp, bottom = 26.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "__rec_header__", span = { GridItemSpan(maxLineSpan) }) {
                    RecommendHeader()
                }

                item(key = "__rec_filters__", span = { GridItemSpan(maxLineSpan) }) {
                    RecommendFilterPanel(
                        state = state,
                        initialTarget = initialTarget,
                        initialFocusArmed = initialFocusArmed,
                        types = types,
                        areas = areas,
                        years = years,
                        sorts = sorts,
                        categoryRequesters = categoryRequesters,
                        luckyRequester = luckyRequester,
                        onLuckyClick = onLuckyClick,
                        onFocusChanged = reportFocus,
                        onTopUp = { scrollGridToTop() },
                        onDownToGrid = { requestCardFocus(0) },
                        onCategorySelect = { id ->
                            if (state.categoryId != id) {
                                state.categoryId = id
                                state.type = "全部"
                                state.area = "全部"
                                state.year = "全部"
                                state.sort = "T"
                            }
                        },
                        onTypeSelect = { if (state.type != it) state.type = it },
                        onAreaSelect = { if (state.area != it) state.area = it },
                        onYearSelect = { if (state.year != it) state.year = it },
                        onSortSelect = { if (state.sort != it) state.sort = it },
                    )
                }

                when {
                    state.loading -> {
                        items(count = 15, key = { "rec_sk_$it" }) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                    .graphicsLayer { alpha = skeletonPulse?.value ?: 0.45f }
                                    .clip(NovaDimens.ShapePoster)
                                    .background(Surface)
                            )
                        }
                    }

                    state.error -> {
                        item(key = "__rec_error__", span = { GridItemSpan(maxLineSpan) }) {
                            RecommendMessageState(
                                title = "推荐内容加载失败",
                                subtitle = "检查网络后按返回键回到顶部，重新选择筛选条件再试一次",
                            )
                        }
                    }

                    state.items.isEmpty() -> {
                        item(key = "__rec_empty__", span = { GridItemSpan(maxLineSpan) }) {
                            RecommendMessageState(
                                title = "没有符合条件的内容",
                                subtitle = "试试切换类型、地区或年代，发现更多好片",
                            )
                        }
                    }

                    else -> {
                        val lastIndex = state.items.lastIndex
                        itemsIndexed(
                            items = state.items,
                            key = { _, item -> "rec_card_${item.id}" },
                        ) { index, item ->
                            val key = "rec_card_${item.id}"
                            val col = index % 6
                            // 行首左键 → 上一行末位；行尾右键 → 下一行首位（与首页内容行循环规则一致）
                            val prevIndex = if (col == 0 && index > 0) index - 1 else null
                            val nextIndex = if ((col == 5 || index == lastIndex) && index < lastIndex) index + 1 else null
                            RecommendPosterCard(
                                item = item,
                                isFocusTarget = (initialFocusArmed && key == initialTarget) ||
                                    key == pendingFocusKey,
                                isFirst = col == 0 && prevIndex == null,
                                isLast = (col == 5 || index == lastIndex) && nextIndex == null,
                                onFocused = { reportFocus(key) },
                                onClick = { onItemClick(item) },
                                onLeftKey = prevIndex?.let { target -> { requestCardFocus(target) } },
                                onRightKey = nextIndex?.let { target -> { requestCardFocus(target) } },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        item(key = "__rec_footer__", span = { GridItemSpan(maxLineSpan) }) {
                            RecommendFooter(
                                loadingMore = state.loadingMore,
                                hasMore = state.hasMore,
                                loadMoreError = state.loadMoreError,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendHeader() {
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(4.dp).height(22.dp)
                .clip(RoundedCornerShape(2.dp)).background(Accent)
        )
        Spacer(Modifier.width(9.dp))
        Text("发现推荐", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Text(
            "豆瓣片库 · 按类型 / 地区 / 年代筛选好片",
            color = TextSecondary, fontSize = 11.5.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecommendFilterPanel(
    state: RecommendScreenState,
    initialTarget: String?,
    initialFocusArmed: Boolean,
    types: List<String>,
    areas: List<String>,
    years: List<String>,
    sorts: List<RecommendSort>,
    categoryRequesters: MutableMap<String, FocusRequester>,
    luckyRequester: FocusRequester?,
    /** 片库盲盒入口：列表就绪后非空；加载中 / 空结果时隐藏按钮 */
    onLuckyClick: (() -> Unit)?,
    onFocusChanged: (String) -> Unit,
    onTopUp: () -> Unit,
    onDownToGrid: () -> Unit,
    onCategorySelect: (String) -> Unit,
    onTypeSelect: (String) -> Unit,
    onAreaSelect: (String) -> Unit,
    onYearSelect: (String) -> Unit,
    onSortSelect: (String) -> Unit,
) {
    val idleBorder = remember {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.16f),
                Accent.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.07f),
            )
        )
    }
    val scope = rememberCoroutineScope()
    // 类型/地区/年代/排序四行的焦点目标与横向滚动状态：
    // 上下键显式按行序跳转，不再依赖系统「水平重叠」焦点搜索（行未对齐时会跳过中间行）。
    // requester 由每个胶囊按 (row,index) 自行创建并登记到共享表，元数据异步刷新后
    // 仍与实际附加的节点一一对应，避免重建数组造成旧引用请求焦点失败。
    val rowRequesters = remember { mutableMapOf<Pair<Int, Int>, FocusRequester>() }
    val rowListStates = remember { List(4) { LazyListState() } }

    // 从详情返回且上次停在「手气不错」时，显式把焦点收回到盲盒按钮：
    // 仅靠 isFocusTarget 的延迟请求会被首帧系统默认焦点（分类首个胶囊）触发的
    // initialFocusArmed=false 取消掉
    LaunchedEffect(initialTarget) {
        if (initialTarget == "rec_lucky" && onLuckyClick != null) {
            delay(150)
            runCatching { luckyRequester?.requestFocus() }
        }
    }

    /** fromRow=-1 表示分类行；delta=-1 向上、+1 向下 */
    fun moveVertical(fromRow: Int, fromIndex: Int, delta: Int) {
        val targetRow = fromRow + delta
        if (targetRow == -1) {
            runCatching { categoryRequesters[state.categoryId]?.requestFocus() }
            return
        }
        val rowCount = listOf(types.size, areas.size, years.size, sorts.size)
            .getOrNull(targetRow) ?: return
        if (rowCount == 0) return
        val targetIndex = fromIndex.coerceIn(0, rowCount - 1)
        val requester = rowRequesters[targetRow to targetIndex] ?: return
        scope.launch {
            val listState = rowListStates[targetRow]
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
                listState.animateScrollToItem(targetIndex)
            }
            requestFocusWithRetry(requester)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // 一级分类：电影 / 电视剧 / 综艺
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RecommendCategory.entries.forEachIndexed { index, category ->
                val selected = state.categoryId == category.id
                val requester = categoryRequesters.getOrPut(category.id) { FocusRequester() }
                val focusKey = "rec_cat_${category.id}"
                FocusableItem(
                    isFocusTarget = initialFocusArmed &&
                        (initialTarget == focusKey || (initialTarget == null && index == 0)),
                    leftBoundary = index == 0,
                    // 有盲盒按钮时，最后一个分类右移把焦点交给「手气不错」
                    rightBoundary = index == RecommendCategory.entries.lastIndex && onLuckyClick == null,
                    upBoundary = true,
                    downBoundary = false,
                    // 已是最顶行但页面未滚到顶时，再按上键把整页平滑滚回顶部
                    onUpKey = onTopUp,
                    onRightKey = if (index == RecommendCategory.entries.lastIndex && onLuckyClick != null) {
                        { runCatching { luckyRequester?.requestFocus() } }
                    } else null,
                    onDownKey = { moveVertical(-1, index, 1) },
                    onFocused = { onFocusChanged(focusKey) },
                    onClick = { onCategorySelect(category.id) },
                    requester = requester,
                    shape = NovaDimens.ShapeControl,
                    backgroundColor = if (selected) Accent else Surface.copy(alpha = 0.5f),
                    focusedBackgroundColor = if (selected) Accent else SurfaceLight.copy(alpha = 0.5f),
                    focusColor = Color.White,
                    restingBorder = if (selected) null else idleBorder,
                    modifier = Modifier.height(32.dp),
                ) { active ->
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 17.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = category.label,
                            color = if (selected || active) Color.White else OnSurface.copy(alpha = 0.82f),
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
            }
            // 片库盲盒入口：紧跟在一级分类后面；随机开一部，末位分类右移进入，左/下键回到当前分类
            if (onLuckyClick != null) {
                FocusableItem(
                    isFocusTarget = initialFocusArmed && initialTarget == "rec_lucky",
                    leftBoundary = false,
                    rightBoundary = true,
                    upBoundary = true,
                    downBoundary = false,
                    onLeftKey = {
                        runCatching { categoryRequesters[state.categoryId]?.requestFocus() }
                    },
                    onDownKey = {
                        runCatching { categoryRequesters[state.categoryId]?.requestFocus() }
                    },
                    onFocused = { onFocusChanged("rec_lucky") },
                    onClick = onLuckyClick,
                    requester = luckyRequester,
                    shape = NovaDimens.ShapeControl,
                    backgroundColor = Accent.copy(alpha = 0.20f),
                    focusedBackgroundColor = Accent,
                    focusColor = Color.White,
                    restingBorder = remember {
                        Brush.linearGradient(
                            listOf(
                                Accent.copy(alpha = 0.78f),
                                Color.White.copy(alpha = 0.30f),
                                Accent.copy(alpha = 0.56f),
                            )
                        )
                    },
                    modifier = Modifier.height(32.dp),
                ) { active ->
                    Row(
                        Modifier.fillMaxHeight().padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_dice),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "试试手气",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "返回键回到顶部",
                color = TextSecondary.copy(alpha = 0.65f), fontSize = 10.5.sp,
                maxLines = 1, softWrap = false,
            )
        }

        RecommendFilterRow(
            label = "类型",
            options = types.map { it to it },
            selectedValue = state.type,
            keyPrefix = "rec_type",
            rowIndex = 0,
            requesterMap = rowRequesters,
            listState = rowListStates[0],
            onVertical = ::moveVertical,
            initialTarget = initialTarget,
            initialFocusArmed = initialFocusArmed,
            idleBorder = idleBorder,
            onFocusChanged = onFocusChanged,
            onSelect = onTypeSelect,
        )
        RecommendFilterRow(
            label = "地区",
            options = areas.map { it to it },
            selectedValue = state.area,
            keyPrefix = "rec_area",
            rowIndex = 1,
            requesterMap = rowRequesters,
            listState = rowListStates[1],
            onVertical = ::moveVertical,
            initialTarget = initialTarget,
            initialFocusArmed = initialFocusArmed,
            idleBorder = idleBorder,
            onFocusChanged = onFocusChanged,
            onSelect = onAreaSelect,
        )
        RecommendFilterRow(
            label = "年代",
            options = years.map { it to it },
            selectedValue = state.year,
            keyPrefix = "rec_year",
            rowIndex = 2,
            requesterMap = rowRequesters,
            listState = rowListStates[2],
            onVertical = ::moveVertical,
            initialTarget = initialTarget,
            initialFocusArmed = initialFocusArmed,
            idleBorder = idleBorder,
            onFocusChanged = onFocusChanged,
            onSelect = onYearSelect,
        )
        RecommendFilterRow(
            label = "排序",
            options = sorts.map { it.name to it.text },
            selectedValue = state.sort,
            keyPrefix = "rec_sort",
            rowIndex = 3,
            requesterMap = rowRequesters,
            listState = rowListStates[3],
            onVertical = ::moveVertical,
            onDownToGrid = onDownToGrid,
            initialTarget = initialTarget,
            initialFocusArmed = initialFocusArmed,
            idleBorder = idleBorder,
            onFocusChanged = onFocusChanged,
            onSelect = onSortSelect,
        )
    }
}

@Composable
private fun RecommendFilterRow(
    label: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    keyPrefix: String,
    rowIndex: Int,
    requesterMap: MutableMap<Pair<Int, Int>, FocusRequester>,
    listState: LazyListState,
    onVertical: (Int, Int, Int) -> Unit,
    onDownToGrid: () -> Unit = {},
    initialTarget: String?,
    initialFocusArmed: Boolean,
    idleBorder: Brush,
    onFocusChanged: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    val active = selectedValue != "全部" && selectedValue != "T"
    Row(
        Modifier.fillMaxWidth().height(30.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (active) Gold else TextSecondary.copy(alpha = 0.8f),
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.width(32.dp),
        )
        Box(Modifier.weight(1f)) {
        PaddedBringIntoView {
        LazyRow(
            state = listState,
            // 左右各留 4dp 内边距（再用 offset 抵消，视觉位置不变），给焦点放大留出溢出空间；
            // 高度撑到 30dp，避免胶囊放大后上下被 LazyRow 自身边界裁掉。
            modifier = Modifier.fillMaxWidth().height(30.dp).offset(x = (-4).dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            itemsIndexed(options, key = { _, option -> "${keyPrefix}_${option.first}" }) { index, option ->
                val value = option.first
                val display = option.second
                val selected = value == selectedValue
                val focusKey = "${keyPrefix}_$value"
                FocusableItem(
                    isFocusTarget = initialFocusArmed && focusKey == initialTarget,
                    leftBoundary = index == 0,
                    rightBoundary = index == options.lastIndex,
                    upBoundary = false,
                    downBoundary = false,
                    onUpKey = { onVertical(rowIndex, index, -1) },
                    onDownKey = if (rowIndex < 3) ({ onVertical(rowIndex, index, 1) }) else onDownToGrid,
                    requester = remember(rowIndex, index) {
                        requesterMap.getOrPut(rowIndex to index) { FocusRequester() }
                    },
                    onFocused = { onFocusChanged(focusKey) },
                    onClick = { onSelect(value) },
                    shape = NovaDimens.ShapeControl,
                    backgroundColor = if (selected) Accent else Surface.copy(alpha = 0.5f),
                    focusedBackgroundColor = if (selected) Accent else SurfaceLight.copy(alpha = 0.5f),
                    focusColor = Color.White,
                    restingBorder = if (selected) null else idleBorder,
                    modifier = Modifier.height(28.dp),
                ) { chipActive ->
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = display,
                            color = when {
                                selected -> Color.White
                                chipActive -> Color.White
                                else -> OnSurface.copy(alpha = 0.78f)
                            },
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        }
        }
    }
}

/**
 * 片库专用海报卡：沿用首页 PosterCard 的海报、评分角标、焦点态与柔光，
 * 仅把底部文字改成三行（片名 / 国别·类型 / 演员），每行单行溢出隐藏，
 * 不影响首页、搜索等共用 PosterCard 的页面。
 */
@Composable
private fun RecommendPosterCard(
    item: MediaItem,
    isFocusTarget: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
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
        focusColor = Color.Transparent, focusScale = TvFocus.SCALE_CARD,
        modifier = modifier.aspectRatio(2f / 3f),
    ) { active ->
        Box(Modifier.fillMaxSize().clip(NovaDimens.ShapePoster)) {
            Poster(item.posterUrl, ContentScale.Crop)

            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(118.dp).background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.42f to Color(0x73000000),
                            1f to Color(0xF2000000),
                        )
                    )
                )
            )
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
            Box(Modifier.fillMaxSize().drawBehind { drawRect(brush = glowBrush) })

            val regionGenres = remember(item.region, item.genres) {
                listOf(item.region, item.genres)
                    .flatMap { it.split(" / ") }
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
            }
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
                if (regionGenres.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = regionGenres,
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.actors.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.actors,
                        color = Color.White.copy(alpha = 0.66f),
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.hasRating) {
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
                    Icon(
                        painter = painterResource(R.drawable.ic_play_rounded),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecommendFooter(
    loadingMore: Boolean,
    hasMore: Boolean,
    loadMoreError: Boolean,
) {
    Box(
        Modifier.fillMaxWidth().height(34.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> MusicLoading(compact = true)
            loadMoreError -> Text(
                "加载更多失败，返回顶部切换筛选后重试",
                color = TextSecondary, fontSize = 11.5.sp,
            )
            hasMore -> Text(
                "继续向下浏览，自动加载更多",
                color = TextSecondary.copy(alpha = 0.65f), fontSize = 11.sp,
            )
            else -> Text(
                "已经到底了",
                color = TextSecondary.copy(alpha = 0.65f), fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun RecommendMessageState(title: String, subtitle: String) {
    Box(
        Modifier.fillMaxWidth().height(170.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(Surface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("✦", color = Accent, fontSize = 18.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text(title, color = OnSurface.copy(alpha = 0.9f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(5.dp))
            Text(
                text = subtitle,
                color = TextSecondary, fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
