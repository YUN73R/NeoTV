package com.neotv.app.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.neotv.app.R
import com.neotv.app.data.AppStore
import com.neotv.app.data.MusicRepository
import com.neotv.app.model.LyricLine
import com.neotv.app.model.MusicPlaySource
import com.neotv.app.model.MusicTrack
import com.neotv.app.player.PlayerListener
import com.neotv.app.player.PlayerManager
import com.neotv.app.theme.Accent
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MusicView { HOME, SEARCH, CHART }
private val RANK_CARDS = listOf(62 to "飙升榜", 26 to "热歌榜")

/**
 * 音乐系统（布局参考旧项目）：
 * 首页 = 搜索入口 + 新歌速递横向海报 + 排行榜卡片；
 * 播放页 = 唱片封面 + 歌词 + 底部控制条；底部常驻迷你播放器。
 * 返回键：播放器→列表（暂停）→提示→再按退出音乐系统。
 */
@Composable
fun MusicScreen(
    repository: MusicRepository,
    store: AppStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // 播放状态必须是响应式 State：manager.isPlaying 只是瞬时 getter，
    // 点了播放/暂停不会触发重组，图标就永远不变。这里统一由监听器上报。
    var isPlaying by remember { mutableStateOf(false) }
    val manager = remember { PlayerManager(context) }
    DisposableEffect(manager) {
        // 顶层常驻监听：播放状态是响应式 State，迷你条图标点击后才会跟着变
        val raw = manager.addListener(object : PlayerListener {
            override fun onPlayStateChanged(playing: Boolean) { isPlaying = playing }
        })
        onDispose {
            manager.removeListener(raw)
            manager.release()
        }
    }

    var view by remember { mutableStateOf(MusicView.HOME) }
    var keyword by remember { mutableStateOf(TextFieldValue("")) }
    var newSongs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var hotSongs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var riseSongs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var songs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var chartTitle by remember { mutableStateOf("新歌榜") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var miniLyric by remember { mutableStateOf("") }

    var playlist by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var playerVisible by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var exitConfirm by remember { mutableStateOf(false) }

    val firstItemRequester = remember { FocusRequester() }
    val searchInputRequester = remember { FocusRequester() }
    val searchEntryRequester = remember { FocusRequester() }
    val queueButtonRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val homeListState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()
    val density = LocalDensity.current

    // 榜单卡片获焦时放大 4%，而系统的 bringIntoView 只按未放大的边界滚动，
    // 底边会被屏幕切掉一截；获焦后补滚一段，把放大后的卡片完整送进可视区。
    fun scrollRankIntoView() {
        uiScope.launch {
            delay(180) // 等系统 bringIntoView 先滚完，避免互相抢滚动
            val extra = with(density) { 36.dp.toPx() }
            val info = homeListState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: return@launch
            val overflow = last.offset + last.size + extra - info.viewportEndOffset
            if (overflow > 0f) homeListState.animateScrollBy(overflow)
        }
    }

    LaunchedEffect(Unit) {
        loading = true
        newSongs = repository.chart(27)
        riseSongs = repository.chart(62)
        hotSongs = repository.chart(26)
        loading = false
    }
    LaunchedEffect(keyword.text) {
        if (view != MusicView.SEARCH) return@LaunchedEffect
        val kw = keyword.text.trim()
        if (kw.isBlank()) { songs = emptyList(); return@LaunchedEffect }
        loading = true
        delay(420)
        songs = repository.search(kw)
        loading = false
    }
    LaunchedEffect(view) {
        if (view == MusicView.CHART) {
            loading = true
            songs = repository.chart(RANK_CARDS.firstOrNull { it.second == chartTitle }?.first ?: 27)
            loading = false
        }
    }
    // 进入搜索页时把焦点落到输入框
    LaunchedEffect(view) {
        if (view == MusicView.SEARCH) {
            delay(200)
            runCatching { searchInputRequester.requestFocus() }
        }
    }
    LaunchedEffect(message) {
        if (message != null) { delay(2600); message = null }
    }
    LaunchedEffect(exitConfirm) {
        if (exitConfirm) { delay(2000); exitConfirm = false }
    }

    fun playIn(list: List<MusicTrack>, index: Int) {
        if (index !in list.indices) return
        playlist = list
        currentIndex = index
        playerVisible = true
        showQueue = false
        exitConfirm = false
        keyboard?.hide()
        // 不 clearFocus：全屏播放器会用 playButtonRequester 主动落焦到播放按钮
    }

    fun move(delta: Int) {
        if (playlist.isEmpty()) return
        currentIndex = (currentIndex + delta + playlist.size) % playlist.size
    }

    fun handleBack() {
        when {
            showQueue -> showQueue = false
            playerVisible -> { playerVisible = false; manager.pause() }
            exitConfirm -> { manager.pause(); onBack() }
            else -> {
                exitConfirm = true
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }
    }
    BackHandler { handleBack() }

    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BackgroundTop, Background)))) {
        // 旧项目同款音乐背景图：铺满并压暗，让文字与卡片保持可读
        Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.music_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.62f,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            // 顶部搜索入口只在首页显示；搜索页/榜单页有自己的顶部栏
            if (view == MusicView.HOME) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FocusableItem(
                        isFocusTarget = false,
                        // 顶部唯一的焦点项：左右上拦住，下键放行到新歌列表
                        leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = false,
                        requester = searchEntryRequester,
                        onFocused = {},
                        onClick = {
                            keyword = TextFieldValue("")
                            songs = emptyList()
                            view = MusicView.SEARCH
                        },
                        shape = RoundedCornerShape(23.dp),
                        backgroundColor = Surface.copy(alpha = 0.92f),
                        focusedBackgroundColor = SurfaceLight,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                    ) { active ->
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = "搜索",
                                tint = if (active) Accent else TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("搜索歌曲、歌手", color = TextSecondary, fontSize = 13.5.sp)
                        }
                    }
                }
            }
            if (exitConfirm) {
                Spacer(Modifier.height(6.dp))
                Text("再按一次返回退出音乐", color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))

            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (view) {
                    MusicView.HOME -> {
                        if (loading && newSongs.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("正在加载曲库…", color = TextSecondary, fontSize = 14.sp)
                            }
                        } else {
                            LazyColumn(
                                state = homeListState,
                                modifier = Modifier.fillMaxSize(),
                                // 底部留足余量：排行榜是最后一项，获焦放大后要能完整滚进可视区
                                contentPadding = PaddingValues(bottom = if (currentIndex >= 0) 104.dp else 48.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                item {
                                    MusicSectionTitle("新歌速递")
                                    Spacer(Modifier.height(10.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp),
                                    ) {
                                        val rowSongs = newSongs.take(20)
                                        itemsIndexed(rowSongs) { index, song ->
                                            MusicCoverCard(
                                                song = song,
                                                requester = if (index == 0) firstItemRequester else null,
                                                index = index,
                                                total = rowSongs.size,
                                                onClick = { playIn(newSongs, index) },
                                            )
                                        }
                                    }
                                }
                                item {
                                    MusicSectionTitle("排行榜")
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        RANK_CARDS.forEachIndexed { cardIndex, (topId, title) ->
                                            val list = if (topId == 62) riseSongs else hotSongs
                                            MusicRankCard(
                                                title = title,
                                                songs = list,
                                                modifier = Modifier.weight(1f),
                                                index = cardIndex,
                                                total = RANK_CARDS.size,
                                                onFocused = { scrollRankIntoView() },
                                                onClick = { chartTitle = title; view = MusicView.CHART },
                                            )
                                        }
                                    }
                                    // 卡片获焦会放大 4%，bringIntoView 只按未放大的边界滚动，
                                    // 留出这段空间才能让放大后的卡片底边完整落在屏幕内
                                    Spacer(Modifier.height(30.dp))
                                }
                            }
                        }
                    }
                    MusicView.SEARCH -> {
                        MusicSearchView(
                            keyword = keyword,
                            onKeywordChange = { keyword = it },
                            loading = loading,
                            songs = songs,
                            inputRequester = searchInputRequester,
                            firstItemRequester = firstItemRequester,
                            onBack = { view = MusicView.HOME },
                            onPlay = { playIn(songs, it) },
                            playingId = if (currentIndex >= 0) playlist.getOrNull(currentIndex)?.id else null,
                        )
                    }
                    MusicView.CHART -> {
                        Column(Modifier.fillMaxSize()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FocusableItem(
                                    isFocusTarget = false,
                                    leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = false,
                                    onFocused = {}, onClick = { view = MusicView.HOME },
                                    shape = NovaDimens.ShapeControl,
                                    backgroundColor = Color.White.copy(alpha = 0.08f),
                                    focusedBackgroundColor = Accent,
                                    modifier = Modifier.height(28.dp),
                                ) { Text("‹ 返回音乐首页", color = Color.White, fontSize = 11.5.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp)) }
                                Spacer(Modifier.width(12.dp))
                                Text(chartTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(12.dp))
                            if (songs.isNotEmpty()) {
                                Text("每日更新 · ${songs.size} 首歌曲上榜", color = TextSecondary, fontSize = 12.sp)
                                Spacer(Modifier.height(3.dp))
                                Text("QQ音乐榜单 · 前 ${songs.size} 首", color = TextSecondary.copy(alpha = 0.78f), fontSize = 11.5.sp)
                                Spacer(Modifier.height(10.dp))
                                FocusableItem(
                                    isFocusTarget = false,
                                    leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
                                    onFocused = {}, onClick = { playIn(songs, 0) },
                                    shape = RoundedCornerShape(18.dp),
                                    backgroundColor = Accent,
                                    focusedBackgroundColor = Accent.copy(alpha = 0.82f),
                                    modifier = Modifier.height(36.dp),
                                ) { Text("▶ 播放全部", color = Color.White, fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp)) }
                                Spacer(Modifier.height(12.dp))
                            }
                            if (loading) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("正在加载…", color = TextSecondary, fontSize = 13.sp)
                                }
                            } else if (songs.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("没有找到歌曲", color = TextSecondary, fontSize = 13.5.sp)
                                }
                            } else {
                                val listState = rememberLazyListState()
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = if (currentIndex >= 0) 76.dp else 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    itemsIndexed(songs, key = { _, item -> "${view}_${item.id}" }) { index, item ->
                                        MusicSongRow(
                                            song = item, index = index,
                                            requester = if (index == 0) firstItemRequester else null,
                                            playing = currentIndex >= 0 && playlist.getOrNull(currentIndex)?.id == item.id,
                                            onPlay = { playIn(songs, index) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                message?.let { msg ->
                    Text(msg, color = Accent, fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
                }
            }
        }

        if (currentIndex >= 0 && !playerVisible) {
            val current = playlist.getOrNull(currentIndex)
            if (current != null) {
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                        .height(52.dp).fillMaxWidth(0.86f)
                        .clip(NovaDimens.ShapeAction).background(SurfaceLight.copy(alpha = 0.96f)),
                ) {
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(0.2f).fillMaxHeight().background(Accent))
                    }
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 封面+歌名+歌词是一个可聚焦热区：按 OK 进全屏（旧项目同款）
                        // index 0 / total 5，右边四个控制按钮 1..4，整条连成焦点链
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = false,
                            upBoundary = false, downBoundary = true,
                            onFocused = {}, onClick = { playerVisible = true },
                            shape = NovaDimens.ShapeControl,
                            backgroundColor = Color.Transparent,
                            focusedBackgroundColor = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(current.coverUrl).crossfade(false).build(),
                                    contentDescription = null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(6.dp)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.width(130.dp)) {
                                    Text(current.title, color = OnSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(current.artist, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
                                }
                                Text(
                                    miniLyric.ifBlank { "${current.title} - ${current.artist}" },
                                    color = TextSecondary, fontSize = 12.sp, maxLines = 1,
                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        MiniIconButton(R.drawable.ic_skip_back, "上一首", index = 1, total = 5,
                            upBoundary = false, downBoundary = true) { move(-1) }
                        Spacer(Modifier.width(4.dp))
                        MiniIconButton(
                            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                            if (isPlaying) "暂停" else "播放",
                            index = 2, total = 5, primary = true,
                            upBoundary = false, downBoundary = true,
                        ) { manager.togglePlayPause() }
                        Spacer(Modifier.width(4.dp))
                        MiniIconButton(R.drawable.ic_skip_forward, "下一首", index = 3, total = 5,
                            upBoundary = false, downBoundary = true) { move(1) }
                        Spacer(Modifier.width(4.dp))
                        MiniIconButton(R.drawable.ic_chevron_up, "展开播放器", index = 4, total = 5,
                            upBoundary = false, downBoundary = true) { playerVisible = true }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = playerVisible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            val track = playlist.getOrNull(currentIndex)
            if (track != null) {
                MusicPlayerView(
                    manager = manager, repository = repository, track = track,
                    queue = playlist, currentIndex = currentIndex,
                    isPlaying = isPlaying,
                    showQueue = showQueue, onToggleQueue = { showQueue = !showQueue },
                    onSelectTrack = { currentIndex = it; showQueue = false },
                    onNext = { move(1) }, onPrev = { move(-1) },
                    onBack = { handleBack() },
                    onLyricChanged = { miniLyric = it },
                    queueButtonRequester = queueButtonRequester,
                )
            }
        }
    }
}

/** 独立搜索页：顶部输入框 + 结果列表（旧项目 Search 页面同款） */
@Composable
private fun MusicSearchView(
    keyword: TextFieldValue,
    onKeywordChange: (TextFieldValue) -> Unit,
    loading: Boolean,
    songs: List<MusicTrack>,
    inputRequester: FocusRequester,
    firstItemRequester: FocusRequester,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    playingId: String?,
) {
    var inputFocused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FocusableItem(
                isFocusTarget = false,
                leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = false,
                onFocused = {}, onClick = onBack,
                shape = NovaDimens.ShapeControl,
                backgroundColor = Color.White.copy(alpha = 0.08f),
                focusedBackgroundColor = Accent,
                modifier = Modifier.height(32.dp),
            ) { Text("‹ 返回", color = Color.White, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp)) }
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.weight(1f).height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (inputFocused) SurfaceLight else Surface.copy(alpha = 0.92f))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painter = painterResource(R.drawable.ic_search), contentDescription = "搜索",
                    tint = if (inputFocused) Accent else TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = keyword,
                    onValueChange = onKeywordChange,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = OnSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(Accent),
                    modifier = Modifier.weight(1f)
                        .focusRequester(inputRequester).focusable()
                        .onFocusChanged { inputFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
                                songs.isNotEmpty()
                            ) {
                                keyboard?.hide()
                                runCatching { firstItemRequester.requestFocus() }
                                true
                            } else false
                        },
                    decorationBox = { inner ->
                        if (keyword.text.isEmpty()) Text("搜索歌曲、歌手", color = TextSecondary, fontSize = 13.5.sp)
                        inner()
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("搜索中…", color = TextSecondary, fontSize = 13.sp)
            }
            keyword.text.isBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("输入歌曲名或歌手名开始搜索", color = TextSecondary, fontSize = 14.sp)
            }
            songs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有找到相关结果", color = TextSecondary, fontSize = 14.sp)
            }
            else -> {
                Text("共找到 ${songs.size} 首相关歌曲", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(songs) { index, item ->
                        MusicSongRow(
                            song = item, index = index,
                            requester = if (index == 0) firstItemRequester else null,
                            playing = playingId == item.id,
                            onPlay = { onPlay(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicSectionTitle(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
        Spacer(Modifier.width(8.dp))
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MusicCoverCard(
    song: MusicTrack,
    requester: FocusRequester?,
    index: Int,
    total: Int,
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        // 只有行首/行尾才拦左右，中间项要能横向滑动；上下都要能离开这一行
        leftBoundary = index == 0, rightBoundary = index == total - 1,
        upBoundary = false, downBoundary = false,
        requester = requester,
        onFocused = {}, onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        backgroundColor = Color.Transparent,
        focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
        modifier = Modifier.width(180.dp),
    ) {
        // 内边距：避免文字紧贴焦点框圆角，获焦放大时被 clip 切掉
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(song.coverUrl).crossfade(false).build(),
                contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(160.dp)
                    .clip(RoundedCornerShape(10.dp)).background(SurfaceLight),
            )
            Spacer(Modifier.height(6.dp))
            Text(song.title, color = Color.White, fontSize = 13.sp, maxLines = 1)
            Text(song.artist, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MusicRankCard(
    title: String,
    songs: List<MusicTrack>,
    modifier: Modifier = Modifier,
    index: Int,
    total: Int,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = index == 0, rightBoundary = index == total - 1,
        upBoundary = false, downBoundary = true,
        onFocused = onFocused, onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        backgroundColor = Surface.copy(alpha = 0.86f),
        focusedBackgroundColor = SurfaceLight,
        modifier = modifier.height(164.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("每日更新 · ${songs.size} 首", color = TextSecondary, fontSize = 11.5.sp)
            Spacer(Modifier.height(10.dp))
            songs.take(3).forEachIndexed { index, song ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(18.dp))
                    Text(song.title, color = OnSurface, fontSize = 12.5.sp, maxLines = 1,
                        modifier = Modifier.weight(1f))
                    Text(song.artist, color = TextSecondary, fontSize = 11.sp, maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp))
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun MusicSongRow(
    song: MusicTrack,
    index: Int,
    requester: FocusRequester?,
    playing: Boolean,
    onPlay: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = true, rightBoundary = true,
        upBoundary = index == 0, downBoundary = false,
        requester = requester,
        onFocused = {},
        onClick = onPlay,
        shape = NovaDimens.ShapeControl,
        backgroundColor = if (playing) Accent.copy(alpha = 0.14f) else Surface.copy(alpha = 0.72f),
        focusedBackgroundColor = SurfaceLight,
        modifier = Modifier.fillMaxWidth().height(58.dp),
    ) { active ->
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (song.rank > 0) song.rank.toString().padStart(2, '0') else (index + 1).toString().padStart(2, '0'),
                color = if (playing || active) Color.White else Accent,
                fontSize = 14.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.width(36.dp),
            )
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(song.coverUrl).crossfade(false).build(),
                contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(6.dp)).background(SurfaceLight),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = if (playing || active) Color.White else OnSurface,
                    fontSize = 15.sp, fontWeight = if (playing) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                Text(listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                    color = TextSecondary, fontSize = 12.sp, maxLines = 1)
            }
            Text(song.durationText, color = TextSecondary, fontSize = 12.sp)
        }
    }
}

/** 全屏播放器：封面 + 歌词 + 控制条 + 播放队列 */
@Composable
private fun MusicPlayerView(
    manager: PlayerManager,
    repository: MusicRepository,
    track: MusicTrack,
    queue: List<MusicTrack>,
    currentIndex: Int,
    isPlaying: Boolean,
    showQueue: Boolean,
    onToggleQueue: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onBack: () -> Unit,
    onLyricChanged: (String) -> Unit,
    queueButtonRequester: FocusRequester,
) {
    var source by remember { mutableStateOf<MusicPlaySource?>(null) }
    var lyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var resolving by remember { mutableStateOf(true) }
    val lyricListState = rememberLazyListState()
    // 进入全屏播放器时焦点落到播放/暂停按钮，避免一进来没有任何焦点
    val playButtonRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(220) // 等 AnimatedVisibility 的进入动画和布局完成再请求，否则会丢
        runCatching { playButtonRequester.requestFocus() }
    }

    // 播放队列焦点：打开时落焦到当前歌曲，关闭后焦点回到队列按钮
    val queueListState = rememberLazyListState()
    val currentSongRequester = remember { FocusRequester() }
    var queueWasShown by remember { mutableStateOf(false) }
    LaunchedEffect(showQueue) {
        if (showQueue) {
            queueWasShown = true
            delay(220) // 等 AnimatedVisibility 进入动画完成
            // 先把当前歌曲滚到可见，再逐帧重试落焦（LazyColumn 项要组合出来才能聚焦）
            runCatching { queueListState.scrollToItem(currentIndex.coerceAtLeast(0)) }
            repeat(12) {
                delay(40)
                if (runCatching { currentSongRequester.requestFocus() }.isSuccess) return@repeat
            }
        } else if (queueWasShown) {
            // 从打开状态关闭：把焦点交回队列按钮，避免留下无焦点状态
            queueWasShown = false
            delay(180) // 等退出动画完成
            runCatching { queueButtonRequester.requestFocus() }
        }
    }
    // 唱片匀速旋转：与旧项目一致用 LinearEasing、20 秒一圈，暂停时从当前角度停住，
    // 恢复时接着转。只在图层绘制阶段更新角度，不触发重组。
    // 关键：每圈是「当前角度 + 360」而不是回到 0 再 snap，否则每圈末会有一帧回跳。
    val discRotation = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                val start = discRotation.value
                discRotation.animateTo(start + 360f, tween(20000, easing = LinearEasing))
            }
        } else {
            discRotation.stop()
        }
    }

    DisposableEffect(manager) {
        val raw = manager.addListener(object : PlayerListener {
            override fun onBufferingChanged(buffering: Boolean) { resolving = false }
            override fun onPlaybackEnded() { onNext() }
            override fun onError(message: String) { error = "播放失败：$message" }
        })
        onDispose { manager.removeListener(raw) }
    }

    LaunchedEffect(track.id) {
        source = null
        resolving = true
        error = null
        lyrics = repository.lyrics(track)
        val resolved = repository.resolve(track)
        if (resolved == null) {
            error = "未能获取播放地址，请稍后重试"
            resolving = false
            return@LaunchedEffect
        }
        source = resolved
        manager.play(resolved.url)
        positionMs = 0L
    }
    LaunchedEffect(Unit) {
        while (true) {
            positionMs = manager.currentPositionMs
            durationMs = manager.durationMs
            delay(400)
        }
    }

    val currentLine = remember(lyrics, positionMs) {
        var idx = -1
        for (i in lyrics.indices) if (lyrics[i].timeMs <= positionMs) idx = i else break
        idx
    }
    LaunchedEffect(currentLine, lyrics) {
        val text = if (currentLine >= 0 && currentLine < lyrics.size) lyrics[currentLine].text else ""
        onLyricChanged(text)
        if (currentLine >= 0 && lyrics.isNotEmpty()) {
            runCatching { lyricListState.animateScrollToItem(currentLine.coerceAtMost(lyrics.lastIndex)) }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // 背景：旧项目同款宇宙图 + 当前封面低透明度叠加，不用实时模糊
        Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.music_background),
            contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(), alpha = 0.38f,
        )
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(track.coverUrl).crossfade(false).build(),
            contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.18f,
        )
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.92f)))
        ))

        Column(Modifier.fillMaxSize().padding(24.dp)) {
            // 顶栏：左侧收起，中间标题/歌手（旧项目同款）
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiniIconButton(R.drawable.ic_chevron_down, "收起播放器", index = 0, total = 1, upBoundary = true, downBoundary = false) { onBack() }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(track.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (source?.from) { "kwood" -> "无损"; "qq" -> "QQ音乐"; else -> "解析中" },
                            color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Accent)
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                    Text(track.artist, color = TextSecondary, fontSize = 11.5.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(formatTime(positionMs), color = TextSecondary, fontSize = 11.sp)
            }
            Spacer(Modifier.height(18.dp))

            Row(Modifier.weight(1f)) {
                // 左：旧项目同款唱片（专辑名在上方，外圈深色唱片环）
                Column(
                    Modifier.width(280.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(track.album.ifBlank { "单曲" }, color = TextSecondary, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(12.dp))
                    // 唱片：照旧项目 DiscView —— 整个圆盘（外圈+封面+中心孔）作为一个
                    // 固定正方形整体旋转，clip(CircleShape) 作用在正方形上才是正圆。
                    // 之前封面用 fillMaxSize 又叠加 clip + graphicsLayer，旋转时裁剪
                    // 边界跟着变形，所以看起来是椭圆。所有尺寸用绝对值，避免被拉伸。
                    Box(
                        Modifier.size(180.dp).clip(CircleShape)
                            .background(Color(0xFF1A1A1A)),
                    ) {
                        Box(
                            Modifier.fillMaxSize()
                                .graphicsLayer { rotationZ = discRotation.value },
                        ) {
                            Box(
                                Modifier.align(Alignment.Center).size(160.dp)
                                    .clip(CircleShape).background(SurfaceLight),
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current).data(track.coverUrl).crossfade(false).build(),
                                    contentDescription = null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(
                                Modifier.align(Alignment.Center).size(36.dp)
                                    .clip(CircleShape).background(Color(0xFF1B1B1B)),
                            )
                            Box(
                                Modifier.align(Alignment.Center).size(10.dp)
                                    .clip(CircleShape).background(Color(0xFF3A3A3A)),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(28.dp))

                // 右：歌词
                Box(Modifier.fillMaxHeight().weight(1f)) {
                    if (lyrics.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("暂无歌词", color = TextSecondary, fontSize = 16.sp)
                        }
                    } else {
                        LazyColumn(
                            state = lyricListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(lyrics) { index, line ->
                                val activeLine = index == currentLine
                                Text(
                                    line.text,
                                    color = if (activeLine) Color.White else TextSecondary.copy(alpha = 0.66f),
                                    fontSize = if (activeLine) 20.sp else 15.sp,
                                    fontWeight = if (activeLine) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    if (resolving || error != null) {
                        Text(
                            error ?: "正在解析播放地址…",
                            color = if (error != null) Color(0xFFFF6B6B) else Accent,
                            fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
            }

            // 底部控制条：旧项目同款「上一首/播放/下一首 + 进度 + 队列/收起」
            Spacer(Modifier.height(10.dp))
            val ratio = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                // 控制条纵向：上键回到收藏/唱片区，下键到底了拦住
                MiniIconButton(R.drawable.ic_skip_back, "上一首", index = 0, total = 6,
                    upBoundary = false, downBoundary = true) { onPrev() }
                Spacer(Modifier.width(6.dp))
                MiniIconButton(
                    if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                    if (isPlaying) "暂停" else "播放",
                    index = 1, total = 6, primary = true,
                    upBoundary = false, downBoundary = true,
                    requester = playButtonRequester,
                ) { manager.togglePlayPause() }
                Spacer(Modifier.width(6.dp))
                MiniIconButton(R.drawable.ic_skip_forward, "下一首", index = 2, total = 6,
                    upBoundary = false, downBoundary = true) { onNext() }
                Spacer(Modifier.width(14.dp))
                Text(formatTime(positionMs), color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
                // 进度条可聚焦：左右键要放行、让焦点能走到队列/收起，
                // 所以 seek 改到确定键（+10 秒）和菜单键（-10 秒），不能被左右回调吞掉
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = false, rightBoundary = false,
                    upBoundary = false, downBoundary = true,
                    onFocused = {}, onClick = { manager.seekBy(10_000L) },
                    onMenuKey = { manager.seekBy(-10_000L) },
                    shape = RoundedCornerShape(6.dp),
                    backgroundColor = Color.Transparent,
                    focusedBackgroundColor = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.weight(1f).height(18.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).align(Alignment.CenterVertically)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.16f))) {
                        Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().background(Accent))
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(formatTime(durationMs), color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.width(12.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_music_note),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                MiniIconButton(R.drawable.ic_queue_list, "播放队列", index = 4, total = 6,
                    upBoundary = false, downBoundary = true,
                    requester = queueButtonRequester) { onToggleQueue() }
                Spacer(Modifier.width(6.dp))
                MiniIconButton(R.drawable.ic_chevron_down, "收起播放器", index = 5, total = 6,
                    upBoundary = false, downBoundary = true) { onBack() }
            }
        }

        AnimatedVisibility(
            visible = showQueue,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Column(
                Modifier.fillMaxHeight().fillMaxWidth(0.34f)
                    .background(Color.Black.copy(alpha = 0.94f))
                    .padding(14.dp),
            ) {
                Text("播放队列", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = queueListState,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(queue) { index, item ->
                        FocusableItem(
                            isFocusTarget = false,
                            // 四向陷焦：队列是浮层，焦点只能在列表内上下移动
                            leftBoundary = true, rightBoundary = true,
                            upBoundary = index == 0, downBoundary = index == queue.lastIndex,
                            requester = if (index == currentIndex) currentSongRequester else null,
                            onFocused = {}, onClick = { onSelectTrack(index) },
                            shape = NovaDimens.ShapeControl,
                            backgroundColor = if (index == currentIndex) Accent.copy(alpha = 0.24f) else Color.Transparent,
                            focusedBackgroundColor = SurfaceLight,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) { active ->
                            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                verticalArrangement = Arrangement.Center) {
                                Text(item.title, color = if (active || index == currentIndex) Color.White else OnSurface,
                                    fontSize = 13.5.sp, maxLines = 1)
                                Text(item.artist, color = TextSecondary, fontSize = 11.5.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniIconButton(
    iconRes: Int,
    contentDescription: String,
    index: Int,
    total: Int,
    primary: Boolean = false,
    upBoundary: Boolean = false,
    downBoundary: Boolean = true,
    requester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        // 控制条一行五个按钮：只有首尾拦左右，中间必须能横向移动；下键无内容可去
        leftBoundary = index == 0, rightBoundary = index == total - 1,
        upBoundary = upBoundary, downBoundary = downBoundary,
        requester = requester,
        onFocused = {}, onClick = onClick,
        shape = CircleShape,
        backgroundColor = if (primary) Accent else Color.White.copy(alpha = 0.08f),
        focusedBackgroundColor = Accent,
        modifier = Modifier.size(30.dp),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(if (primary) 16.dp else 15.dp),
            )
        }
    }
}

@Composable
private fun PlayerButton(text: String, label: String, onClick: () -> Unit, primary: Boolean = false) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = false, rightBoundary = false, upBoundary = false, downBoundary = true,
        onFocused = {}, onClick = onClick,
        shape = if (primary) RoundedCornerShape(28.dp) else NovaDimens.ShapeControl,
        backgroundColor = if (primary) Accent else Color.White.copy(alpha = 0.10f),
        focusedBackgroundColor = Accent.copy(alpha = 0.78f),
        modifier = Modifier.height(if (primary) 42.dp else 34.dp),
    ) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp))
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}
