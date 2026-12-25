package com.neotv.app.ui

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
import com.neotv.app.R
import com.neotv.app.config.AppConfig
import com.neotv.app.config.LiveSourceEntry
import com.neotv.app.config.SourceSite
import com.neotv.app.data.AppStore
import com.neotv.app.data.LiveChannels
import com.neotv.app.data.LiveSource
import com.neotv.app.data.MediaRepository
import com.neotv.app.data.MusicRepository
import com.neotv.app.data.SourceResolveState
import com.neotv.app.focus.FocusMemory
import com.neotv.app.model.Episode
import com.neotv.app.model.MediaDetail
import com.neotv.app.model.MediaItem
import com.neotv.app.model.MediaRow
import com.neotv.app.theme.Background
import com.neotv.app.theme.NovaTheme
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Live : Route
    data object Music : Route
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
    val musicRepository = remember { MusicRepository() }

    var banner by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var rows by remember { mutableStateOf<List<MediaRow>>(emptyList()) }
    var homeLoading by remember { mutableStateOf(true) }
    var channels by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    // 直播源状态：来源 / 更新时间 / 首次加载中 / 刷新中 / 刷新结果提示
    var liveSource by remember { mutableStateOf(LiveSource.BUILTIN) }
    var liveUpdatedAt by remember { mutableStateOf(0L) }
    var liveLoading by remember { mutableStateOf(true) }
    var liveRefreshing by remember { mutableStateOf(false) }
    var liveMessage by remember { mutableStateOf<String?>(null) }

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
    // 与默认源同址的历史数据归一为空地址，使其显示为「内置公开源」
    var m3uUrl by remember {
        mutableStateOf(store.m3uUrl.takeIf { it != AppConfig.LIVE_PUBLIC_M3U }.orEmpty())
    }
    var liveSources by remember { mutableStateOf<List<LiveSourceEntry>>(store.liveSources) }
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
    fun applyLive(result: LiveChannels) {
        channels = result.channels
        liveSource = result.source
        liveUpdatedAt = result.updatedAt
    }

    /** 切换直播源：立即换频道列表，并清掉上次频道，保证进直播页从新源第一个频道开始 */
    fun switchLiveSource(url: String, successMessage: String? = null) {
        var trimmed = url.trim()
        // 已知失效源：不切换，提示用户并保留当前源
        if (trimmed in AppConfig.DEAD_LIVE_SOURCES) {
            liveMessage = "该直播源频道已全部失效，已为你跳过"
            return
        }
        store.m3uUrl = trimmed
        store.liveLastChannelId = ""
        m3uUrl = trimmed
        liveLoading = true
        appScope.launch {
            val res = repository.getChannels(trimmed)
            applyLive(res)
            liveLoading = false
            val fallback = when {
                trimmed.isNotBlank() && res.source == LiveSource.CUSTOM ->
                    "已切换直播源 · 共 ${res.channels.size} 个频道"
                trimmed.isNotBlank() ->
                    "直播源加载失败，已回退到${if (res.source == LiveSource.PUBLIC) "公开频道" else "内置测试频道"}"
                res.source == LiveSource.PUBLIC -> "已切换内置公开源 · 共 ${res.channels.size} 个频道"
                else -> "内置源加载失败 · 共 ${res.channels.size} 个测试频道"
            }
            liveMessage = successMessage ?: fallback
        }
    }

    /** 从地址推导直播源显示名：取域名，失败则用「直播源」 */
    fun sourceNameOf(url: String): String = runCatching {
        java.net.URI(url).host
    }.getOrNull().takeUnless { it.isNullOrBlank() } ?: "直播源"

    LaunchedEffect(Unit) {
        // 历史遗留的失效源（宝盒 bhzb.txt，频道地址全部过期）自动回退到默认源
        if (store.m3uUrl in AppConfig.DEAD_LIVE_SOURCES) {
            store.m3uUrl = ""
            m3uUrl = ""
        }
        // 旧版本把默认源地址存进了 m3uUrl，归一成空地址，避免被识别成「自定义源」
        if (store.m3uUrl == AppConfig.LIVE_PUBLIC_M3U) store.m3uUrl = ""
        // 进应用就先把频道列表准备好：优先本地缓存，没有缓存才拉取公开列表，失败回退内置测试流
        val first = repository.getChannels(store.m3uUrl)
        applyLive(first)
        liveLoading = false
        // 公开列表缓存过期（超过 6 小时）：后台静默刷新，不打扰当前观看
        if (store.m3uUrl.isBlank() && first.source == LiveSource.PUBLIC && repository.isLiveCacheStale()) {
            repository.refreshChannels(store.m3uUrl)?.let { fresh -> applyLive(fresh) }
        }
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

    // 根容器铺主题底色：转场时页面滑入/淡出露出的缝隙显示的是深色主题底，
    // 而不是 Activity 的 windowBackground（开屏品牌紫），避免切页闪紫边
    Box(modifier = modifier.fillMaxSize().background(Background)) {
    // 视频模块统一影院氛围底图（深炭黑→近黑 + 边缘蓝紫微光 + 细颗粒）；
    // 音乐模块页自带不透明背景覆盖，不受影响
    CinemaBackdrop(Modifier.matchParentSize())
    AnimatedContent(
        targetState = route,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val forward = targetState.depth() > initialState.depth()
            val enter = slideInHorizontally(
                animationSpec = tween(280, easing = TvFocus.SCROLL_EASING)
            ) { full -> if (forward) full / 9 else -full / 9 } + fadeIn(tween(200))
            val exit = slideOutHorizontally(
                animationSpec = tween(280, easing = TvFocus.SCROLL_EASING)
            ) { full -> if (forward) -full / 16 else full / 16 } + fadeOut(tween(160))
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
            onMusicClick = { route = Route.Music },
            onFavoritesClick = { route = Route.Favorites },
            onHistoryClick = { route = Route.History },
            onSettingsClick = { route = Route.Settings },
            listState = homeListState,
            activeTab = homeTab,
            onActiveTabChange = { homeTab = it },
            focusTargetId = focusMemory.snapshot(),
            onFocusChanged = { focusMemory.currentId = it },
            onExitApp = { (context as? android.app.Activity)?.finish() },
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
            loading = liveLoading,
            initialChannelId = store.liveLastChannelId,
            onChannelSelected = { item -> store.liveLastChannelId = item.id },
            onBack = { route = Route.Home },
            modifier = Modifier,
        )

        Route.Music -> MusicScreen(
            repository = musicRepository,
            store = store,
            onBack = { route = Route.Home },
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
            // 内置预设源（宝盒直播等）排在自定义源前面，不可删除
            sources = sources, liveSources = AppConfig.PRESET_LIVE_SOURCES + liveSources, m3uUrl = m3uUrl,
            liveChannelCount = channels.size,
            liveSource = liveSource,
            liveUpdatedAt = liveUpdatedAt,
            liveRefreshing = liveRefreshing,
            liveMessage = liveMessage,
            onLiveMessageShown = { liveMessage = null },
            onRefreshLive = {
                if (!liveRefreshing) {
                    liveRefreshing = true
                    appScope.launch {
                        val fresh = repository.refreshChannels(store.m3uUrl)
                        liveRefreshing = false
                        if (fresh != null) {
                            applyLive(fresh)
                            liveMessage = "频道列表已更新 · 共 ${fresh.channels.size} 个频道"
                        } else {
                            liveMessage = "刷新失败，请检查网络后重试"
                        }
                    }
                }
            },
            onAddSource = { name, api ->
                val site = SourceSite("custom_${System.currentTimeMillis()}", name, api)
                store.sources = store.sources + site
                sources = store.sources
            },
            onRemoveSource = { key ->
                store.sources = store.sources.filterNot { it.key == key }
                sources = store.sources
            },
            onM3uChange = { name, url ->
                val trimmed = url.trim()
                val displayName = name.trim().ifBlank { sourceNameOf(trimmed) }
                // 同地址已保存过就不再重复添加，直接切过去
                val existing = liveSources.firstOrNull { it.url == trimmed }
                if (existing == null) {
                    val entry = LiveSourceEntry(
                        id = "m3u_${System.currentTimeMillis()}",
                        name = displayName, url = trimmed,
                    )
                    val updated = liveSources + entry
                    store.liveSources = updated
                    liveSources = updated
                }
                switchLiveSource(trimmed, "已添加并切换到直播源 · $displayName")
            },
            onSelectLiveSource = { url -> switchLiveSource(url) },
            onRemoveLiveSource = { id ->
                if (id.startsWith("preset_")) return@SettingsScreen  // 内置预设源不可删除
                val removed = liveSources.firstOrNull { it.id == id }
                val updated = liveSources.filterNot { it.id == id }
                store.liveSources = updated
                liveSources = updated
                if (removed?.url == m3uUrl) switchLiveSource("") else liveMessage = "直播源已删除"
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
                liveMode = current.fromLive,
                liveChannels = if (current.fromLive) channels else emptyList(),
                onLiveChannelChanged = { item -> store.liveLastChannelId = item.id },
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
    Route.Search, Route.Live, Route.Music, Route.Favorites, Route.History, Route.Settings, Route.Recommend -> 1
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
