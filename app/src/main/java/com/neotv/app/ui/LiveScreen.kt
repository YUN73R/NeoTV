package com.neotv.app.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.neotv.app.data.LiveRepository
import com.neotv.app.model.MediaItem
import com.neotv.app.player.PlayerListener
import com.neotv.app.player.PlayerManager
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.TextSecondary
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 电视直播页（仿旧项目 LivePage）：
 * - 进入即全屏播放上次观看的频道（默认第一个频道）；
 * - 全屏状态下：上下键直接换台（防抖 220ms），确认键呼出频道面板，返回键需 2 秒内连按两次才退出；
 * - 频道面板：左侧分类、右侧频道列表、底部「当前频道」信息条；选频道确认即切台且面板保持打开（按返回键关闭）；
 * - 面板打开时返回键只关闭面板；主地址失败自动切备用地址，全部失败提示无法播放。
 */
@Composable
fun LiveScreen(
    channels: List<MediaItem>,
    loading: Boolean,
    initialChannelId: String,
    onChannelSelected: (MediaItem) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (channels.isEmpty()) {
        BackHandler { onBack() }
        Box(
            modifier = modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(BackgroundTop, Background, Background))
            ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (loading) {
                    CircularProgressIndicator(
                        color = Accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(38.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("正在加载直播频道…", color = TextSecondary, fontSize = 14.sp)
                } else {
                    Text("暂无直播频道", color = TextSecondary, fontSize = 14.sp)
                }
            }
        }
        return
    }

    LiveContent(
        channels = channels,
        initialChannelId = initialChannelId,
        onChannelSelected = onChannelSelected,
        onBack = onBack,
        modifier = modifier,
    )
}

private fun groupOf(item: MediaItem): String = item.group.ifBlank { "其他" }

