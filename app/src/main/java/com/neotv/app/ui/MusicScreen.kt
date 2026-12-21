package com.neotv.app.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MUSIC_TABS = listOf("搜索", "新歌榜", "热歌榜", "我的收藏")

/**
 * 音乐系统：QQ 音乐搜索/榜单 + 播放器。
 * 返回键优先级：播放队列 → 播放器（收起，继续播放）→ 提示后再次返回退出音乐系统。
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

    var tab by remember { mutableStateOf(MUSIC_TABS[0]) }
    var keyword by remember { mutableStateOf(TextFieldValue("")) }
    var songs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var favoriteVersion by remember { mutableIntStateOf(0) }

    var playlist by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var playerVisible by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var exitConfirm by remember { mutableStateOf(false) }

    val inputRequester = remember { FocusRequester() }
    val firstResultRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    suspend fun loadSongs() {
        loading = true
        message = null
        songs = when (tab) {
            "新歌榜" -> repository.chart(27)
            "热歌榜" -> repository.chart(26)
            "我的收藏" -> store.musicFavorites
            else -> if (keyword.text.isBlank()) emptyList() else repository.search(keyword.text.trim())
        }
        loading = false
        if (songs.isEmpty() && tab != "搜索" && tab != "我的收藏") message = "暂时没有加载到歌曲，请检查网络"
    }

    LaunchedEffect(tab) {
        if (tab != "搜索") loadSongs()
    }
    LaunchedEffect(keyword.text) {
        if (tab != "搜索") return@LaunchedEffect
        val kw = keyword.text.trim()
        if (kw.isBlank()) { songs = emptyList(); return@LaunchedEffect }
        delay(420)
        loadSongs()
    }
    LaunchedEffect(message) {
        if (message != null) { delay(2600); message = null }
    }
    LaunchedEffect(exitConfirm) {
        if (exitConfirm) { delay(2000); exitConfirm = false }
    }

    fun playAt(index: Int) {
        if (index !in songs.indices) return
        playlist = songs
        currentIndex = index
        playerVisible = true
        showQueue = false
        exitConfirm = false
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun move(delta: Int) {
        if (playlist.isEmpty()) return
        val next = (currentIndex + delta + playlist.size) % playlist.size
        currentIndex = next
    }

    fun exitMusic() {
        manager.pause()
        onBack()
    }

    fun handleBack() {
        when {
            showQueue -> showQueue = false
            playerVisible -> {
                playerVisible = false
                manager.pause()
            }
            exitConfirm -> exitMusic()
            else -> {
                exitConfirm = true
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }
    }
    BackHandler { handleBack() }

    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BackgroundTop, Background)))) {
        Column(Modifier.fillMaxSize().padding(start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 16.dp)) {
            // 标题 + 返回提示
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                Spacer(Modifier.width(9.dp))
                Text("音乐", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text("QQ 音乐曲库 · VIP 歌曲自动匹配无损源", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                if (exitConfirm) Text("再按一次返回退出音乐", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))

            // 分类胶囊
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MUSIC_TABS.forEachIndexed { index, title ->
                    FocusableItem(
                        isFocusTarget = index == 0,
                        leftBoundary = index == 0, rightBoundary = index == MUSIC_TABS.lastIndex,
                        upBoundary = true, downBoundary = false,
                        onFocused = {},
                        onClick = {
                            tab = title
                            if (title == "我的收藏") favoriteVersion++
                        },
                        shape = NovaDimens.ShapeControl,
                        backgroundColor = if (tab == title) Accent else SurfaceLight.copy(alpha = 0.92f),
                        focusedBackgroundColor = if (tab == title) Accent else Accent.copy(alpha = 0.72f),
                        modifier = Modifier.height(NovaDimens.HeaderControlHeight),
                    ) { active ->
                        Text(
                            title,
                            color = if (active || tab == title) Color.White else TextSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = if (tab == title) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            if (tab == "搜索") {
                var inputFocused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(52.dp)
                        .clip(NovaDimens.ShapeAction).background(Surface)
                        .then(
                            if (inputFocused) Modifier.background(Accent.copy(alpha = 0.08f)) else Modifier
                        ),
                ) {
                    Spacer(Modifier.width(16.dp))
                    Text("🔍", color = if (inputFocused) Accent else TextSecondary, fontSize = 16.sp)
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = OnSurface, fontSize = 15.sp,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
                        modifier = Modifier.weight(1f)
                            .focusRequester(inputRequester)
                            .focusable()
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                                    if (songs.isNotEmpty()) {
                                        keyboard?.hide()
                                        runCatching { firstResultRequester.requestFocus() }
                                        true
                                    } else false
                                } else false
                            }
                            .onFocusChanged { inputFocused = it.isFocused },
                        decorationBox = { inner ->
                            if (keyword.text.isEmpty()) {
                                Text("输入歌名或歌手，自动搜索", color = TextSecondary, fontSize = 14.sp)
                            }
                            inner()
                        },
                    )
                    Spacer(Modifier.width(16.dp))
                }
                Spacer(Modifier.height(12.dp))
            }

            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("正在加载…", color = TextSecondary, fontSize = 14.sp)
                    }
                } else if (songs.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (tab == "搜索") "输入关键词开始搜索歌曲" else if (tab == "我的收藏") "还没有收藏的歌曲，播放时点收藏即可加入" else "暂无歌曲",
                            color = TextSecondary, fontSize = 14.sp,
                        )
                    }
                } else {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentIndex >= 0) 76.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(songs, key = { _, item -> "${tab}_${item.id}" }) { index, item ->
                            val req = if (index == 0) firstResultRequester else null
                            MusicSongRow(
                                song = item,
                                index = index,
                                requester = req,
                                playing = currentIndex >= 0 && playlist.getOrNull(currentIndex)?.id == item.id,
                                onPlay = { playAt(index) },
                                onFavorite = { store.toggleMusicFavorite(item); favoriteVersion++ },
                                isFavorite = remember(item.id, favoriteVersion) { store.isMusicFavorite(item.id) },
                            )
                        }
                    }
                }
                message?.let { msg ->
                    Text(
                        msg, color = Accent, fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    )
                }
            }
        }

        // 播放器收起后的迷你条：继续播放 / 一键展开
        if (currentIndex >= 0 && !playerVisible) {
            val current = playlist.getOrNull(currentIndex) ?: songs.firstOrNull()
            if (current != null) {
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                        .height(56.dp).fillMaxWidth(0.86f)
                        .clip(NovaDimens.ShapeAction).background(SurfaceLight.copy(alpha = 0.96f))
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(current.title, color = OnSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1)
                    Text(current.artist, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(end = 16.dp))
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = true,
                        onFocused = {}, onClick = { manager.togglePlayPause() },
                        shape = NovaDimens.ShapeControl, backgroundColor = Accent.copy(alpha = 0.22f),
                        focusedBackgroundColor = Accent,
                        modifier = Modifier.width(72.dp).height(36.dp),
                    ) { active ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (manager.isPlaying) "暂停" else "播放", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    FocusableItem(
                        isFocusTarget = false,
                        leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = true,
                        onFocused = {}, onClick = { playerVisible = true },
                        shape = NovaDimens.ShapeControl, backgroundColor = Accent.copy(alpha = 0.22f),
                        focusedBackgroundColor = Accent,
                        modifier = Modifier.width(72.dp).height(36.dp),
                    ) { active ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("展开", color = Color.White, fontSize = 12.sp)
                        }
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
                    manager = manager,
                    repository = repository,
                    track = track,
                    queue = playlist,
                    currentIndex = currentIndex,
                    showQueue = showQueue,
                    onToggleQueue = { showQueue = !showQueue },
                    onSelectTrack = { currentIndex = it; showQueue = false },
                    onNext = { move(1) },
                    onPrev = { move(-1) },
                    onBack = { handleBack() },
                    isFavorite = store.isMusicFavorite(track.id),
                    onToggleFavorite = { store.toggleMusicFavorite(track); favoriteVersion++ },
                )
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
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(track.coverUrl).crossfade(false).build(),
                        contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(148.dp).clip(RoundedCornerShape(14.dp))
                            .background(SurfaceLight),
                    )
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
