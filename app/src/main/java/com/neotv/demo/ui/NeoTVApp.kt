package com.neotv.demo.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.neotv.demo.R
import com.neotv.demo.config.AppConfig
import com.neotv.demo.config.SourceSite
import com.neotv.demo.data.AppStore
import com.neotv.demo.data.MediaRepository
import com.neotv.demo.data.SourceResolveState
import com.neotv.demo.focus.FocusMemory
import com.neotv.demo.model.Episode
import com.neotv.demo.model.MediaDetail
import com.neotv.demo.model.MediaItem
import com.neotv.demo.model.MediaRow
import com.neotv.demo.theme.NovaTheme
import com.neotv.demo.theme.TvFocus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Live : Route
    data object Favorites : Route
    data object History : Route
    data object Settings : Route
    data object Recommend : Route
    data class Detail(val item: MediaItem, val from: Route = Route.Home) : Route
    data class Player(
        val item: MediaItem,
        val episode: Episode,
        val fromLive: Boolean = false,
        val detailFrom: Route = Route.Home,
    ) : Route
}

/** 顶层导航：状态切换（demo 阶段不引入 Navigation 组件）。 */
@Composable
fun NeoTVApp(
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    onSplashDone: () -> Unit = {},
) {
    val context = LocalContext.current
    // 开屏：启动先展示旧项目的品牌开屏图，停留片刻淡出后再进入首页
    var splashVisible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        // 等首帧真正绘制（此时系统启动页即将退场）再开始计时，保证开屏图能完整展示
        withFrameNanos { }
        delay(1800)
        splashVisible = false
        delay(420)
        onSplashDone()
    }
    val store = remember { AppStore(context) }
    val repository = remember { MediaRepository(store = store) }

    var banner by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var rows by remember { mutableStateOf<List<MediaRow>>(emptyList()) }
    var homeLoading by remember { mutableStateOf(true) }
    var channels by remember { mutableStateOf<List<MediaItem>>(emptyList()) }

    var route by remember { mutableStateOf<Route>(Route.Home) }
    // 首页滚动位置 / 选中频道提到顶层：进入详情再返回时不丢滚动位置与选中态
    val homeListState = rememberLazyListState()
    var homeTab by remember { mutableStateOf("精选") }
    val focusMemory = remember { FocusMemory() }
    // 推荐页筛选 / 列表 / 滚动 / 焦点都提到顶层：进详情再返回不丢状态
    val recommendState = remember { RecommendScreenState() }
    val recommendGridState = rememberLazyGridState()
    val recommendFocusMemory = remember { FocusMemory() }
    var detail by remember { mutableStateOf<MediaDetail?>(null) }
    var loadedDetailId by remember { mutableStateOf<String?>(null) }
    var selectedSource by remember { mutableStateOf(0) }
    var favoriteVersion by remember { mutableStateOf(0) }
    var historyVersion by remember { mutableStateOf(0) }
    var sources by remember { mutableStateOf<List<SourceSite>>(store.sources) }
    var m3uUrl by remember { mutableStateOf(store.m3uUrl) }
    // 详情/片源解析放在 App 级作用域：进出播放器不取消、不重查（详情页的 LaunchedEffect
    // 会随 AnimatedContent 切走而销毁，直接在那里 collect 退回时就会从头再请求一遍片源）
    val appScope = rememberCoroutineScope()
    var detailLoadJob by remember { mutableStateOf<Job?>(null) }

    /** 只在「换了一部影片」时才重新拉详情与片源；同一部进出播放器保持原样 */
    fun ensureDetailLoaded(item: MediaItem) {
        if (loadedDetailId == item.id && detail != null) return
        detailLoadJob?.cancel()
        loadedDetailId = item.id
        selectedSource = 0
        detail = MediaDetail(
            item, emptyList(), loadingSources = true,
            queriedSources = 0,
            totalSources = AppConfig.PLAY_SOURCES.size + store.sources.size,
        )
        detailLoadJob = appScope.launch {
            val full = repository.getDoubanDetail(item)
            detail = detail?.copy(item = full)
            // 历史不在打开详情时记录：等真正开始播放后由 PlayerScreen 回调写入
            repository.resolveSources(full, store.sources).collect { state ->
                detail = detail?.applyResolveState(state)
            }
        }
    }

    // ---- 搜索：输入即搜（350ms 防抖），状态提到顶层，详情返回搜索页时结果还在 ----
    var searchKeyword by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var searchedKeyword by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchHistory by remember { mutableStateOf(store.searchHistory) }

    LaunchedEffect(Unit) {
        val (b, r) = repository.getHomeRows()
        banner = b
        rows = r
        homeLoading = false
    }
    LaunchedEffect(Unit) {
        channels = repository.getChannels()
    }
    LaunchedEffect(searchKeyword) {
        val kw = searchKeyword.trim()
        if (kw.isEmpty()) {
            searchResults = emptyList()
            searchedKeyword = ""
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(350) // 边打字边等一等，停下来再发请求
        val res = repository.search(kw)
        searchResults = res
        searchedKeyword = kw
        searching = false
    }

    val hotKeywords = remember(banner, rows) {
        (banner + rows.flatMap { it.items })
            .map { it.title }.filter { it.isNotBlank() }.distinct().take(10)
    }

    Box(modifier = modifier.fillMaxSize()) {
    AnimatedContent(
        targetState = route,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val forward = targetState.depth() > initialState.depth()
            val enter = slideInHorizontally(
                animationSpec = tween(320, easing = TvFocus.SCROLL_EASING)
            ) { full -> if (forward) full / 9 else -full / 9 } + fadeIn(tween(220))
            val exit = slideOutHorizontally(
                animationSpec = tween(320, easing = TvFocus.SCROLL_EASING)
            ) { full -> if (forward) -full / 16 else full / 16 } + fadeOut(tween(180))
            enter togetherWith exit
        },
        label = "routeTransition",
    ) { current ->
    when (current) {
        Route.Home -> HomeScreen(
            banner = banner, rows = rows, loading = homeLoading,
            onItemClick = { item -> route = Route.Detail(item) },
            onSearchClick = {
                searchKeyword = ""
                searchResults = emptyList()
                searchedKeyword = ""
                route = Route.Search
            },
            onRecommendClick = { route = Route.Recommend },
            onLiveClick = { route = Route.Live },
            onFavoritesClick = { route = Route.Favorites },
            onHistoryClick = { route = Route.History },
            onSettingsClick = { route = Route.Settings },
            listState = homeListState,
            activeTab = homeTab,
            onActiveTabChange = { homeTab = it },
            focusTargetId = focusMemory.snapshot(),
            onFocusChanged = { focusMemory.currentId = it },
            modifier = Modifier,
        )

        Route.Search -> SearchScreen(
            keyword = searchKeyword,
            results = searchResults,
            searching = searching,
            searchedKeyword = searchedKeyword,
            history = searchHistory,
            hotKeywords = hotKeywords,
            onKeywordChange = { searchKeyword = it },
            onKeywordPicked = { kw ->
                searchKeyword = kw
                store.addSearchHistory(kw)
                searchHistory = store.searchHistory
            },
            onResultClick = { item ->
                if (searchKeyword.isNotBlank()) {
                    store.addSearchHistory(searchKeyword.trim())
                    searchHistory = store.searchHistory
                }
                route = Route.Detail(item, from = Route.Search)
            },
            onBack = { route = Route.Home },
            modifier = Modifier,
        )

        Route.Live -> LiveScreen(
            channels = channels,
            onBack = { route = Route.Home },
            onFullScreen = { item ->
                route = Route.Player(item, Episode(item.title, item.sourceUrl), fromLive = true)
            },
            modifier = Modifier,
        )

        Route.Favorites -> {
            val items = remember(favoriteVersion) { store.favorites }
            LibraryScreen(
                title = "我的收藏", items = items, emptyText = "还没有收藏，去详情页收藏喜欢的影片吧",
                onItemClick = { item -> route = Route.Detail(item, from = Route.Favorites) },
                onBack = { route = Route.Home }, modifier = Modifier,
                onClear = { store.clearFavorites(); favoriteVersion++ },
                onDelete = { item -> store.removeFavorite(item.id); favoriteVersion++ },
            )
        }

        Route.History -> {
            val records = remember(historyVersion) { store.history }
            LibraryScreen(
                title = "观看历史", items = records.map { it.item }, emptyText = "还没有观看记录",
                records = records,
                onItemClick = { item ->
                    val record = records.firstOrNull { it.item.id == item.id }
                    if (record?.canResume == true) {
                        // 有上次播放的剧集与地址，直接进入播放器并从保存的时间点续播
                        route = Route.Player(
                            record.item.copy(sourceUrl = record.episode.url),
                            record.episode, detailFrom = Route.History,
                        )
                    } else {
                        route = Route.Detail(item, from = Route.History)
                    }
                },
                onBack = { route = Route.Home },
                onClear = { store.clearHistory(); historyVersion++ },
                onDelete = { item -> store.removeHistory(item.id); historyVersion++ },
                modifier = Modifier,
            )
        }

        Route.Recommend -> RecommendScreen(
            repository = repository,
            state = recommendState,
            gridState = recommendGridState,
            focusTargetId = recommendFocusMemory.snapshot(),
            onFocusChanged = { recommendFocusMemory.currentId = it },
            onItemClick = { item -> route = Route.Detail(item, from = Route.Recommend) },
            onBack = { route = Route.Home },
            modifier = Modifier,
        )

        Route.Settings -> SettingsScreen(
            sources = sources, m3uUrl = m3uUrl,
            onAddSource = { name, api ->
                val site = SourceSite("custom_${System.currentTimeMillis()}", name, api)
                store.sources = store.sources + site
                sources = store.sources
            },
            onRemoveSource = { key ->
                store.sources = store.sources.filterNot { it.key == key }
                sources = store.sources
            },
            onM3uChange = { url ->
                store.m3uUrl = url
                m3uUrl = url
            },
            onThemeChange = { id ->
                NovaTheme.select(id)
                store.themeId = id
            },
            onBack = { route = Route.Home }, modifier = Modifier,
        )

        is Route.Detail -> {
            // 同一部影片进出播放器不重新拉详情/片源；只有换片才重新加载
            LaunchedEffect(current.item.id) { ensureDetailLoaded(current.item) }
            val fav = remember(current.item.id, favoriteVersion) { store.isFavorite(current.item.id) }
            DetailScreen(
                detail = detail ?: MediaDetail(current.item, emptyList(), loadingSources = true),
                selectedSourceIndex = selectedSource,
                onSourceSelect = { selectedSource = it },
                onEpisodeClick = { episode ->
                    val playItem = (detail?.item ?: current.item).copy(sourceUrl = episode.url)
                    route = Route.Player(playItem, episode, detailFrom = current.from)
                },
                onBack = { route = current.from },
                modifier = Modifier,
                isFavorite = fav,
                onToggleFavorite = { store.toggleFavorite(detail?.item ?: current.item); favoriteVersion++ },
            )
        }

        is Route.Player -> {
            val progressKey = "${current.item.id}_${current.episode.name}"
            PlayerScreen(
                item = current.item, title = current.episode.name,
                startPositionMs = if (current.fromLive) 0L
                else remember(progressKey) { store.getProgress(progressKey) },
                onSaveProgress = { ms, duration ->
                    if (!current.fromLive) {
                        store.saveWatch(current.item, current.episode, ms, duration)
                        historyVersion++
                    }
                },
                onPlaybackStarted = {
                    if (!current.fromLive) {
                        store.addHistory(current.item, current.episode)
                        historyVersion++
                    }
                },
                onBack = {
                    if (current.fromLive) route = Route.Live
                    else route = Route.Detail(current.item, current.detailFrom)
                },
                modifier = Modifier,
            )
        }
    }
    }

    // 开屏层盖在应用之上，淡出后露出首页
    AnimatedVisibility(
        visible = splashVisible,
        enter = fadeIn(tween(0)),
        exit = fadeOut(tween(420)),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Image(
                painter = painterResource(R.drawable.splash_start),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
    }
}

/** 页面层级：用于决定转场方向（前进/返回） */
private fun Route.depth(): Int = when (this) {
    Route.Home -> 0
    Route.Search, Route.Live, Route.Favorites, Route.History, Route.Settings, Route.Recommend -> 1
    is Route.Detail -> from.depth() + 1
    is Route.Player -> if (fromLive) 2 else detailFrom.depth() + 2
}

/** 把渐进式片源状态合进详情 */
private fun MediaDetail.applyResolveState(state: SourceResolveState): MediaDetail = when (state) {
    is SourceResolveState.Progress -> copy(
        sources = state.sources,
        loadingSources = true,
        queriedSources = state.done,
        totalSources = state.total,
    )
    is SourceResolveState.Finished -> copy(
        sources = state.sources,
        loadingSources = false,
        queriedSources = state.done,
        totalSources = state.total,
        sourcesMatched = state.matched,
    )
}