@Composable
private fun LiveContent(
    channels: List<MediaItem>,
    initialChannelId: String,
    onChannelSelected: (MediaItem) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    // 频道 / 分组列表的焦点居中跟随（单独按动带缓动，连发瞬时紧跟）
    val channelFollower = rememberFocusCentering()
    val groupFollower = rememberFocusCentering()
    val playerManager = remember { PlayerManager(context) }

    // 分类：全部 + 实际出现过的分组（按固定分组顺序排列）；过滤掉「其他」「新版获取」
    val groupNames = remember(channels) {
        val present = channels.map { groupOf(it) }.toSet() - setOf("其他", "新版获取")
        listOf("全部") + LiveRepository.GROUP_ORDER.filter { it in present } +
            present.filterNot { it in LiveRepository.GROUP_ORDER }
    }
    fun channelsFor(group: String): List<MediaItem> =
        if (group == "全部") channels else channels.filter { groupOf(it) == group }

    var selectedGroup by remember { mutableStateOf("全部") }
    val filtered = remember(channels, selectedGroup) { channelsFor(selectedGroup) }

    val initialId = remember {
        if (channels.any { it.id == initialChannelId }) initialChannelId else channels.first().id
    }

    // targetId：上下键选中的频道（防抖用）；playingId：真正在播的频道
    var targetId by remember { mutableStateOf(initialId) }
    var playingId by remember { mutableStateOf(initialId) }
    var playbackTick by remember { mutableStateOf(0) }
    val current = channels.firstOrNull { it.id == playingId } ?: channels.first()

    var showList by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf<String?>(null) }
    var toastTick by remember { mutableStateOf(0) }
    var hintVisible by remember { mutableStateOf(true) }
    // 全屏退出需连按两次返回键，第一次给出提示，2 秒内未再按则自动取消
    var exitConfirm by remember { mutableStateOf(false) }
    var exitHint by remember { mutableStateOf(false) }

    var buffering by remember { mutableStateOf(true) }
    var noSignal by remember { mutableStateOf(false) }
    var urls by remember { mutableStateOf<List<String>>(emptyList()) }
    var urlIndex by remember { mutableStateOf(0) }

    val rootRequester = remember { FocusRequester() }
    val currentChannelRequester = remember { FocusRequester() }
    val firstChannelRequester = remember { FocusRequester() }
    val currentGroupRequester = remember { FocusRequester() }
    val groupListState = rememberLazyListState()
    val channelListState = rememberLazyListState()
    // 当前聚焦的分组（上下移动分组焦点时记录，右键跳到该分组的频道）
    var focusedGroup by remember { mutableStateOf("全部") }
    // 面板内的焦点请求统一串行化：新请求会取消上一次未完成的定位，避免连按时互相抢焦点
    val panelFocusJob = remember { arrayOfNulls<Job>(1) }

    /**
     * 等 requester 对应的列表项完成组合/挂载后再请求焦点。
     * 分组切换 / 换台后频道列表会异步重组，旧的固定 delay 容易在节点还没挂上时请求失败
     * （runCatching 把异常吞掉后焦点就会留在原处或丢失），这里改成逐帧重试。
     */
    suspend fun requestFocusWhenReady(requester: FocusRequester, maxFrames: Int = 10) {
        repeat(maxFrames) {
            withFrameNanos { }
            if (runCatching { requester.requestFocus() }.isSuccess) return
        }
    }

    fun launchPanelFocus(block: suspend () -> Unit) {
        panelFocusJob[0]?.cancel()
        panelFocusJob[0] = scope.launch { block() }
    }

    // 播放一个频道：主地址失败自动切备用地址，全部失败进入无信号态
    fun startPlayback(ch: MediaItem) {
        val candidates = (listOf(ch.sourceUrl) + ch.altUrls).filter { it.isNotBlank() }
        urls = candidates
        urlIndex = 0
        noSignal = candidates.isEmpty()
        buffering = candidates.isNotEmpty()
        if (candidates.isNotEmpty()) playerManager.play(candidates[0])
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val raw = playerManager.addListener(object : PlayerListener {
            override fun onBufferingChanged(bufferingNow: Boolean) {
                buffering = bufferingNow
            }

            override fun onError(message: String) {
                if (urlIndex < urls.lastIndex) {
                    urlIndex++
                    buffering = true
                    noSignal = false
                    playerManager.play(urls[urlIndex])
                } else {
                    noSignal = true
                    buffering = false
                }
            }
        })
        onDispose {
            view.keepScreenOn = false
            playerManager.removeListener(raw)
            playerManager.release()
        }
    }

    // 真正起播：记录上次频道并弹出「切换至 xxx」提示
    LaunchedEffect(playingId, playbackTick) {
        val ch = channels.firstOrNull { it.id == playingId } ?: return@LaunchedEffect
        onChannelSelected(ch)
        startPlayback(ch)
        toastText = "切换至 ${ch.title}"
        toastTick++
    }

    // 上下键换台防抖：连按方向键时停稳 220ms 才真正切台，避免连续起播卡顿
    LaunchedEffect(targetId) {
        if (targetId != playingId) {
            delay(220)
            playingId = targetId
        }
    }

    LaunchedEffect(toastTick) {
        if (toastTick > 0) {
            delay(1800)
            toastText = null
        }
    }

    LaunchedEffect(Unit) {
        delay(4500)
        hintVisible = false
    }

    // 频道列表刷新后：当前频道不在了就切到第一个频道；选中的分组被过滤掉就回退「全部」
    LaunchedEffect(channels) {
        if (channels.isNotEmpty() && channels.none { it.id == playingId }) {
            targetId = channels.first().id
            playingId = channels.first().id
        }
        if (selectedGroup !in groupNames) {
            selectedGroup = "全部"
            focusedGroup = "全部"
        }
    }

    fun switchChannel(delta: Int) {
        val list = channelsFor(selectedGroup)
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == targetId }
        val next = when {
            idx < 0 -> if (delta > 0) 0 else list.lastIndex
            else -> (idx + delta).coerceIn(0, list.lastIndex)
        }
        if (next != idx) targetId = list[next].id
    }

    fun openList() {
        showList = true
        exitConfirm = false
        exitHint = false
        if (channelsFor(selectedGroup).none { it.id == playingId }) selectedGroup = "全部"
        focusedGroup = selectedGroup
        val group = selectedGroup
        launchPanelFocus {
            val list = channelsFor(group)
            val idx = list.indexOfFirst { it.id == playingId }.let { if (it < 0) 0 else it }
            runCatching { channelListState.scrollToItem(idx) }
            withFrameNanos { }
            runCatching { channelFollower.centerList(channelListState, idx) }
            requestFocusWhenReady(currentChannelRequester)
        }
    }

    fun closeList() {
        panelFocusJob[0]?.cancel()
        showList = false
        scope.launch {
            delay(200)
            runCatching { rootRequester.requestFocus() }
        }
    }

    /**
     * 进入某个分组的频道列表：
     * - 分组切换了：先切 selectedGroup，等列表按新分组重组后滚到顶部，焦点给第一个频道；
     * - 仍是当前分组：焦点回到正在播放的频道（若当前频道不在该分组，则仍给第一个频道）。
     * 关键：切换分组时必须同步更新 selectedGroup，否则右侧列表还是旧分组的内容。
     */
    fun enterGroupChannels(group: String) {
        val groupChanged = group != selectedGroup
        selectedGroup = group
        focusedGroup = group
        val list = channelsFor(group)
        if (list.isEmpty()) return
        val playIndex = list.indexOfFirst { it.id == playingId }
        val useCurrent = !groupChanged && playIndex >= 0
        val idx = if (useCurrent) playIndex else 0
        val requester = if (useCurrent) currentChannelRequester else firstChannelRequester
        launchPanelFocus {
            if (groupChanged) withFrameNanos { }
            runCatching { channelListState.scrollToItem(idx) }
            requestFocusWhenReady(requester)
        }
    }

    /** 从频道列表按左键：把焦点交给「当前选中分组」，并滚动到可见 */
    fun focusCurrentGroup() {
        val index = groupNames.indexOf(selectedGroup).coerceAtLeast(0)
        launchPanelFocus {
            runCatching { groupListState.scrollToItem(index) }
            requestFocusWhenReady(currentGroupRequester)
        }
    }

    /** 从分组列表按右键：进入当前高亮分组的频道列表（分组变了焦点给首频道） */
    fun focusGroupChannels() {
        enterGroupChannels(focusedGroup)
    }

    fun chooseChannel(item: MediaItem) {
        // 换台后保持面板打开，方便连续试台；关闭面板交给用户按返回键
        targetId = item.id
        playingId = item.id
        playbackTick++ // 重选当前频道也可重试播放
        launchPanelFocus {
            // 选中项高亮与 currentChannelRequester 会在重组后移到新频道项上
            requestFocusWhenReady(currentChannelRequester)
        }
    }

    // 退出确认的 2 秒超时由这里统一清除（返回键本身在根 Box 的 onPreviewKeyEvent 里处理，
    // 保证焦点在频道列表项上时也能一次响应，不被子项先消费掉）
    LaunchedEffect(exitConfirm) {
        if (exitConfirm) {
            delay(2000)
            exitConfirm = false
            exitHint = false
        }
    }

    // 返回键统一处理：面板开→关面板；全屏→第一次提示、2 秒内再按回首页。
    // 同时挂 BackHandler（系统返回分发）与 onPreviewKeyEvent（遥控器按键）两条通道：
    // 刚进直播页时根 Box 未必已拿到焦点（被 PlayerView 等抢走），只靠 onPreviewKeyEvent
    // 会收不到返回键，事件直接落到 Activity 默认返回 → 直接退出 App。
    fun handleBackKey() {
        when {
            showList -> closeList()
            exitConfirm -> onBack()
            else -> {
                exitConfirm = true
                exitHint = true
            }
        }
    }
    BackHandler { handleBackKey() }

    // 进入直播页先把焦点交给根 Box，保证上下换台/确认呼出列表从第一帧起就生效
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { rootRequester.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootRequester)
            .onPreviewKeyEvent { event ->
                // 返回键在父级预览阶段统一拦截：面板开则立即关面板，全屏则连按两次退出。
                // 放在这里而不是只靠 BackHandler，避免焦点落在频道项时先被子项消费，导致要按两次才关面板。
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK) {
                    handleBackKey()
                    return@onPreviewKeyEvent true
                }
                if (event.type == KeyEventType.KeyUp && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK) {
                    return@onPreviewKeyEvent true
                }
                if (showList) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            switchChannel(-1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            switchChannel(1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        -> {
                            if (noSignal) {
                                // 无信号时重新连接当前频道
                                playbackTick++
                            } else {
                                openList()
                            }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        -> true
                        else -> false
                    }
                } else if (event.type == KeyEventType.KeyUp) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        -> true
                        else -> false
                    }
                } else false
            }
            .focusable(),
    ) {
        // 全屏视频
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = playerManager.player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { it.player = playerManager.player },
            modifier = Modifier.fillMaxSize(),
        )

        // 缓冲指示
        if (buffering && !noSignal) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    trackColor = Color.White.copy(alpha = 0.24f),
                    modifier = Modifier.size(38.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text("正在加载…", color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp)
            }
        }

        // 无信号态
        if (noSignal) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("!", color = Accent, fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(12.dp))
                Text("此频道无法播放", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "按确认键重新连接 · 上下键换台",
                    color = Color.White.copy(alpha = 0.62f), fontSize = 12.5.sp,
                )
            }
        }

        // 切台提示
        val toast = toastText
        if (toast != null && !showList && !exitHint) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 68.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 20.dp, vertical = 9.dp),
            ) {
                Text(toast, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 退出确认提示：第一次按返回键后出现，2 秒内再按一次才真正退出
        if (exitHint && !showList) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 68.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.76f))
                    .padding(horizontal = 22.dp, vertical = 9.dp),
            ) {
                Text("再按一次退出直播", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 首次进入的轻量操作提示
        if (hintVisible && !showList && !noSignal && toast == null && !exitHint) {
            Text(
                "上下键换台 · 按确认键呼出频道列表",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 12.5.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp),
            )
        }

        // 频道面板：左侧分类 + 右侧频道 + 底部信息条（仿旧项目布局）
        AnimatedVisibility(
            visible = showList,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            ManualBringIntoView {
            Column(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.54f)
                    .background(Color.Black.copy(alpha = 0.80f)),
            ) {
                Row(
                    Modifier.weight(1f).fillMaxWidth().padding(top = 18.dp),
                ) {
                    // 分类列表
                    LazyColumn(
                        state = groupListState,
                        modifier = Modifier.width(140.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(groupNames, key = { _, g -> g }) { index, group ->
                            val selected = group == selectedGroup
                            val req = if (group == selectedGroup) currentGroupRequester else null
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = true,
                                rightBoundary = false,
                                onRightKey = { focusGroupChannels() },
                                upBoundary = index == 0,
                                downBoundary = index == groupNames.lastIndex,
                                onFocused = {
                                    focusedGroup = group
                                    groupFollower.centerList(groupListState, index)
                                },
                                onClick = { if (showList) enterGroupChannels(group) },
                                requester = req,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = if (selected) Accent else Color.Transparent,
                                focusedBackgroundColor = if (selected) Accent else Color.White.copy(alpha = 0.14f),
                                focusColor = Color.White,
                                focusScale = 1.03f,
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                            ) { active ->
                                Box(
                                    Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        group,
                                        color = if (active || selected) Color.White
                                        else OnSurface.copy(alpha = 0.82f),
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        Modifier.width(1.dp).fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.08f))
                    )

                    // 频道列表
                    LazyColumn(
                        state = channelListState,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                            val selected = item.id == playingId
                            val req = when {
                                selected -> currentChannelRequester
                                index == 0 -> firstChannelRequester
                                else -> null
                            }
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = false,
                                onLeftKey = { focusCurrentGroup() },
                                rightBoundary = true,
                                upBoundary = index == 0,
                                downBoundary = index == filtered.lastIndex,
                                onFocused = { channelFollower.centerList(channelListState, index) },
                                onClick = { if (showList) chooseChannel(item) },
                                requester = req,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = if (selected) Accent else Color.Transparent,
                                focusedBackgroundColor = if (selected) Accent else Color.White.copy(alpha = 0.14f),
                                focusColor = Color.White,
                                focusScale = 1.02f,
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                            ) { active ->
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = (item.channelNo.takeIf { it > 0 } ?: (index + 1))
                                            .toString().padStart(2, '0'),
                                        color = if (active || selected) Color.White
                                        else Accent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.width(32.dp),
                                    )
                                    Text(
                                        item.title,
                                        color = if (active || selected) Color.White
                                        else OnSurface.copy(alpha = 0.88f),
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selected) {
                                        Box(
                                            Modifier.width(7.dp).height(7.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (active) Color.White else Accent)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 底部信息条
                Row(
                    Modifier.fillMaxWidth().height(54.dp)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "当前频道: ${current.title}",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("按返回键关闭列表", color = TextSecondary, fontSize = 12.5.sp)
                }
            }
            }
        }
    }
}
