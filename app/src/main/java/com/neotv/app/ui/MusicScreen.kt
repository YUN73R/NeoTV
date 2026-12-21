package com.neotv.app.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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

private enum class MusicView { HOME, RESULTS, CHART, FAVORITES }
private val RANK_CARDS = listOf(27 to "新歌榜", 26 to "热歌榜")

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
    val manager = remember { PlayerManager(context) }
    DisposableEffect(Unit) { onDispose { manager.release() } }

    var view by remember { mutableStateOf(MusicView.HOME) }
    var keyword by remember { mutableStateOf(TextFieldValue("")) }
    var newSongs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var hotSongs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var songs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var chartTitle by remember { mutableStateOf("新歌榜") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var favoriteVersion by remember { mutableIntStateOf(0) }

    var playlist by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var playerVisible by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var exitConfirm by remember { mutableStateOf(false) }

    val firstItemRequester = remember { FocusRequester() }
    val inputRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        loading = true
        newSongs = repository.chart(27)
        hotSongs = repository.chart(26)
        loading = false
    }
    LaunchedEffect(keyword.text) {
        if (view != MusicView.RESULTS) return@LaunchedEffect
        val kw = keyword.text.trim()
        if (kw.isBlank()) { songs = emptyList(); return@LaunchedEffect }
        loading = true
        delay(420)
        songs = repository.search(kw)
        loading = false
    }
    LaunchedEffect(view) {
        when (view) {
            MusicView.CHART -> {
                loading = true
                songs = repository.chart(if (chartTitle == "热歌榜") 26 else 27)
                loading = false
            }
            MusicView.FAVORITES -> {
                favoriteVersion++
                songs = store.musicFavorites
            }
            else -> Unit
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
        focusManager.clearFocus()
        keyboard?.hide()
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
        // 背景装饰：右上主题色柔光，呼应旧项目的音乐背景图
        Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.splash_start),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.06f,
            modifier = Modifier.fillMaxSize(),
        )
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            // 顶部：搜索胶囊 + 收藏入口（旧项目这里是搜索 + 登录）
            Row(verticalAlignment = Alignment.CenterVertically) {
                var inputFocused by remember { mutableStateOf(false) }
                Row(
                    Modifier.weight(1f).height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(Surface.copy(alpha = 0.92f))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🔍", color = if (inputFocused) Accent else TextSecondary, fontSize = 15.sp)
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = keyword,
                        onValueChange = {
                            keyword = it
                            view = if (it.text.isBlank()) MusicView.HOME else MusicView.RESULTS
                        },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = OnSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(Accent),
                        modifier = Modifier.weight(1f)
                            .focusRequester(inputRequester)
                            .focusable()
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
                Spacer(Modifier.width(10.dp))
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = true,
                    onFocused = {},
                    onClick = {
                        view = if (view == MusicView.FAVORITES) MusicView.HOME else MusicView.FAVORITES
                    },
                    shape = NovaDimens.ShapeControl,
                    backgroundColor = if (view == MusicView.FAVORITES) Accent else SurfaceLight.copy(alpha = 0.92f),
                    focusedBackgroundColor = Accent,
                    modifier = Modifier.height(46.dp),
                ) { Text("♥ 收藏", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp)) }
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
                                Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = if (currentIndex >= 0) 76.dp else 12.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                item {
                                    MusicSectionTitle("新歌速递")
                                    Spacer(Modifier.height(10.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp),
                                    ) {
                                        itemsIndexed(newSongs.take(20)) { index, song ->
                                            MusicCoverCard(
                                                song = song,
                                                requester = if (index == 0) firstItemRequester else null,
                                                onClick = { playIn(newSongs, index) },
                                            )
                                        }
                                    }
                                }
                                item {
                                    MusicSectionTitle("排行榜")
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        RANK_CARDS.forEach { (topId, title) ->
                                            val list = if (topId == 27) newSongs else hotSongs
                                            MusicRankCard(
                                                title = title,
                                                songs = list,
                                                modifier = Modifier.weight(1f),
                                                onClick = { chartTitle = title; view = MusicView.CHART },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    MusicView.CHART, MusicView.RESULTS, MusicView.FAVORITES -> {
                        Column(Modifier.fillMaxSize()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FocusableItem(
                                    isFocusTarget = false,
                                    leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = false,
                                    onFocused = {},
                                    onClick = {
                                        view = MusicView.HOME
                                        if (view == MusicView.RESULTS) keyword = TextFieldValue("")
                                    },
                                    shape = NovaDimens.ShapeControl,
                                    backgroundColor = Color.White.copy(alpha = 0.08f),
                                    focusedBackgroundColor = Accent,
                                    modifier = Modifier.height(34.dp),
                                ) { Text("‹ 返回音乐首页", color = Color.White, fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp)) }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    when (view) {
                                        MusicView.CHART -> chartTitle
                                        MusicView.FAVORITES -> "我的收藏"
                                        else -> "“${keyword.text}”的搜索结果"
                                    },
                                    color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            if (loading) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("正在加载…", color = TextSecondary, fontSize = 13.sp)
                                }
                            } else if (songs.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (view == MusicView.FAVORITES) "还没有收藏的歌曲，播放时点收藏即可加入" else "没有找到歌曲",
                                        color = TextSecondary, fontSize = 13.5.sp)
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
                                            isFavorite = store.isMusicFavorite(item.id),
                                            onPlay = { playIn(songs, index) },
                                            onFavorite = { store.toggleMusicFavorite(item); favoriteVersion++ },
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
                        .height(62.dp).fillMaxWidth(0.86f)
                        .clip(NovaDimens.ShapeAction).background(SurfaceLight.copy(alpha = 0.96f)),
                ) {
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(0.2f).fillMaxHeight().background(Accent))
                    }
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(current.coverUrl).crossfade(false).build(),
                            contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(current.title, color = OnSurface, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(current.artist, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
                        }
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = true,
                            onFocused = {}, onClick = { manager.togglePlayPause() },
                            shape = NovaDimens.ShapeControl,
                            backgroundColor = Accent.copy(alpha = 0.22f), focusedBackgroundColor = Accent,
                            modifier = Modifier.width(62.dp).height(34.dp),
                        ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (manager.isPlaying) "暂停" else "播放", color = Color.White, fontSize = 12.sp) } }
                        Spacer(Modifier.width(8.dp))
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = true,
                            onFocused = {}, onClick = { playerVisible = true },
                            shape = NovaDimens.ShapeControl,
                            backgroundColor = Accent.copy(alpha = 0.22f), focusedBackgroundColor = Accent,
                            modifier = Modifier.width(62.dp).height(34.dp),
                        ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("展开", color = Color.White, fontSize = 12.sp) } }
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
                    showQueue = showQueue, onToggleQueue = { showQueue = !showQueue },
                    onSelectTrack = { currentIndex = it; showQueue = false },
                    onNext = { move(1) }, onPrev = { move(-1) },
                    onBack = { handleBack() },
                    isFavorite = store.isMusicFavorite(track.id),
                    onToggleFavorite = { store.toggleMusicFavorite(track); favoriteVersion++ },
                )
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
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = true, rightBoundary = true,
        upBoundary = true, downBoundary = true,
        requester = requester,
        onFocused = {}, onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        backgroundColor = Color.Transparent,
        focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
        modifier = Modifier.width(128.dp),
    ) {
        Column {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(song.coverUrl).crossfade(false).build(),
                contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(112.dp)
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
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = true, rightBoundary = true,
        upBoundary = true, downBoundary = true,
        onFocused = {}, onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        backgroundColor = Surface.copy(alpha = 0.86f),
        focusedBackgroundColor = SurfaceLight,
        modifier = modifier.height(150.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(10.dp)) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(songs.firstOrNull()?.coverUrl).crossfade(false).build(),
                contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(104.dp).clip(RoundedCornerShape(8.dp)).background(SurfaceLight),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                songs.take(3).forEachIndexed { index, song ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", color = Accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(14.dp))
                        Text(song.title, color = OnSurface, fontSize = 11.5.sp, maxLines = 1,
                            modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(5.dp))
                }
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
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = true, rightBoundary = true,
        upBoundary = index == 0, downBoundary = false,
        requester = requester,
        onFocused = {},
        onClick = onPlay,
        onMenuKey = onFavorite,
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
            if (isFavorite) Text("♥", color = Accent, fontSize = 14.sp, modifier = Modifier.padding(end = 10.dp))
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
    showQueue: Boolean,
    onToggleQueue: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onBack: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
) {
    var source by remember { mutableStateOf<MusicPlaySource?>(null) }
    var lyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var resolving by remember { mutableStateOf(true) }
    val lyricListState = rememberLazyListState()
    // 唱片旋转：只在图层绘制阶段更新角度，不触发重组；暂停即停
    val discRotation = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        discRotation.stop()
        if (playing) {
            while (true) {
                discRotation.animateTo(360f, tween(9000))
                discRotation.snapTo(0f)
            }
        }
    }

    DisposableEffect(manager) {
        val raw = manager.addListener(object : PlayerListener {
            override fun onPlayStateChanged(isPlaying: Boolean) { playing = isPlaying }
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
    LaunchedEffect(currentLine) {
        if (currentLine >= 0 && lyrics.isNotEmpty()) {
            runCatching { lyricListState.animateScrollToItem(currentLine.coerceAtMost(lyrics.lastIndex)) }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // 背景：低透明度专辑封面 + 上下暗色渐变（不用实时模糊，TV 上开销大）
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(track.coverUrl).crossfade(false).build(),
            contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
            alpha = 0.22f,
        )
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.92f)))
        ))

        Column(Modifier.fillMaxSize().padding(24.dp)) {
            // 顶栏
            Row(verticalAlignment = Alignment.CenterVertically) {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = false,
                    onFocused = {}, onClick = onBack,
                    shape = NovaDimens.ShapeControl, backgroundColor = Color.White.copy(alpha = 0.10f),
                    focusedBackgroundColor = Accent,
                    modifier = Modifier.height(36.dp),
                ) { Text("‹ 返回音乐", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp)) }
                Spacer(Modifier.weight(1f))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = TextSecondary, fontSize = 12.sp)) { append("音源 ") }
                        withStyle(SpanStyle(color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)) {
                            append(when (source?.from) { "kwood" -> "无损站"; "qq" -> "QQ 音乐"; else -> "解析中…" })
                            source?.quality?.let { append(" · $it") }
                        }
                    },
                )
            }
            Spacer(Modifier.height(18.dp))

            Row(Modifier.weight(1f)) {
                // 左：封面与歌曲信息并排，避免竖排时在电视的有限高度里被裁掉
                Row(
                    Modifier.width(400.dp).fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 旧项目同款唱片：封面旋转 + 中心轴
                    Box(
                        Modifier.size(148.dp)
                            .graphicsLayer { rotationZ = discRotation.value }
                            .clip(CircleShape)
                            .background(SurfaceLight),
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current).data(track.coverUrl).crossfade(false).build(),
                            contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            Modifier.align(Alignment.Center).size(34.dp)
                                .clip(CircleShape).background(Background.copy(alpha = 0.92f)),
                        )
                        Box(
                            Modifier.align(Alignment.Center).size(10.dp)
                                .clip(CircleShape).background(Accent),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Spacer(Modifier.height(6.dp))
                        Text(track.artist, color = TextSecondary, fontSize = 13.sp, maxLines = 1)
                        if (track.album.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(track.album, color = TextSecondary.copy(alpha = 0.72f), fontSize = 11.5.sp, maxLines = 1)
                        }
                        Spacer(Modifier.height(12.dp))
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
                            onFocused = {}, onClick = onToggleFavorite,
                            shape = NovaDimens.ShapeControl,
                            backgroundColor = if (isFavorite) Accent.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.08f),
                            focusedBackgroundColor = Accent,
                            modifier = Modifier.height(34.dp),
                        ) { Text(if (isFavorite) "♥ 已收藏" else "♡ 收藏这首歌", color = Color.White, fontSize = 12.5.sp,
                            modifier = Modifier.padding(horizontal = 13.dp)) }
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

            // 进度
            Spacer(Modifier.height(12.dp))
            val ratio = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.14f))) {
                Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().background(
                    Brush.horizontalGradient(listOf(Accent, AccentEnd))
                ))
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime(positionMs), color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text(formatTime(durationMs), color = TextSecondary, fontSize = 11.sp)
            }
            Spacer(Modifier.height(12.dp))

            // 控制条
            Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayerButton("◀◀", "上一首", onPrev)
                Spacer(Modifier.width(18.dp))
                PlayerButton(if (playing) "❚❚" else "▶", "播放/暂停", { manager.togglePlayPause() }, primary = true)
                Spacer(Modifier.width(18.dp))
                PlayerButton("▶▶", "下一首", onNext)
                Spacer(Modifier.width(18.dp))
                PlayerButton("-10s", "后退10秒", { manager.seekBy(-10_000L) })
                Spacer(Modifier.width(18.dp))
                PlayerButton("+10s", "前进10秒", { manager.seekBy(10_000L) })
                Spacer(Modifier.weight(1f))
                PlayerButton("队列 ${queue.size}", "播放队列", onToggleQueue)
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
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(queue) { index, item ->
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = true,
                            upBoundary = index == 0, downBoundary = index == queue.lastIndex,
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
private fun PlayerButton(text: String, label: String, onClick: () -> Unit, primary: Boolean = false) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = false, rightBoundary = false, upBoundary = false, downBoundary = true,
        onFocused = {}, onClick = onClick,
        shape = if (primary) RoundedCornerShape(28.dp) else NovaDimens.ShapeControl,
        backgroundColor = if (primary) Accent else Color.White.copy(alpha = 0.10f),
        focusedBackgroundColor = Accent.copy(alpha = 0.78f),
        modifier = Modifier.height(if (primary) 48.dp else 40.dp),
    ) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp))
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}
