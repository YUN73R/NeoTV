package com.neotv.app.ui

import android.os.Build
import android.view.KeyEvent
import android.view.ViewTreeObserver
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.lerp as colorLerp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.neotv.app.R
import com.neotv.app.data.AppStore
import com.neotv.app.data.MusicRepository
import com.neotv.app.model.LyricLine
import com.neotv.app.model.MusicCatalogPage
import com.neotv.app.model.MusicChart
import com.neotv.app.model.MusicMv
import com.neotv.app.model.MusicPlaySource
import com.neotv.app.model.MusicPlaylist
import com.neotv.app.model.MusicRank
import com.neotv.app.model.MusicTrack
import com.neotv.app.player.PlayerListener
import com.neotv.app.player.PlayerManager
import com.neotv.app.theme.TvFocus
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Gold
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MusicView { HOME, SEARCH, CHART }

/** 专辑/歌手/歌单详情页入口参数 */
private data class MusicCatalogTarget(
    val isSinger: Boolean,
    val mid: String,
    val title: String,
    val subtitle: String,
    val isPlaylist: Boolean = false,
)

/** 等目标节点挂载后把焦点交过去（页面切换 / 列表项首次组合时 requester 还没 attach） */
internal suspend fun requestFocusWithRetry(
    requester: FocusRequester,
    attempts: Int = 8,
    intervalMs: Long = 50,
): Boolean {
    repeat(attempts) {
        if (runCatching { requester.requestFocus() }.isSuccess) return true
        delay(intervalMs)
    }
    return false
}

/**
 * 音乐系统：
 * - 首页 = 搜索入口 + 新歌速递 + 排行榜（真实 GetAll 分组）
 * - 搜索页 = 输入框 + 结果列表；榜单页 = 榜单信息 + 完整歌曲列表
 * - 全屏播放器 = 唱片 + 歌词 + 控制条 + 播放队列；底部常驻迷你播放器
 *
 * 播放状态与解析逻辑全部提升到本 Composable 顶层：
 * 迷你条切歌、自动下一首、关闭后重开续播、迷你条歌词同步都依赖同一份状态，
 * 不能再放在 MusicPlayerView 里（播放器一隐藏就丢状态、重开还会从头解析重播）。
 */
@Composable
fun MusicScreen(
    repository: MusicRepository,
    store: AppStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val musicRootView = LocalView.current
    val musicFocusManager: FocusManager = LocalFocusManager.current
    var isPlaying by remember { mutableStateOf(false) }
    val manager = remember { PlayerManager(context) }

    var view by remember { mutableStateOf(MusicView.HOME) }
    var keyword by remember { mutableStateOf(TextFieldValue("")) }
    var newSongs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<MusicPlaylist>>(emptyList()) }
    var mvs by remember { mutableStateOf<List<MusicMv>>(emptyList()) }
    var ranks by remember { mutableStateOf<List<MusicRank>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var chart by remember { mutableStateOf<MusicChart?>(null) }
    var chartTopId by remember { mutableIntStateOf(62) }
    var chartTitle by remember { mutableStateOf("") }
    var openedRankTopId by remember { mutableStateOf<Int?>(null) }
    var homeLoading by remember { mutableStateOf(false) }
    var homeLoaded by remember { mutableStateOf(false) }
    var homeReloadTick by remember { mutableIntStateOf(0) }
    var searchLoading by remember { mutableStateOf(false) }
    var chartLoading by remember { mutableStateOf(false) }
    var chartReloadTick by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var exitConfirm by remember { mutableStateOf(false) }
    var homeFocusRequested by remember { mutableStateOf(false) }
    // 首页顶部搜索入口是否处于真实获焦（高亮）状态：软键盘收起时可能内部有焦点但视觉高亮被清掉
    var searchEntryFocused by remember { mutableStateOf(false) }
    // 底部迷你条只在「由播放器返回」或「列表按到最后一行再向下」时启用焦点，
    // 平时不参与方向焦点搜索，否则它会抢走列表向下翻页的焦点
    var miniBarActive by remember { mutableStateOf(false) }
    val miniFocusCount = remember { intArrayOf(0) }
    // 榜单页：焦点是否落在曲目列表上（返回键据此先回顶部并由「播放全部」接管）
    var chartRowFocused by remember { mutableStateOf(false) }
    // 榜单焦点是否已在最顶部（普通榜=播放全部，MV 榜=第一行；用于 MV 榜返回键退出判定）
    var chartAtTop by remember { mutableStateOf(false) }
    var chartBackToHeaderTick by remember { mutableIntStateOf(0) }
    // 专辑 / 歌手详情：从全屏播放器左下角按钮进入，以左侧抽屉形式叠在播放器之上；
    // 歌单详情：从首页歌单卡进入，为全屏子页面（显示迷你条）
    val catalogStack = remember { mutableStateListOf<MusicCatalogTarget>() }
    var catalogTarget by remember { mutableStateOf<MusicCatalogTarget?>(null) }
    var catalogAsDrawer by remember { mutableStateOf(false) }
    // 抽屉退出动画期间保留最后一份目标与页面数据，避免闪出加载中/加载失败
    var catalogDrawerSnapshot by remember { mutableStateOf<MusicCatalogTarget?>(null) }
    var catalogDrawerOriginSinger by remember { mutableStateOf(false) }
    val catalogDrawerAnim = remember { Animatable(0f) }
    var catalogDrawerMounted by remember { mutableStateOf(false) }
    // 详情页是否由全屏播放器进入：决定返回后落到播放器按钮还是来源列表
    var catalogFromPlayer by remember { mutableStateOf(false) }
    var catalog by remember { mutableStateOf<MusicCatalogPage?>(null) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var catalogRowFocused by remember { mutableStateOf(false) }
    var catalogBackToHeaderTick by remember { mutableIntStateOf(0) }

    // ---- 播放状态（顶层持有，播放器界面只负责渲染）----
    var playlist by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var playerVisible by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    // MV 播放：暂停音乐并记住播放意图，退出后恢复
    var mvVisible by remember { mutableStateOf(false) }
    var mvTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var mvUrl by remember { mutableStateOf<String?>(null) }
    var mvLoading by remember { mutableStateOf(false) }
    var mvError by remember { mutableStateOf<String?>(null) }
    var mvWasPlaying by remember { mutableStateOf(false) }
    // 从首页精选MV进入时记住卡片下标，退出MV后把焦点还给原卡片；-1 表示从播放器/榜单进入
    var mvReturnMvIndex by remember { mutableIntStateOf(-1) }
    var lyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var source by remember { mutableStateOf<MusicPlaySource?>(null) }
    // 进度/时长用裸 State 对象传给迷你条和全屏播放器：只在各自的小组件内部读取，
    // 避免 350ms 进度轮询触发整个音乐页（含首页列表/全屏播放器）重组
    val positionState = remember { mutableStateOf(0L) }
    val durationState = remember { mutableStateOf(0L) }
    var resolving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var resolveTry by remember { mutableIntStateOf(0) }
    // 续播恢复：进入模块时先按保存的进度展示迷你条/歌词，不解析不发声；
    // resumeHold=true 表示处于「恢复暂停态」，按播放（确定键/播放键）才真正解析并从 resumePositionMs 续播
    var resumeHold by remember { mutableStateOf(false) }
    var resumePositionMs by remember { mutableLongStateOf(0L) }
    // 用户的播放意图（播放=true / 暂停=false）：持久化用，区别于「退出音乐模块时系统自动暂停」
    var playIntent by remember { mutableStateOf(false) }
    // 播放模式：列表循环 / 单曲循环 / 随机播放（全屏播放器模式按钮切换）
    var playMode by remember { mutableStateOf(PlayMode.LIST_LOOP) }

    val firstItemRequester = remember { FocusRequester() }
    val searchInputRequester = remember { FocusRequester() }
    val searchFirstRequester = remember { FocusRequester() }
    val searchEntryRequester = remember { FocusRequester() }
    val queueButtonRequester = remember { FocusRequester() }
    val modeButtonRequester = remember { FocusRequester() }
    val playButtonRequester = remember { FocusRequester() }
    val miniBarRequester = remember { FocusRequester() }
    val miniPrevRequester = remember { FocusRequester() }
    val miniPlayRequester = remember { FocusRequester() }
    val miniNextRequester = remember { FocusRequester() }
    val miniExpandRequester = remember { FocusRequester() }
    val playAllRequester = remember { FocusRequester() }
    val albumButtonRequester = remember { FocusRequester() }
    val artistButtonRequester = remember { FocusRequester() }
    val catalogActionRequester = remember { FocusRequester() }
    val catalogRowRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val retryRequester = remember { FocusRequester() }
    val chartRetryRequester = remember { FocusRequester() }
    val rankRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val playlistRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val newRowRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val mvRowRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val searchRowRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    val chartRowRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    // 首页左右双列独立滚动：左列外层（推荐歌单 ↔ 新歌速递 ↔ 精选MV 区段切换）+ 两块内层列表滚动 + 右列排行榜
    val homeListState = rememberLazyListState()
    val homeMvState = rememberLazyListState()
    val homeOuterState = rememberLazyListState()
    val homeRightState = rememberLazyListState()
    val homePlaylistState = rememberLazyListState()
    // 搜索/榜单列表状态挂在顶层供「迷你条按上键回到视野内最下面节点」查询；
    // 结果或榜单变化时重建，保证新列表从顶部开始
    val searchListState = remember(searchResults) { LazyListState() }
    val chartListState = remember(chartTopId, chartReloadTick) { LazyListState() }
    // 专辑/歌手详情页列表状态挂在顶层：返回键需要判断「焦点没动但列表已滚下去」的情况；
    // 抽屉滑出动画期间沿用快照 id，避免列表状态重建导致视图跳回顶部
    val catalogListKey = if (catalogDrawerMounted) {
        catalogTarget?.mid ?: catalogDrawerSnapshot?.mid
    } else {
        catalogTarget?.mid
    }
    val catalogListState = remember(catalogListKey) { LazyListState() }
    // 顶部搜索框 / 各列顶部卡片在焦点区时，把对应列平滑滚回顶部（页面滚动约定）
    val topScroll = rememberTopScroll(homeListState)
    val homeRightTop = rememberTopScroll(homeRightState)
    val homeFollower = rememberFocusCentering()
    val homeMvFollower = rememberFocusCentering()
    val homeRightFollower = rememberFocusCentering()
    val homeDensity = LocalDensity.current
    var anchoredHomeIndex by remember { mutableIntStateOf(-1) }
    var anchoredMvIndex by remember { mutableIntStateOf(-1) }
    var anchoredRightIndex by remember { mutableIntStateOf(-1) }
    var homeFocusedSide by remember { mutableIntStateOf(0) }
    // 左列当前焦点区段：0 推荐歌单 / 1 新歌速递 / 2 精选MV（迷你条按上键据此找回原列表）
    var homeFocusedSection by remember { mutableIntStateOf(0) }
    var homeAtTop by remember { mutableStateOf(true) }
    var homeOuterRevealJob by remember { mutableStateOf<Job?>(null) }
    val uiScope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    /** 左列区段在外层列表中的 item 下标（按当前非空区段顺序：0 歌单 / 1 新歌速递 / 2 精选MV） */
    fun homeSectionItemIndex(section: Int): Int {
        var idx = 0
        if (playlists.isNotEmpty()) {
            if (section == 0) return idx
            idx++
        }
        if (newSongs.isNotEmpty()) {
            if (section == 1) return idx
            idx++
        }
        if (mvs.isNotEmpty()) {
            if (section == 2) return idx
            idx++
        }
        return -1
    }

    /**
     * 左列外层正常跟随滚动：当前焦点所在区段整体在可视区内时不动，
     * 被裁切则用最小位移平滑补齐（不强制把区段顶到最上），屏外未组合时才滚到该区段。
     */
    fun revealHomeSection(section: Int) {
        val itemIndex = homeSectionItemIndex(section)
        if (itemIndex < 0) return
        // 迷你条显示时，区段可视下边界要扣掉它的高度：内容可以铺到迷你条下方，
        // 但焦点所在区段不能停在迷你条后面
        val miniReservePx = if (currentIndex >= 0) with(homeDensity) { 76.dp.toPx() } else 0f
        homeOuterRevealJob?.cancel()
        homeOuterRevealJob = uiScope.launch {
            val layout = homeOuterState.layoutInfo
            val visibleEnd = layout.viewportEndOffset - miniReservePx
            val info = layout.visibleItemsInfo.firstOrNull { it.index == itemIndex }
            if (info == null) {
                runCatching { homeOuterState.animateScrollToItem(itemIndex) }
                return@launch
            }
            val delta = when {
                info.offset < layout.viewportStartOffset -> info.offset - layout.viewportStartOffset
                info.offset + info.size > visibleEnd -> info.offset + info.size - visibleEnd
                else -> 0
            }
            if (delta != 0) {
                runCatching {
                    homeOuterState.animateScrollBy(
                        delta.toFloat(),
                        tween(220, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }

    /**
     * 音乐首页焦点纵向居中；同一列同一项已锚定时不重复滚动。
     * 左列外层只做「跟随焦点」的最小位移，两块内层列表各自块内居中滚动。
     * @param side 0 = 左列，1 = 右列排行榜
     * @param section 左列区段：0 推荐歌单 / 1 新歌速递 / 2 精选MV
     */
    fun onHomeFocused(side: Int, section: Int, index: Int, top: Boolean) {
        homeFocusedSide = side
        homeFocusedSection = section
        homeAtTop = false
        if (side == 0) revealHomeSection(section)
        val insetPx = if (currentIndex >= 0) with(homeDensity) { 76.dp.toPx() } else 0f
        if (side == 0) {
            when (section) {
                0 -> {
                    // 推荐歌单卡片获焦：复位两块内层列表的锚定，纵向滚动交给外层过渡
                    anchoredHomeIndex = -1
                    anchoredMvIndex = -1
                    homeFollower.cancel()
                    homeMvFollower.cancel()
                }
                1 -> {
                    homeMvFollower.cancel()
                    anchoredMvIndex = -1
                    if (anchoredHomeIndex == index) return
                    anchoredHomeIndex = index
                    // 迷你条预留由左列外层统一负责，内层按自身块高居中即可
                    homeFollower.centerList(homeListState, index)
                }
                else -> {
                    homeFollower.cancel()
                    anchoredHomeIndex = -1
                    if (anchoredMvIndex == index) return
                    anchoredMvIndex = index
                    homeMvFollower.centerList(homeMvState, index)
                }
            }
            return
        }
        if (anchoredRightIndex == index) return
        anchoredRightIndex = index
        homeRightFollower.centerList(homeRightState, index, bottomInsetPx = insetPx)
    }

    fun homeScrolledDown(): Boolean {
        val threshold = with(homeDensity) { 120.dp.toPx() }
        fun down(state: LazyListState) =
            state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > threshold
        return down(homeListState) || down(homeMvState) || down(homeOuterState) || down(homeRightState)
    }
    LaunchedEffect(playlists, newSongs, mvs, ranks, homeLoading, view) {
        anchoredHomeIndex = -1
        anchoredMvIndex = -1
        anchoredRightIndex = -1
        homeFollower.cancel()
        homeMvFollower.cancel()
        homeRightFollower.cancel()
    }
    // 推荐歌单比新歌慢返回时，LazyColumn 会以「新歌速递」为锚点保留位置，
    // 把后插入到前面的歌单区顶到可视区外；此时若焦点仍在顶部搜索框，拉回顶部
    LaunchedEffect(playlists.isNotEmpty()) {
        if (playlists.isNotEmpty() && homeAtTop) {
            runCatching {
                homeListState.scrollToItem(0)
                homeOuterState.scrollToItem(0)
            }
        }
    }

    val currentTrack = playlist.getOrNull(currentIndex)
    // 迷你条显示条件：有当前歌曲、未展开全屏、未进入 MV；
    // 歌单详情（首页进入）继续显示迷你条，专辑/歌手详情以抽屉叠在全屏播放器之上时自然隐藏
    val miniStripAllowed = currentIndex >= 0 && currentTrack != null &&
        !playerVisible && !mvVisible &&
        (catalogTarget == null || (catalogTarget?.isPlaylist == true && !catalogAsDrawer))

    // 专辑/歌手抽屉：像播放队列一样从左侧滑入/滑出，占 60% 宽覆盖在全屏播放器之上
    LaunchedEffect(catalogAsDrawer) {
        if (catalogAsDrawer) {
            catalogDrawerMounted = true
            catalogDrawerAnim.snapTo(0f)
            catalogDrawerAnim.animateTo(1f, tween(260, easing = LinearOutSlowInEasing))
        } else {
            catalogDrawerAnim.animateTo(0f, tween(220, easing = FastOutLinearInEasing))
            catalogDrawerMounted = false
        }
    }

    // 迷你条 ↔ 全屏播放器分两段过渡：
    // 0 → 0.5：迷你条向下收走；0.5 → 1：全屏从底部向上展开铺满；收起时完全反向
    val playerTransition = remember { Animatable(if (playerVisible) 1f else 0f) }
    // 注意：不要在组合阶段读取 playerTransition.value（每帧变化会触发整个 MusicScreen 重组）；
    // 各处一律在 graphicsLayer / offset lambda 里读取，动画只更新绘制层，不触发重组与重排
    // 提前把全屏播放器整树组合好、隐藏在屏幕下方（等当前歌单/首屏稳定后再做）：
    // 首次从迷你条展开时只需播放位移/透明度动画，不再临时组合整棵播放器树（省掉上百毫秒首帧卡顿）
    var playerPrepared by remember { mutableStateOf(false) }
    LaunchedEffect(currentTrack?.id) {
        if (currentTrack == null) {
            playerPrepared = false
            return@LaunchedEffect
        }
        if (!playerPrepared) {
            delay(500)
            playerPrepared = true
        }
    }
    val playerMounted = playerPrepared || playerVisible
    // 全屏播放器激活态（全屏可见且未被 MV / 专辑抽屉遮挡）：以 State 下沉给播放器，
    // 焦点资格 / 进度歌词刷新 / 唱片旋转按需开启，切换可见性不触发播放器整树重组
    val playerActiveState = remember {
        derivedStateOf { playerVisible && !mvVisible && !catalogAsDrawer }
    }
    LaunchedEffect(playerVisible) {
        if (playerVisible) {
            // 先让迷你条完整向下滑出（加速曲线，看得清移动过程），完全移出后再停顿片刻出全屏；
            // 全屏升起用轻欠阻尼弹簧，顶到屏幕上方时轻微回弹落定
            playerTransition.animateTo(0.5f, tween(300, easing = FastOutLinearInEasing))
            delay(80)
            playerTransition.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 220f))
        } else {
            // 反向：先收起全屏，稍作停顿再让迷你条带一点回弹从下方滑入
            playerTransition.animateTo(0.5f, tween(300, easing = FastOutLinearInEasing))
            delay(60)
            playerTransition.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 260f))
            // 收起动画落定后兜底把焦点交给迷你条，避免弹簧过冲期间焦点落到首页搜索框
            runCatching { miniBarRequester.requestFocus() }
        }
    }
    // 过渡期间迷你条与全屏播放器不同时参与方向焦点搜索；迷你条只在自己可见时参与
    // （miniStripAllowed 已要求 !playerVisible，过渡开始时它就会退出焦点链，无需读取动画进度）
    val miniCanFocus = miniBarActive && miniStripAllowed

    fun move(delta: Int) {
        if (playlist.isEmpty()) return
        // 切歌立即停掉上一首，避免新歌解析期间还在播旧歌
        runCatching { manager.stop() }
        resumeHold = false
        resumePositionMs = 0L
        currentIndex = if (playMode == PlayMode.SHUFFLE && delta > 0 && playlist.size > 1) {
            // 随机播放：只作用于「下一首」，切到除当前曲外的任意一首；上一首仍按顺序退
            val cur = currentIndex.coerceIn(0, playlist.lastIndex)
            (cur + 1 + Random.nextInt(playlist.size - 1)) % playlist.size
        } else {
            (currentIndex + delta + playlist.size) % playlist.size
        }
    }

    fun togglePlay() {
        // 恢复暂停态还没解析音源：按播放才真正解析，并从上次保存的进度继续
        if (resumeHold) {
            resumeHold = false
            playIntent = true
            resolveTry++
            return
        }
        // 解析失败或播放出错：重新解析当前歌曲（而不是对着空播放器切 playWhenReady）
        if (error != null) {
            playIntent = true
            resolveTry++
        } else {
            manager.togglePlayPause()
            playIntent = manager.player.playWhenReady
        }
    }

    /** 把当前队列、索引、进度与播放状态立即落盘（退出音乐模块时调用） */
    fun persistMusicState() {
        val idx = currentIndex
        if (idx !in playlist.indices) return
        runCatching {
            store.saveMusicQueue(playlist, idx)
            val active = source != null
            val pos = if (active) manager.currentPositionMs else positionState.value
            val dur = if (active) manager.durationMs else durationState.value
            store.saveMusicProgress(pos, dur)
            // 恢复暂停态保存为暂停；其余按用户的播放意图（退出模块的系统暂停不影响）
            store.saveMusicPlaying(if (resumeHold) false else playIntent)
        }
    }

    // 迷你条焦点计数：条内左右切换不算离开，全部失焦 140ms 后才关闭其焦点资格
    fun onMiniBarItemFocused() {
        miniBarActive = true
        miniFocusCount[0] = miniFocusCount[0] + 1
    }

    fun onMiniBarItemBlurred() {
        miniFocusCount[0] = (miniFocusCount[0] - 1).coerceAtLeast(0)
        if (miniFocusCount[0] == 0) {
            uiScope.launch {
                delay(140)
                if (miniFocusCount[0] == 0) miniBarActive = false
            }
        }
    }

    fun mvRequester(index: Int): FocusRequester =
        mvRowRequesters.getOrPut(index) { FocusRequester() }

    fun playlistRequester(playlist: MusicPlaylist): FocusRequester =
        playlistRequesters.getOrPut(playlist.id) { FocusRequester() }

    /** 列表最后一行再按下 / 菜单键：启用并把焦点交给底部迷你条（整体胶囊） */
    fun focusMiniBar() {
        if (currentIndex < 0 || playerVisible || currentTrack == null) return
        chartRowFocused = false
        miniBarActive = true
        uiScope.launch {
            delay(50)
            requestFocusWithRetry(miniBarRequester)
        }
    }

    /**
     * 迷你条按上键：焦点回到「当前列表视野内最下面一个节点」。
     * 按当前页面各自的列表状态取最后一个可见项（跳过标题等不可聚焦项）。
     */
    fun focusBottomVisible() {
        fun homeBottomRequester(): FocusRequester {
            // 双列布局：按当前聚焦所在列/区段取该列视野内最下面一个可聚焦节点
            if (homeFocusedSide == 1) {
                for (info in homeRightState.layoutInfo.visibleItemsInfo.asReversed()) {
                    val key = info.key as? String
                    if (key != null && key.startsWith("rank_card_")) {
                        val topId = key.removePrefix("rank_card_").toIntOrNull()
                        topId?.let { rankRequesters[it]?.let { r -> return r } }
                    } else if (key == "search_entry") {
                        return searchEntryRequester
                    }
                }
                return ranks.firstOrNull()?.let { rankRequesters[it.topId] } ?: searchEntryRequester
            }
            if (homeFocusedSection == 2) {
                val list = mvs.take(30)
                for (info in homeMvState.layoutInfo.visibleItemsInfo.asReversed()) {
                    val key = info.key as? String ?: continue
                    if (key.startsWith("mv_row_")) {
                        val row = key.removePrefix("mv_row_").toIntOrNull() ?: continue
                        val last = minOf(row * 5 + 4, list.lastIndex)
                        for (i in last downTo row * 5) {
                            if (i in list.indices) return mvRequester(i)
                        }
                    }
                }
                return list.firstOrNull()?.let { mvRequester(0) } ?: searchEntryRequester
            }
            if (homeFocusedSection == 0) {
                for (info in homePlaylistState.layoutInfo.visibleItemsInfo.asReversed()) {
                    if (info.index in playlists.indices) return playlistRequester(playlists[info.index])
                }
                return playlists.firstOrNull()?.let { playlistRequester(it) } ?: searchEntryRequester
            }
            val songs = newSongs.take(21)
            for (info in homeListState.layoutInfo.visibleItemsInfo.asReversed()) {
                val key = info.key as? String ?: continue
                if (key.startsWith("new_row_")) {
                    val row = key.removePrefix("new_row_").toIntOrNull() ?: continue
                    val last = minOf(row * 3 + 2, songs.lastIndex)
                    for (i in last downTo row * 3) {
                        if (i in songs.indices) {
                            return if (i == 0) firstItemRequester
                            else newRowRequesters.getOrPut(i) { FocusRequester() }
                        }
                    }
                }
            }
            return if (songs.isNotEmpty()) firstItemRequester else searchEntryRequester
        }

        val target = when {
            catalogTarget != null -> {
                // 歌单详情 LazyColumn 首项是页头（index 0），歌曲行从 index 1 开始，末尾还有留白占位项
                val songCount = catalog?.songs?.size ?: 0
                val lastIdx = catalogListState.layoutInfo.visibleItemsInfo
                    .lastOrNull { it.index in 1..songCount }?.index
                if (lastIdx != null) {
                    catalogRowRequesters[lastIdx - 1] ?: catalogActionRequester
                } else {
                    catalogActionRequester
                }
            }
            else -> when (view) {
            MusicView.HOME -> homeBottomRequester()
            MusicView.SEARCH -> {
                // 跳过尾部 search_bottom_space 占位项，只取最后一个可见的歌曲行
                val songCount = searchResults.size
                val idx = searchListState.layoutInfo.visibleItemsInfo
                    .lastOrNull { it.index in 0 until songCount }?.index
                when {
                    idx == null -> searchInputRequester
                    idx == 0 -> searchFirstRequester
                    else -> searchRowRequesters[idx] ?: searchFirstRequester
                }
            }
            MusicView.CHART -> {
                // 榜单 LazyColumn 首项是页头（index 0），歌曲行从 index 1 开始，末尾还有留白占位项
                val songCount = chart?.songs?.size ?: 0
                val lastIdx = chartListState.layoutInfo.visibleItemsInfo
                    .lastOrNull { it.index in 1..songCount }?.index
                if (lastIdx != null) {
                    chartRowRequesters[lastIdx - 1] ?: playAllRequester
                } else {
                    playAllRequester
                }
            }
            }
        }
        uiScope.launch {
            requestFocusWithRetry(target, attempts = 4, intervalMs = 30)
        }
    }

    fun searchRequester(index: Int): FocusRequester =
        if (index == 0) searchFirstRequester
        else searchRowRequesters.getOrPut(index) { FocusRequester() }

    fun newSongRequester(index: Int): FocusRequester =
        if (index == 0) firstItemRequester
        else newRowRequesters.getOrPut(index) { FocusRequester() }

    fun chartRequester(index: Int): FocusRequester =
        chartRowRequesters.getOrPut(index) { FocusRequester() }

    fun playIn(list: List<MusicTrack>, index: Int) {
        if (index !in list.indices) return
        val sameTrack = currentTrack?.id == list[index].id && playlist === list
        // 换歌先停上一首，等 LaunchedEffect 解析新歌后再起播；同一首歌连点不打断
        if (currentTrack?.id != list[index].id) runCatching { manager.stop() }
        resumeHold = false
        resumePositionMs = 0L
        playlist = list
        currentIndex = index
        // 所有列表选歌一律只切歌并展示迷你条，不直接展开全屏；全屏只能从迷你条主动进入
        showQueue = false
        exitConfirm = false
        keyboard?.hide()
        when {
            !sameTrack -> Unit
            error != null -> resolveTry++ // 上次播放失败：重新解析音源
            source != null -> {
                manager.seekToStart()
                manager.play()
                playIntent = true
            }
        }
    }

    fun openMv(track: MusicTrack, fromHomeIndex: Int = -1) {
        if (track.mvVid.isNullOrBlank()) return
        mvReturnMvIndex = fromHomeIndex
        mvWasPlaying = source != null && playIntent
        manager.pause()
        mvTrack = track
        mvUrl = null
        mvError = null
        mvLoading = true
        mvVisible = true
        showQueue = false
    }

    fun closeMv() {
        mvVisible = false
        if (mvWasPlaying && source != null) {
            manager.play()
            playIntent = true
        }
        val returnIndex = mvReturnMvIndex
        mvReturnMvIndex = -1
        uiScope.launch {
            delay(60)
            // 从首页精选MV进入：焦点还给原来的 MV 卡片；否则回到播放器 / 迷你条
            if (returnIndex >= 0 &&
                requestFocusWithRetry(mvRequester(returnIndex), attempts = 10, intervalMs = 40)
            ) return@launch
            runCatching {
                if (playerVisible) playButtonRequester.requestFocus() else miniBarRequester.requestFocus()
            }
        }
    }

    fun openCatalog(
        target: MusicCatalogTarget,
        fromPlayer: Boolean = false,
        asDrawer: Boolean = false,
    ) {
        showQueue = false
        catalogFromPlayer = fromPlayer
        // 抽屉作为独立叠加层从播放器起栈：不沿用首页歌单详情的返回栈
        if (asDrawer) {
            catalogStack.clear()
            catalogDrawerOriginSinger = target.isSinger
        }
        catalogAsDrawer = asDrawer
        if (asDrawer) catalogDrawerSnapshot = target
        catalogStack += target
        catalogTarget = target
        catalog = null
        catalogError = null
        catalogLoading = true
        catalogRowFocused = false
        catalogBackToHeaderTick = 0
    }

    fun closeCatalog() {
        val closed = catalogTarget
        val wasSinger = closed?.isSinger == true
        val fromPlayer = catalogFromPlayer
        val wasDrawer = catalogAsDrawer
        val originSinger = catalogDrawerOriginSinger
        val playlistId = closed?.mid.orEmpty()
        if (catalogStack.isNotEmpty()) catalogStack.removeAt(catalogStack.lastIndex)
        val previous = catalogStack.lastOrNull()
        if (previous != null) {
            // 从专辑页点进歌手页时，返回先回到专辑页（与本项目其他子页面的回退一致）
            catalogTarget = previous
            catalog = null
            catalogError = null
            catalogLoading = true
            catalogRowFocused = false
            catalogBackToHeaderTick = 0
            return
        }
        catalogTarget = null
        catalogFromPlayer = false
        catalogRowFocused = false
        catalogAsDrawer = false
        catalogLoading = false
        catalogError = null
        // 抽屉滑出期间保留最后一次页面内容，避免闪出加载中/加载失败
        if (!wasDrawer) catalog = null
        uiScope.launch {
            delay(60)
            if (!fromPlayer) {
                // 歌单从首页进入：返回后把焦点交回原歌单卡片；卡片已滚出屏幕则退回搜索入口
                val req = playlistRequesters[playlistId]
                val restored = req != null && requestFocusWithRetry(req, attempts = 8, intervalMs = 40)
                if (!restored) {
                    runCatching {
                        homeListState.scrollToItem(0)
                        homeMvState.scrollToItem(0)
                        homeOuterState.scrollToItem(0)
                    }
                    delay(40)
                    requestFocusWithRetry(searchEntryRequester, attempts = 12, intervalMs = 50)
                }
            } else {
                val backButton = if (wasDrawer && originSinger) {
                    artistButtonRequester
                } else if (wasSinger) {
                    artistButtonRequester
                } else {
                    albumButtonRequester
                }
                requestFocusWithRetry(backButton, attempts = 12, intervalMs = 50)
            }
        }
    }

    /** 详情页选歌：直接切歌；若为播放器上方抽屉则同时收起，焦点回到最初打开的按钮 */
    fun onCatalogPlay(list: List<MusicTrack>, index: Int) {
        if (list.isEmpty()) return
        playIn(list, index)
        if (catalogAsDrawer) closeCatalog()
    }

    fun openPlaylist(playlist: MusicPlaylist) {
        openCatalog(
            MusicCatalogTarget(
                isSinger = false,
                mid = playlist.id,
                title = playlist.title,
                subtitle = playlist.creator,
                isPlaylist = true,
            )
        )
    }

    fun openAlbumOf(track: MusicTrack) {
        uiScope.launch {
            val albumMid = runCatching {
                track.albumMid.orEmpty().ifBlank { repository.trackMids(track.id.orEmpty()).first }
            }.getOrNull().orEmpty()
            if (albumMid.isBlank()) {
                message = "暂无专辑信息"
                return@launch
            }
            openCatalog(
                MusicCatalogTarget(
                    false,
                    albumMid,
                    track.album.orEmpty(),
                    track.artist.orEmpty(),
                ),
                fromPlayer = playerVisible,
                asDrawer = playerVisible,
            )
        }
    }

    fun openSingerOf(track: MusicTrack) {
        uiScope.launch {
            val singerMid = runCatching {
                track.singerMid.orEmpty().ifBlank { repository.trackMids(track.id.orEmpty()).second }
            }.getOrNull().orEmpty()
            if (singerMid.isBlank()) {
                message = "暂无歌手信息"
                return@launch
            }
            openCatalog(
                MusicCatalogTarget(true, singerMid, track.artist.orEmpty(), ""),
                fromPlayer = playerVisible,
                asDrawer = playerVisible,
            )
        }
    }

    fun catalogScrolledDown(): Boolean =
        catalogListState.firstVisibleItemIndex > 0 || catalogListState.firstVisibleItemScrollOffset > 0

    fun handleBack() {
        when {
            mvVisible -> closeMv()
            // 播放器上方的专辑/歌手抽屉：与播放队列一致，返回键直接收起并焦点回对应按钮
            catalogAsDrawer && catalogTarget != null -> closeCatalog()
            // 焦点未落到歌曲行、但列表已被滑到下方时，返回也先滚回顶部并聚焦顶部按钮
            !playerVisible && catalogTarget != null &&
                (catalogRowFocused || catalogScrolledDown()) -> {
                catalogRowFocused = false
                catalogBackToHeaderTick++
            }
            !playerVisible && catalogTarget != null -> closeCatalog()
            showQueue -> {
                // 先把焦点交给队列按钮再收起抽屉，避免抽屉项销毁时焦点先掉到收起按钮上再跳回
                runCatching { queueButtonRequester.requestFocus() }
                showQueue = false
            }
            playerVisible -> {
                playerVisible = false
                showQueue = false
                exitConfirm = false
                // 收起全屏播放器只回迷你条，不暂停播放；除非退出音乐模块或用户手动暂停
                // 播放器关闭后把焦点交给迷你条，避免焦点悬空
                miniBarActive = true
                uiScope.launch {
                    delay(50)
                    requestFocusWithRetry(miniBarRequester, attempts = 24)
                }
            }
            // 榜单页焦点在曲目列表：返回键不离开页面，直接回到顶部并聚焦「播放全部」
            // MV 榜没有「播放全部」，已在顶部（第 0 行）时直接落到下方分支退出榜单
            view == MusicView.CHART && chartRowFocused &&
                !(chart?.isMv == true && chartAtTop) -> {
                chartRowFocused = false
                chartBackToHeaderTick++
            }
            view != MusicView.HOME -> {
                // 从榜单返回时回到进入前的那张榜单卡片；从搜索返回时回到顶部搜索入口
                val leavingChart = view == MusicView.CHART
                val topId = if (leavingChart) openedRankTopId else null
                chartRowFocused = false
                chartAtTop = false
                view = MusicView.HOME
                keyboard?.hide()
                uiScope.launch {
                    delay(120)
                    val restored = if (leavingChart) {
                        val rankRequester = topId?.let { rankRequesters[it] }
                        rankRequester?.let { requestFocusWithRetry(it, attempts = 12) } == true
                    } else false
                    if (!restored) {
                        // 搜索入口固定在首页顶部，两列滚下去后先滚回顶部再落焦
                        anchoredHomeIndex = -1
                        anchoredMvIndex = -1
                        anchoredRightIndex = -1
                        homeFollower.cancel()
                        homeMvFollower.cancel()
                        homeRightFollower.cancel()
                        runCatching {
                            homeListState.scrollToItem(0)
                            homeMvState.scrollToItem(0)
                            homeOuterState.scrollToItem(0)
                            homePlaylistState.scrollToItem(0)
                            homeRightState.scrollToItem(0)
                        }
                        delay(50)
                        homeAtTop = false
                        searchEntryFocused = false
                        // 从搜索页返回时收起软键盘会触发窗口失焦/回焦：Compose 内部焦点节点与
                        // interactionSource 的高亮状态可能不同步（按确定键能进搜索但边框不亮，
                        // 或焦点落到默认首卡但没有高亮）。先强制清焦点再抢焦，并在软键盘收起
                        // 期间持续确认高亮，发现被清掉就补回；用户一旦用方向键离开顶部即停止。
                        suspend fun focusHomeSearchEntry() {
                            if (searchEntryFocused) return
                            runCatching { musicFocusManager.clearFocus(force = true) }
                            requestFocusWithRetry(searchEntryRequester, attempts = 1)
                        }
                        var focusListener: ViewTreeObserver.OnWindowFocusChangeListener? = null
                        if (!leavingChart) {
                            focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasWindowFocus ->
                                if (hasWindowFocus) {
                                    uiScope.launch {
                                        delay(40)
                                        if (homeAtTop) focusHomeSearchEntry()
                                    }
                                }
                            }
                            musicRootView.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
                        }
                        try {
                            var stable = 0
                            var everFocused = false
                            repeat(20) {
                                // 还没成功落焦前不因 homeAtTop=false 提前退出；一旦用户之后
                                // 用方向键离开顶部（homeAtTop 置 false）就立刻停止补抢
                                if (everFocused && !homeAtTop) return@launch
                                focusHomeSearchEntry()
                                delay(80)
                                stable = if (searchEntryFocused) stable + 1 else 0
                                if (stable >= 4) return@launch
                                if (searchEntryFocused) everFocused = true
                            }
                        } finally {
                            focusListener?.let {
                                musicRootView.viewTreeObserver.removeOnWindowFocusChangeListener(it)
                            }
                        }
                    }
                }
            }
            // 首页滚动条在下面或焦点在下方：返回先把列表和焦点一起带回最上面的搜索入口，
            // 再按一次返回才弹出退出确认
            view == MusicView.HOME && (homeScrolledDown() || !homeAtTop) -> {
                homeAtTop = true
                anchoredHomeIndex = -1
                anchoredMvIndex = -1
                anchoredRightIndex = -1
                homeFollower.cancel()
                homeMvFollower.cancel()
                homeRightFollower.cancel()
                uiScope.launch {
                    runCatching {
                        homeListState.animateScrollToItem(0)
                        homeMvState.animateScrollToItem(0)
                        homeOuterState.animateScrollToItem(0)
                        homePlaylistState.animateScrollToItem(0)
                        homeRightState.animateScrollToItem(0)
                    }
                    delay(60)
                    requestFocusWithRetry(searchEntryRequester, attempts = 16, intervalMs = 50)
                }
            }
            exitConfirm -> { persistMusicState(); manager.pause(); onBack() }
            else -> {
                exitConfirm = true
                keyboard?.hide()
            }
        }
    }
    // MV 页面有自己的返回处理，避免同一次返回键既退出 MV 又收起全屏播放器
    BackHandler(enabled = !mvVisible) { handleBack() }

    // 播放器监听：顶层常驻，关闭播放器后自动下一首 / 报错 / 播放状态仍然生效
    DisposableEffect(manager) {
        val raw = manager.addListener(object : PlayerListener {
            override fun onPlayStateChanged(playing: Boolean) {
                isPlaying = playing
                // 已经真正在出声时清掉残留的解析/播放失败提示（例如快速切歌时上一首的失败回包晚到）
                if (playing && source != null && error != null) error = null
            }
            override fun onBufferingChanged(buffering: Boolean) {
                if (!buffering) resolving = false
            }
            override fun onPlaybackEnded() {
                if (playMode == PlayMode.SINGLE_LOOP) {
                    // 单曲循环：同一首从头重播
                    manager.seekToStart()
                    manager.play()
                } else if (playlist.size > 1) {
                    // 列表循环 / 随机播放：move 内部按当前模式取下一首
                    move(1)
                } else {
                    manager.seekToStart()
                    manager.play()
                }
            }
            override fun onError(message: String) {
                error = "播放失败：$message"
                resolving = false
            }
        })
        onDispose {
            manager.removeListener(raw)
            manager.release()
        }
    }

    // 顶部标题/榜单加载（新歌速递只需前 20 首 + 榜单概览 + 推荐歌单 + 精选MV 并行请求，缩短首屏等待）
    LaunchedEffect(homeReloadTick) {
        homeLoading = true
        coroutineScope {
            val chartRequest = async { runCatching { repository.chart(27, maxSongs = 20) }.getOrNull() }
            val rankRequest = async { runCatching { repository.topList() }.getOrNull() }
            val playlistRequest = async { runCatching { repository.recommendPlaylists(20) }.getOrNull() }
            val mvRequest = async { runCatching { repository.recommendMvs(30) }.getOrNull() }
            newSongs = chartRequest.await()?.songs.orEmpty()
            ranks = rankRequest.await().orEmpty()
            playlists = playlistRequest.await().orEmpty()
            mvs = mvRequest.await().orEmpty()
        }
        homeLoaded = true
        homeLoading = false
    }

    // 搜索：输入防抖后请求（PC 搜索接口，comm 已在仓库修正）
    LaunchedEffect(keyword.text, view) {
        if (view != MusicView.SEARCH) return@LaunchedEffect
        val kw = keyword.text.trim()
        if (kw.isBlank()) {
            searchResults = emptyList()
            searchLoading = false
            return@LaunchedEffect
        }
        searchLoading = true
        delay(380)
        searchResults = runCatching { repository.search(kw) }.getOrElse { emptyList() }
        searchLoading = false
    }

    // 榜单详情加载（真实全部曲目 + 补全封面/专辑/时长）
    LaunchedEffect(view, chartTopId, chartReloadTick) {
        if (view != MusicView.CHART) return@LaunchedEffect
        chartLoading = true
        chart = null
        val res = runCatching { repository.chart(chartTopId) }.getOrNull()
        chart = res
        chartLoading = false
    }

    // 专辑 / 歌手详情加载
    LaunchedEffect(catalogTarget) {
        val target = catalogTarget ?: return@LaunchedEffect
        catalogLoading = true
        catalog = null
        catalogError = null
        val res = runCatching {
            when {
                target.isPlaylist -> repository.playlistDetail(target.mid, target.title, target.subtitle)
                target.isSinger -> repository.singerDetail(target.mid)
                else -> repository.albumDetail(target.mid)
            }
        }.getOrNull()
        catalog = res
        catalogError = if (res == null) "加载失败，请稍后重试" else null
        catalogLoading = false
    }

    // 进入专辑 / 歌手详情页：落焦「播放全部 / 播放热门」
    LaunchedEffect(catalogTarget, catalogLoading, catalog?.mid) {
        if (catalogTarget == null || catalogLoading) return@LaunchedEffect
        if (catalog != null && !catalog!!.songs.isEmpty()) {
            delay(60)
            requestFocusWithRetry(catalogActionRequester, attempts = 12, intervalMs = 50)
        }
    }

    // 进入搜索页：输入框落焦并拉起软键盘（TV 上聚焦输入框不会自动弹 IME）
    LaunchedEffect(view) {
        if (view == MusicView.SEARCH) {
            delay(180)
            if (requestFocusWithRetry(searchInputRequester, attempts = 8, intervalMs = 60)) {
                delay(100)
                keyboard?.show()
            }
        }
    }

    // 进入榜单页：加载完成后把焦点落到「播放全部」（MV 榜没有该按钮，落到第一行）
    LaunchedEffect(view, chartLoading, chart?.topId) {
        if (view == MusicView.CHART && !chartLoading) {
            if (!chart?.songs.isNullOrEmpty()) {
                delay(60)
                if (chart?.isMv == true) {
                    if (!requestFocusWithRetry(chartRequester(0), attempts = 12, intervalMs = 50)) {
                        requestFocusWithRetry(playAllRequester, attempts = 8, intervalMs = 50)
                    }
                } else {
                    requestFocusWithRetry(playAllRequester, attempts = 10, intervalMs = 60)
                }
            } else if (chart != null) {
                delay(120)
                runCatching { chartRetryRequester.requestFocus() }
            }
        }
    }

    // 首页为空（加载失败）：焦点落到重试按钮
    LaunchedEffect(homeLoading, homeLoaded, view) {
        if (view == MusicView.HOME && homeLoaded && !homeLoading &&
            newSongs.isEmpty() && ranks.isEmpty() && playlists.isEmpty() && mvs.isEmpty()
        ) {
            delay(150)
            runCatching { retryRequester.requestFocus() }
        }
    }

    // 进入音乐模块：恢复上次退出时的歌曲/队列/进度（与类似浏览器的续播）
    // 无论上次是否在播放，进入模块后都不自动播放：只展示迷你条与保存的进度，
    // 按播放（确定键/播放键）后才解析音源并从保存位置续播
    LaunchedEffect(Unit) {
        if (currentTrack != null) return@LaunchedEffect
        val saved = runCatching { store.loadMusicPlayback() }.getOrNull() ?: return@LaunchedEffect
        resumeHold = true
        playIntent = false
        resumePositionMs = saved.positionMs.coerceAtLeast(0L)
        positionState.value = saved.positionMs.coerceAtLeast(0L)
        durationState.value = saved.durationMs.coerceAtLeast(0L)
        playlist = saved.playlist
        currentIndex = saved.index
    }

    // 切歌：加载歌词 + 解析播放地址 + 起播
    // 恢复暂停态（resumeHold）只加载歌词并按保存进度高亮，不解析音源、不发声
    LaunchedEffect(currentTrack?.id, resolveTry, resumeHold) {
        val track = currentTrack
        if (track == null) {
            lyrics = emptyList(); source = null; error = null; resolving = false
            return@LaunchedEffect
        }
        // 队列/索引落盘（恢复暂停态也会写一次，内容不变只更新索引）
        runCatching { store.saveMusicQueue(playlist, currentIndex) }
        error = null
        source = null
        lyrics = emptyList()
        // 无论走切歌、重试还是恢复，都先停掉正在播的旧音频，等新音源解析完再起播
        runCatching { manager.stop() }
        if (resumeHold) {
            resolving = false
            launch { lyrics = runCatching { repository.lyrics(track) }.getOrElse { emptyList() } }
            return@LaunchedEffect
        }
        // 记录本次解析对应的状态快照：快速切歌时旧请求的失败回包可能晚于新歌起播，
        // 写 error 前先核对仍是同一首/同一次尝试，避免还没开始播的旧错误盖到正在播放的新歌上
        val tryAtStart = resolveTry
        val holdAtStart = resumeHold
        val trackId = track.id
        resolving = true
        // 有保存的续播位置时从该处起播；正常切歌为 0
        val startAt = resumePositionMs.coerceAtLeast(0L)
        positionState.value = startAt
        if (startAt <= 0L) durationState.value = 0L
        launch { lyrics = runCatching { repository.lyrics(track) }.getOrElse { emptyList() } }
        val resolved = runCatching { repository.resolve(track) }.getOrNull()
        if (currentTrack?.id != trackId || resolveTry != tryAtStart || resumeHold != holdAtStart) {
            return@LaunchedEffect
        }
        if (resolved == null) {
            error = "未能获取播放地址，请按确定键重试"
            resolving = false
            return@LaunchedEffect
        }
        source = resolved
        playIntent = true
        manager.play(resolved.url, startAt)
        resumePositionMs = 0L
    }

    // 进度轮询：迷你条歌词、进度条、播放器时间共用这一份响应式状态；
    // 已解析音源才更新，每秒落盘一次进度，下次进音乐模块可续播（恢复暂停态保留保存值）
    LaunchedEffect(currentTrack?.id, resumeHold) {
        if (currentTrack == null || resumeHold) return@LaunchedEffect
        var lastSavedAt = 0L
        while (true) {
            if (source != null) {
                positionState.value = manager.currentPositionMs
                durationState.value = manager.durationMs
                val now = System.currentTimeMillis()
                if (now - lastSavedAt >= 1000L) {
                    lastSavedAt = now
                    runCatching { store.saveMusicProgress(positionState.value, durationState.value) }
                }
            }
            delay(350)
        }
    }

    // MV 地址解析：按 vid 请求 QQ 音乐 GetMvUrls，结果缓存于 repository
    LaunchedEffect(mvVisible, mvTrack?.mvVid) {
        if (!mvVisible) return@LaunchedEffect
        val vid = mvTrack?.mvVid.orEmpty()
        if (vid.isBlank()) {
            mvLoading = false
            mvError = "该歌曲没有MV"
            return@LaunchedEffect
        }
        mvLoading = true
        mvError = null
        mvUrl = null
        val resolved = runCatching { repository.mvUrl(vid) }.getOrNull()
        mvUrl = resolved
        mvLoading = false
        if (resolved.isNullOrBlank()) mvError = "无法获取MV播放地址"
    }

    // 播放/暂停意图变化时落盘：下次进模块保持同样的续播状态。
    // 用 playIntent 而非 isPlaying，避免退出模块时的自动暂停把「正在播放」误存为暂停；
    // 恢复暂停态（resumeHold）固定保存为暂停
    LaunchedEffect(playIntent, resumeHold, currentIndex, currentTrack?.id) {
        if (currentIndex < 0 || currentTrack == null) return@LaunchedEffect
        runCatching { store.saveMusicPlaying(if (resumeHold) false else playIntent) }
    }

    // 离开模块（正常退出或被上层销毁）兜底保存一次最新状态
    val persistLatest by rememberUpdatedState { persistMusicState() }
    DisposableEffect(Unit) {
        onDispose { runCatching { persistLatest() } }
    }

    LaunchedEffect(message) {
        if (message != null) { delay(2600); message = null }
    }
    LaunchedEffect(exitConfirm) {
        if (exitConfirm) { delay(2000); exitConfirm = false }
    }
    // 迷你条隐藏（进入播放器/无播放/不可显示迷你条的详情页）时复位焦点计数，避免反复进出后计数残留
    LaunchedEffect(miniStripAllowed) {
        if (!miniStripAllowed) {
            miniFocusCount[0] = 0
            miniBarActive = false
        }
    }

    Box(
        modifier.fillMaxSize()
            // 退出提示期间按任意非返回键视为继续操作（立刻撤掉提示）；
            // 返回键不在这里清除，否则第二次返回会先被清掉提示、又变成重新提示，永远退不出去
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = event.nativeKeyEvent.keyCode
                if (exitConfirm) {
                    if (code != KeyEvent.KEYCODE_BACK) exitConfirm = false
                    return@onPreviewKeyEvent false
                }
                // 遥控器菜单键：随时把焦点交给底部迷你条，不用一路翻到列表最后一行
                if (code == KeyEvent.KEYCODE_MENU && miniStripAllowed) {
                    focusMiniBar()
                    return@onPreviewKeyEvent true
                }
                false
            }
    ) {
        // 与视频模块一致的纯代码影院氛围底图（不使用图片资源）
        CinemaBackdrop(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))

        // 第二段：全屏播放器的底托盘从屏幕下沿向上展开铺满（顶部圆角随展开收平）；
        // 动画只驱动 graphicsLayer 的平移/透明度，不在组合期读取进度，避免每帧重组整页
        if (playerMounted && currentTrack != null) {
            val trayShape = remember { RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp) }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val reveal = ((playerTransition.value - 0.5f) / 0.5f).coerceIn(0f, 1f)
                        translationY = size.height * (1f - reveal)
                        shape = trayShape
                        clip = true
                        alpha = if (reveal > 0f) 1f else 0f
                    }
                    .background(Color(0xFF07070B)),
            ) {
                // 升起时给顶边一道主题色流光，落定后淡出
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp)
                        .graphicsLayer {
                            val settle = ((playerTransition.value - 0.5f) / 0.5f).coerceIn(0f, 1f)
                            alpha = (0.55f * (1f - settle)).coerceIn(0f, 1f)
                        }
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Accent,
                                    AccentEnd.copy(alpha = 0.7f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
            }
        }

        // 横向边距由各页面自己处理：首页新歌速递 LazyRow 需要铺满整屏，多出的 gutter 用来容纳焦点放大
        Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
            Box(
                Modifier.fillMaxWidth().weight(1f)
                    // 没有迷你条时底部补上与顶部对称的留白，列表焦点居中时上下边距才一致
                    .padding(bottom = if (miniStripAllowed) 0.dp else 16.dp)
                    // 迷你条收走阶段页面内容淡出，随后全屏托盘从底部升起（lambda 内读取，不重组）
                    .graphicsLayer { alpha = (1f - playerTransition.value * 2f).coerceIn(0f, 1f) },
            ) {
                when (view) {
                    MusicView.HOME -> MusicHomeView(
                        loading = homeLoading,
                        playlists = playlists,
                        newSongs = newSongs,
                        mvs = mvs,
                        ranks = ranks,
                        currentIndex = currentIndex,
                        homeListState = homeListState,
                        homeMvState = homeMvState,
                        homeOuterState = homeOuterState,
                        homeRightState = homeRightState,
                        playlistRowState = homePlaylistState,
                        searchEntryRequester = searchEntryRequester,
                        playlistRequester = { playlist -> playlistRequester(playlist) },
                        newRequester = { index -> newSongRequester(index) },
                        mvRequester = { index -> mvRequester(index) },
                        retryRequester = retryRequester,
                        rankRequester = { topId -> rankRequesters.getOrPut(topId) { FocusRequester() } },
                        onBottomReached = { focusMiniBar() },
                        onReload = { homeReloadTick++ },
                        onPlayNew = { index -> playIn(newSongs, index) },
                        onOpenMv = { index, mv -> openMv(mv.toTrack(), fromHomeIndex = index) },
                        onOpenPlaylist = { playlist -> openPlaylist(playlist) },
                        onOpenRank = { rank ->
                            openedRankTopId = rank.topId
                            chartTopId = rank.topId
                            chartTitle = rank.title
                            chartRowFocused = false
                            chartAtTop = false
                            chartBackToHeaderTick = 0
                            view = MusicView.CHART
                        },
                        onRowFocused = { side, section, index, top ->
                            onHomeFocused(side, section, index, top)
                            if (top) {
                                if (side == 0) topScroll.scrollToTop() else homeRightTop.scrollToTop()
                            }
                        },
                        onRetryFocused = {
                            homeAtTop = false
                            homeFocusedSide = 0
                            homeFocusedSection = 0
                        },
                        searchEntry = {
                            MusicSearchEntry(
                                isFocusTarget = !homeFocusRequested,
                                requester = searchEntryRequester,
                                onFocused = {
                                    homeFocusRequested = true
                                    homeAtTop = true
                                    searchEntryFocused = true
                                    anchoredHomeIndex = -1
                                    anchoredMvIndex = -1
                                    anchoredRightIndex = -1
                                    homeFollower.cancel()
                                    homeMvFollower.cancel()
                                    homeRightFollower.cancel()
                                    topScroll.scrollToTop()
                                    homeRightTop.scrollToTop()
                                    // 回到搜索框时歌单横向滚动也复位到最左，按下键才能直接落到第一张
                                    uiScope.launch {
                                        runCatching {
                                            homePlaylistState.animateScrollToItem(0)
                                            homeMvState.animateScrollToItem(0)
                                            homeOuterState.animateScrollToItem(0)
                                        }
                                    }
                                },
                                onLostFocus = { searchEntryFocused = false },
                                onUpKey = {
                                    topScroll.scrollToTop()
                                    homeRightTop.scrollToTop()
                                    uiScope.launch {
                                        runCatching {
                                            homePlaylistState.animateScrollToItem(0)
                                            homeOuterState.animateScrollToItem(0)
                                        }
                                    }
                                },
                                // 按下键直达左列第一张推荐歌单卡片（无歌单则落到新歌 / 精选MV / 排行榜首卡）
                                onDownKey = {
                                    uiScope.launch {
                                        val firstPlaylist = playlists.firstOrNull()
                                        if (firstPlaylist != null) {
                                            runCatching { homeListState.scrollToItem(0) }
                                            runCatching { homeOuterState.scrollToItem(0) }
                                            runCatching { homePlaylistState.scrollToItem(0) }
                                            delay(20)
                                            if (requestFocusWithRetry(playlistRequester(firstPlaylist), attempts = 12, intervalMs = 40)) {
                                                return@launch
                                            }
                                        }
                                        if (newSongs.isNotEmpty()) {
                                            val newSectionIndex = if (playlists.isNotEmpty()) 1 else 0
                                            runCatching { homeListState.scrollToItem(0) }
                                            runCatching { homeOuterState.scrollToItem(newSectionIndex) }
                                            delay(20)
                                            if (requestFocusWithRetry(firstItemRequester, attempts = 12, intervalMs = 40)) {
                                                return@launch
                                            }
                                        }
                                        if (mvs.isNotEmpty()) {
                                            val mvSectionIndex = (if (playlists.isNotEmpty()) 1 else 0) +
                                                (if (newSongs.isNotEmpty()) 1 else 0)
                                            runCatching { homeMvState.scrollToItem(0) }
                                            runCatching { homeOuterState.scrollToItem(mvSectionIndex) }
                                            delay(20)
                                            if (requestFocusWithRetry(mvRequester(0), attempts = 12, intervalMs = 40)) {
                                                return@launch
                                            }
                                        }
                                        ranks.firstOrNull()?.topId?.let { topId ->
                                            rankRequesters[topId]?.let {
                                                requestFocusWithRetry(it, attempts = 8, intervalMs = 40)
                                            }
                                        }
                                    }
                                },
                                onClick = {
                                    keyword = TextFieldValue("")
                                    searchResults = emptyList()
                                    openedRankTopId = null
                                    view = MusicView.SEARCH
                                },
                            )
                        },
                    )
                    MusicView.SEARCH -> MusicSearchView(
                        keyword = keyword,
                        onKeywordChange = { keyword = it },
                        loading = searchLoading,
                        songs = searchResults,
                        hasMiniPlayer = currentIndex >= 0,
                        isActive = view == MusicView.SEARCH,
                        inputRequester = searchInputRequester,
                        listState = searchListState,
                        rowRequester = { index -> searchRequester(index) },
                        onPlay = { playIn(searchResults, it) },
                        onBottomReached = { focusMiniBar() },
                        playingId = currentTrack?.id,
                    )
                    MusicView.CHART -> MusicChartView(
                        title = chart?.title?.ifBlank { chartTitle } ?: chartTitle,
                        coverUrl = ranks.firstOrNull { it.topId == chartTopId }?.coverUrl.orEmpty(),
                        chart = chart,
                        loading = chartLoading,
                        hasMiniPlayer = currentIndex >= 0,
                        playAllRequester = playAllRequester,
                        retryRequester = chartRetryRequester,
                        listState = chartListState,
                        rowRequester = { index -> chartRequester(index) },
                        backToHeaderTick = chartBackToHeaderTick,
                        onPlayAllFocused = { chartRowFocused = false; chartAtTop = true },
                        onRowFocused = { index -> chartRowFocused = true; chartAtTop = index == 0 },
                        onRetry = { chartReloadTick++ },
                        onPlayAll = { chart?.songs?.let { playIn(it, 0) } },
                        onPlay = { list, index -> playIn(list, index) },
                        onOpenMv = { track -> openMv(track) },
                        onBottomReached = { focusMiniBar() },
                        playingId = currentTrack?.id,
                    )
                }
                message?.let { msg ->
                    Text(msg, color = Accent, fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
                }
            }

        }

        // 歌单详情：从首页歌单卡进入的全屏子页面，置于迷你条之下，让迷你条浮在其上继续显示
        if (catalogTarget != null && !catalogAsDrawer) {
            val target = catalogTarget
            MusicCatalogView(
                page = catalog,
                loading = catalogLoading,
                error = catalogError,
                listState = catalogListState,
                actionRequester = catalogActionRequester,
                rowRequester = { index -> catalogRowRequesters.getOrPut(index) { FocusRequester() } },
                backToHeaderTick = catalogBackToHeaderTick,
                onBackToHeader = { catalogRowFocused = false },
                onRowFocused = { catalogRowFocused = true },
                onPlayAll = { catalog?.songs?.let { onCatalogPlay(it, 0) } },
                onPlay = { list, index -> onCatalogPlay(list, index) },
                onOpenSinger = {
                    val mid = catalog?.singerMid.orEmpty()
                    val name = target?.subtitle.orEmpty()
                    if (mid.isNotBlank()) {
                        openCatalog(
                            MusicCatalogTarget(true, mid, name, ""),
                            fromPlayer = catalogFromPlayer,
                            asDrawer = catalogAsDrawer,
                        )
                    }
                },
                playingId = currentTrack?.id,
                bottomInset = 0.dp,
                bottomSpacer = if (miniStripAllowed) 90.dp else 14.dp,
                onBottomReached = if (miniStripAllowed) ({ focusMiniBar() }) else null,
                focusEnabled = !playerVisible && !mvVisible && !catalogAsDrawer,
            )
        }

        // 底部渐变遮罩：迷你胶囊浮在页面内容之上，而不是占位的固定页脚（进度在 lambda 内读取，不重组）
        if (miniStripAllowed) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp)
                    .graphicsLayer {
                        val miniHide = (playerTransition.value / 0.5f).coerceIn(0f, 1f)
                        alpha = (1f - miniHide) * 0.9f
                    }
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.52f)))),
            )
        }

        // 底部迷你播放器：悬浮胶囊浮在页面内容之上，距屏幕底边留出间距；列表滚动到胶囊后方。
        // 焦点模型：默认「整体胶囊」获焦（整个胶囊描边 + 放大），整体态左右键进入按钮；
        // 按钮间左右切换，走到最左/最右再按左右回到整体态；整体态确定键进入全屏；
        // 任何迷你条焦点按上键回到当前列表视野内最下面的节点，按下键无响应。
            if (miniStripAllowed) {
                val current = currentTrack
            // 第一段：迷你条整体向下滑出屏幕并淡出；收起时带一点回弹从下方滑入
            // 位移/透明度/缩放全部在 graphicsLayer lambda 内读取进度，动画只更新绘制层
            val miniBlurPx = with(LocalDensity.current) { 3.dp.toPx() }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
                    .graphicsLayer {
                        val miniHide = playerTransition.value / 0.5f
                        translationY = 90.dp.toPx() * miniHide
                        // 滑出前半程保持较高不透明度，让「向下收走」的动作清楚可见
                        alpha = (1f - miniHide * miniHide).coerceIn(0f, 1f)
                        val s = 1f - 0.06f * miniHide
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = true, rightBoundary = true,
                    upBoundary = false, downBoundary = false,
                    requester = miniBarRequester,
                    canFocusEnabled = miniCanFocus,
                    tapEnabled = false,
                    onFocused = { onMiniBarItemFocused() },
                    onLostFocus = { onMiniBarItemBlurred() },
                    onClick = { playerVisible = true },
                    onLeftKey = { runCatching { miniExpandRequester.requestFocus() } },
                    onRightKey = { runCatching { miniPrevRequester.requestFocus() } },
                    onUpKey = { focusBottomVisible() },
                    onDownKey = {},
                    shape = NovaDimens.ShapeAction,
                    backgroundColor = Color.Transparent,
                    focusedBackgroundColor = Color.Transparent,
                    restingBorder = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f)),
                    ),
                    focusBorderWidth = 2.5.dp,
                    focusScale = TvFocus.SCALE_MINI_PLAYER,
                    modifier = Modifier.height(60.dp).fillMaxWidth(),
                ) { active ->
                    Box(Modifier.fillMaxSize().background(SurfaceLight)) {
                        // 用当前歌曲封面做胶囊背景：切歌时双缓冲交叉淡化，模糊压暗后透出专辑色调
                        MiniPlayerBackdrop(
                            coverUrl = current.coverUrl,
                            active = active,
                            blurPx = miniBlurPx,
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.58f),
                                        Color.Black.copy(alpha = 0.46f),
                                        Color.Black.copy(alpha = 0.50f),
                                    )
                                )
                            ),
                        )
                        if (active) {
                            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.05f)))
                        }
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 左侧内容区：封面 + 歌曲信息 + 歌词，整块高 40dp；
                        // 进度条贴该区域底边（与封面下边对齐），铺满到右侧按钮前
                        Box(Modifier.weight(1f).height(40.dp)) {
                            Crossfade(
                                targetState = current.coverUrl,
                                animationSpec = tween(420, easing = FastOutSlowInEasing),
                                label = "mini_cover",
                            ) { url ->
                                MusicCover(
                                    url = url,
                                    modifier = Modifier.size(40.dp).align(Alignment.CenterStart),
                                    shape = RoundedCornerShape(6.dp),
                                    iconSize = 17.dp,
                                )
                            }
                            Row(
                                Modifier.align(Alignment.CenterStart).fillMaxWidth().height(40.dp).padding(start = 50.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 文字列自上而下：歌名贴顶、歌手居中、底部留位给进度条。
                                // 去掉字体默认上下留白（includeFontPadding=false），行高等于字号，
                                // 这样歌名行框顶边与封面上边齐平，三段在 40dp 内等高间隙分布。
                                val titleStyle = TextStyle(
                                    color = OnSurface,
                                    fontSize = 13.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        LineHeightStyle.Alignment.Center,
                                        LineHeightStyle.Trim.None,
                                    ),
                                )
                                val artistStyle = TextStyle(
                                    color = OnSurface.copy(alpha = 0.82f),
                                    fontSize = 11.sp,
                                    lineHeight = 11.sp,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        LineHeightStyle.Alignment.Center,
                                        LineHeightStyle.Trim.None,
                                    ),
                                )
                                Column(
                                    Modifier.width(130.dp).fillMaxHeight(),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    // 字体基线自带约 3.5dp 顶部留白，上移后字形顶部才与封面上边齐平，
                                    // 同时让歌名/歌手/进度条三段的视觉间距相等
                                    Text(
                                        text = current.title,
                                        style = titleStyle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.offset(y = (-3.5).dp),
                                    )
                                    Text(
                                        text = current.artist,
                                        style = artistStyle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.offset(y = (-3.5).dp),
                                    )
                                    Spacer(Modifier.height(2.5.dp))
                                }
                                // 歌词文本单独下沉为小组件：进度每 350ms 更新时只重算这一行，
                                // 不牵动整个迷你条乃至音乐页重组
                                MiniLyricText(
                                    lyrics = lyrics,
                                    positionState = positionState,
                                    fallback = "${current.title} - ${current.artist}",
                                    // 左侧信息区到胶囊右缘、右侧按钮区到胶囊右缘的留白宽度不同，
                                    // 右侧多补 30dp（加原本 12dp 横向内距）使歌词区域相对整个胶囊对称居中，
                                    // 与屏幕分辨率/宽度无关
                                    modifier = Modifier.weight(1f)
                                        .padding(start = 12.dp, end = 42.dp),
                                )
                            }
                            Box(
                                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 50.dp).height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.14f)),
                            ) {
                                MiniProgressFill(positionState, durationState)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        MiniIconButton(
                            iconRes = R.drawable.ic_skip_back,
                            contentDescription = "上一首",
                            requester = miniPrevRequester,
                            canFocusEnabled = miniCanFocus,
                            onFocused = { onMiniBarItemFocused() },
                            onLostFocus = { onMiniBarItemBlurred() },
                            onLeftKey = { runCatching { miniBarRequester.requestFocus() } },
                            onRightKey = { runCatching { miniPlayRequester.requestFocus() } },
                            onUpKey = { focusBottomVisible() },
                            onDownKey = {},
                        ) { move(-1) }
                        Spacer(Modifier.width(4.dp))
                        MiniIconButton(
                            iconRes = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_rounded,
                            contentDescription = if (isPlaying) "暂停" else "播放",
                            primary = true,
                            requester = miniPlayRequester,
                            canFocusEnabled = miniCanFocus,
                            onFocused = { onMiniBarItemFocused() },
                            onLostFocus = { onMiniBarItemBlurred() },
                            onLeftKey = { runCatching { miniPrevRequester.requestFocus() } },
                            onRightKey = { runCatching { miniNextRequester.requestFocus() } },
                            onUpKey = { focusBottomVisible() },
                            onDownKey = {},
                        ) { togglePlay() }
                        Spacer(Modifier.width(4.dp))
                        MiniIconButton(
                            iconRes = R.drawable.ic_skip_forward,
                            contentDescription = "下一首",
                            requester = miniNextRequester,
                            canFocusEnabled = miniCanFocus,
                            onFocused = { onMiniBarItemFocused() },
                            onLostFocus = { onMiniBarItemBlurred() },
                            onLeftKey = { runCatching { miniPlayRequester.requestFocus() } },
                            onRightKey = { runCatching { miniExpandRequester.requestFocus() } },
                            onUpKey = { focusBottomVisible() },
                            onDownKey = {},
                        ) { move(1) }
                        Spacer(Modifier.width(4.dp))
                        MiniIconButton(
                            iconRes = R.drawable.ic_chevron_up,
                            contentDescription = "展开播放器",
                            requester = miniExpandRequester,
                            canFocusEnabled = miniCanFocus,
                            onFocused = { onMiniBarItemFocused() },
                            onLostFocus = { onMiniBarItemBlurred() },
                            onLeftKey = { runCatching { miniNextRequester.requestFocus() } },
                            onRightKey = { runCatching { miniBarRequester.requestFocus() } },
                            onUpKey = { focusBottomVisible() },
                            onDownKey = {},
                        ) { playerVisible = true }
                    }
                    }
                }
            }
        }

        // 二次返回提示：与直播页一致的底部黑色胶囊（在迷你条上方浮层显示）
        if (exitConfirm && !playerVisible) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 82.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.76f))
                    .padding(horizontal = 22.dp, vertical = 9.dp),
            ) {
                Text("再按一次退出音乐", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 第二段：全屏播放器内容跟随底托盘从屏幕下沿向上滑入，不压缩内容。
        // 滑入动画只更新 graphicsLayer 的平移（不再每帧整层改 alpha，避免整屏离屏重合成），
        // 也不在组合期读取动画进度，切换期间零重组
        if (playerMounted && currentTrack != null) {
            val playerShape = remember { RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp) }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val reveal = ((playerTransition.value - 0.5f) / 0.5f).coerceIn(0f, 1f)
                        translationY = size.height * (1f - reveal)
                        shape = playerShape
                        clip = true
                        alpha = if (reveal > 0f) 1f else 0f
                    },
            ) {
                val track = currentTrack
                if (track != null) {
                    MusicPlayerView(
                        manager = manager, track = track,
                        queue = playlist, currentIndex = currentIndex,
                        isPlaying = isPlaying,
                        source = source, lyrics = lyrics,
                        positionState = positionState, durationState = durationState,
                        resolving = resolving, error = error,
                        showQueue = showQueue,
                        onToggleQueue = { showQueue = !showQueue },
                        playMode = playMode,
                        onCyclePlayMode = { playMode = playMode.next() },
                        onSelectTrack = { idx ->
                            showQueue = false
                            if (idx == currentIndex) {
                                // 恢复暂停态下选当前曲：等同于按播放，从保存进度继续
                                if (resumeHold) {
                                    resumeHold = false
                                    resolveTry++
                                }
                            } else {
                                resumeHold = false
                                resumePositionMs = 0L
                                currentIndex = idx
                            }
                        },
                        onPlayClick = { togglePlay() },
                        onNext = { move(1) }, onPrev = { move(-1) },
                        onBack = { handleBack() },
                        onPlayMv = { openMv(track) },
                        onOpenAlbum = { openAlbumOf(track) },
                        onOpenSinger = { openSingerOf(track) },
                        queueButtonRequester = queueButtonRequester,
                        modeButtonRequester = modeButtonRequester,
                        playButtonRequester = playButtonRequester,
                        albumButtonRequester = albumButtonRequester,
                        artistButtonRequester = artistButtonRequester,
                        activeState = playerActiveState,
                    )
                }
            }
        }

        // 专辑 / 歌手详情：从左侧滑出的 60% 宽抽屉，叠在全屏播放器上方；
        // 选歌或按返回后收起，焦点回到最初打开的专辑 / 歌手按钮
        if (catalogDrawerMounted && catalogDrawerSnapshot != null) {
            val target = catalogDrawerSnapshot
            Box(
                Modifier.align(Alignment.CenterStart).fillMaxWidth(0.6f).fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
                    .border(
                        1.dp,
                        Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                    )
                    .graphicsLayer {
                        alpha = catalogDrawerAnim.value
                        translationX = -size.width * (1f - catalogDrawerAnim.value)
                    },
            ) {
                MusicCatalogView(
                    page = catalog,
                    loading = catalogLoading,
                    error = catalogError,
                    listState = catalogListState,
                    actionRequester = catalogActionRequester,
                    rowRequester = { index -> catalogRowRequesters.getOrPut(index) { FocusRequester() } },
                    backToHeaderTick = catalogBackToHeaderTick,
                    onBackToHeader = { catalogRowFocused = false },
                    onRowFocused = { catalogRowFocused = true },
                    onPlayAll = { catalog?.songs?.let { onCatalogPlay(it, 0) } },
                    onPlay = { list, index -> onCatalogPlay(list, index) },
                    onOpenSinger = {
                        val mid = catalog?.singerMid.orEmpty()
                        val name = target?.subtitle.orEmpty()
                        if (mid.isNotBlank()) {
                            openCatalog(
                                MusicCatalogTarget(true, mid, name, ""),
                                fromPlayer = catalogFromPlayer,
                                asDrawer = catalogAsDrawer,
                            )
                        }
                    },
                    playingId = currentTrack?.id,
                    focusEnabled = catalogTarget != null && catalogAsDrawer && !mvVisible,
                    solidBackground = true,
                    horizontalLocked = true,
                )
            }
        }

        // MV 全屏播放：置于最上层，返回后恢复音乐播放状态
        if (mvVisible && mvTrack != null) {
            val playingTrack = mvTrack ?: return@Box
            MusicMvView(
                track = playingTrack,
                url = mvUrl,
                loading = mvLoading,
                error = mvError,
                onClose = { closeMv() },
            )
        }
    }
}

@Composable
private fun MusicHomeView(
    loading: Boolean,
    playlists: List<MusicPlaylist>,
    newSongs: List<MusicTrack>,
    mvs: List<MusicMv>,
    ranks: List<MusicRank>,
    currentIndex: Int,
    homeListState: LazyListState,
    homeMvState: LazyListState,
    homeOuterState: LazyListState,
    homeRightState: LazyListState,
    playlistRowState: LazyListState,
    searchEntryRequester: FocusRequester,
    playlistRequester: (MusicPlaylist) -> FocusRequester,
    newRequester: (Int) -> FocusRequester,
    mvRequester: (Int) -> FocusRequester,
    retryRequester: FocusRequester,
    rankRequester: (Int) -> FocusRequester,
    onBottomReached: () -> Unit,
    onReload: () -> Unit,
    onPlayNew: (Int) -> Unit,
    onOpenMv: (Int, MusicMv) -> Unit,
    onOpenPlaylist: (MusicPlaylist) -> Unit,
    onOpenRank: (MusicRank) -> Unit,
    onRowFocused: (side: Int, section: Int, index: Int, top: Boolean) -> Unit,
    onRetryFocused: () -> Unit,
    searchEntry: @Composable () -> Unit,
) {
    val isEmpty = playlists.isEmpty() && newSongs.isEmpty() && mvs.isEmpty() && ranks.isEmpty()
    val groups = remember(ranks) { ranks.groupBy { it.groupName } }
    // 推荐歌单横向滚动条：全部歌单横向排列，焦点移动时平滑滚动并让聚焦卡片横向居中
    val playlistScope = rememberCoroutineScope()
    // 同一时刻只保留一个焦点跳转任务：连按方向键时先取消旧动画/重试，避免旧任务晚到把焦点拽回
    val focusJumpJob = remember { mutableStateOf<Job?>(null) }
    fun launchFocusJump(block: suspend CoroutineScope.() -> Unit) {
        focusJumpJob.value?.cancel()
        focusJumpJob.value = playlistScope.launch(block = block)
    }

    /** 目标区段在外层 LazyColumn 中的 item 下标；-1 表示该区段当前为空 */
    fun outerSectionIndex(section: Int): Int {
        var idx = 0
        if (playlists.isNotEmpty()) {
            if (section == 0) return idx
            idx++
        }
        if (newSongs.isNotEmpty()) {
            if (section == 1) return idx
            idx++
        }
        if (mvs.isNotEmpty() && section == 2) return idx
        return -1
    }

    /**
     * 确保目标区段已在外层视口内并被组合：小高度 TV 设备（如 540dp 视口）下，
     * 相邻区段可能完全在外层屏外，此时目标 FocusRequester 尚未 attach，
     * 而方向键已被当前卡片 onDownKey/onUpKey 消费，不会冒泡触发外层滚动，
     * 必须先由这里主动把外层滚过去，跨区焦点跳转才不会死锁。
     */
    suspend fun ensureOuterSectionVisible(section: Int): Boolean {
        val itemIndex = outerSectionIndex(section)
        if (itemIndex < 0) return false
        if (homeOuterState.layoutInfo.visibleItemsInfo.any { it.index == itemIndex }) return true
        runCatching { homeOuterState.animateScrollToItem(itemIndex) }
        repeat(8) {
            if (homeOuterState.layoutInfo.visibleItemsInfo.any { it.index == itemIndex }) return true
            delay(24)
        }
        // 动画未完成组合时再强制落位一次，保证屏外区段一定被组合出来
        runCatching { homeOuterState.scrollToItem(itemIndex) }
        repeat(6) {
            if (homeOuterState.layoutInfo.visibleItemsInfo.any { it.index == itemIndex }) return true
            delay(24)
        }
        return false
    }

    /** 跨区段跳转统一入口：先滚外层露出目标区段，再滚内层并抢焦 */
    suspend fun jumpToHomeSection(
        section: Int,
        innerState: LazyListState?,
        target: FocusRequester,
        attempts: Int = 20,
        intervalMs: Long = 24,
    ): Boolean {
        if (!ensureOuterSectionVisible(section)) return false
        innerState?.let { runCatching { it.scrollToItem(0) } }
        delay(16)
        return requestFocusWithRetry(target, attempts = attempts, intervalMs = intervalMs)
    }
    fun focusPlaylistAt(index: Int) {
        if (index !in playlists.indices) return
        val target = playlistRequester(playlists[index])
        launchFocusJump {
            var info = playlistRowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            if (info == null) {
                // 目标卡片尚未组合（在屏幕外）：先滚到该项再摆到视口中央
                runCatching { playlistRowState.animateScrollToItem(index) }
                delay(30)
                info = playlistRowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            }
            if (info != null) {
                // 横向居中：把聚焦卡片中心对齐到视口中心（首尾项会自动被滚动边界钳住）
                val layout = playlistRowState.layoutInfo
                val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
                val itemCenter = info.offset + info.size / 2f
                val delta = itemCenter - viewportCenter
                if (abs(delta) > 1f) {
                    runCatching {
                        playlistRowState.animateScrollBy(
                            delta,
                            tween(180, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }
            delay(30)
            requestFocusWithRetry(target, attempts = 12, intervalMs = 30)
        }
    }

    // 记住最近聚焦的推荐歌单卡片下标，从新歌速递按上回到歌单时落回原卡片
    var lastPlaylistIndex by remember { mutableStateOf(0) }

    /** 推荐歌单卡片按↓：正常滚动进「新歌速递」，焦点落到新歌首行对应列卡片 */
    fun focusNewSongs(col: Int) {
        val songs = newSongs.take(21)
        if (songs.isEmpty()) return
        val idx = col.coerceIn(0, minOf(2, songs.lastIndex))
        launchFocusJump {
            jumpToHomeSection(1, homeListState, newRequester(idx))
        }
    }

    /** 新歌首行按↑：正常滚回推荐歌单，焦点落回上次的歌单卡片 */
    fun focusPlaylistFromNew() {
        if (playlists.isEmpty()) return
        val idx = lastPlaylistIndex.coerceIn(0, playlists.lastIndex)
        launchFocusJump {
            jumpToHomeSection(0, null, playlistRequester(playlists[idx]))
        }
    }

    /** 新歌末行按↓：正常滚动进「精选MV」，焦点落到 MV 首行对应列卡片；无 MV 或抢焦失败时兜底进入迷你条 */
    fun focusMvsFromNew(col: Int) {
        val list = mvs.take(30)
        if (list.isEmpty()) {
            if (currentIndex >= 0) onBottomReached()
            return
        }
        val idx = col.coerceIn(0, minOf(4, list.lastIndex))
        launchFocusJump {
            val ok = jumpToHomeSection(2, homeMvState, mvRequester(idx))
            if (!ok && currentIndex >= 0) onBottomReached()
        }
    }

    /** 没有新歌区段时，MV 首行按↑直接回推荐歌单 */
    fun focusPlaylistFromMv() {
        if (playlists.isEmpty()) return
        val idx = lastPlaylistIndex.coerceIn(0, playlists.lastIndex)
        launchFocusJump {
            jumpToHomeSection(0, null, playlistRequester(playlists[idx]))
        }
    }

    /** MV 首行按↑：正常滚回「新歌速递」，焦点落到新歌首行对应列卡片 */
    fun focusNewFromMv(col: Int) {
        val songs = newSongs.take(21)
        if (songs.isEmpty()) {
            focusPlaylistFromMv()
            return
        }
        val idx = col.coerceIn(0, minOf(2, songs.lastIndex))
        launchFocusJump {
            jumpToHomeSection(1, homeListState, newRequester(idx))
        }
    }

    Column(Modifier.fillMaxSize()) {
        // 顶部：左侧品牌 logo + 「音乐 · QQ音乐」，右侧收窄的搜索入口
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicHomeBrand()
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(240.dp)) { searchEntry() }
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            loading && isEmpty -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MusicLoading()
            }
            isEmpty -> Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 70.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("曲库加载失败，请检查网络", color = TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(14.dp))
                MusicRetryButton(
                    requester = retryRequester,
                    onFocused = onRetryFocused,
                    onClick = onReload,
                )
            }
            else -> Box(Modifier.fillMaxWidth().weight(1f)) {
                ManualBringIntoView {
                    Row(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                        // 左列：滚动内容铺满整块高度、延伸到悬浮迷你条下方；
                        // 迷你条空间由列表最底部的留白项统一提供，滚到底时留白上来托住末行
                        BoxWithConstraints(
                            Modifier.weight(1f).fillMaxHeight().padding(end = 10.dp),
                        ) {
                            val miniInset = 4.dp
                            val viewportHeight = (maxHeight - miniInset).coerceAtLeast(0.dp)
                            // 两块高度都设上限（不超过左侧可视区减去标题），内容在各自块内滚动：
                            // 新歌速递限制为 4 行（62dp/行 + 6dp 间距）
                            val maxListHeight = (viewportHeight - 30.dp).coerceAtLeast(62.dp)
                            val newListHeight = minOf(maxListHeight, 62.dp * 4 + 6.dp * 3)
                            // 精选MV限制为 2 行（5 列卡片宽 -> 16:9 封面 + 文字区约 54dp）
                            val mvCoverWidth = ((maxWidth - 8.dp * 4) / 5 - 10.dp).coerceAtLeast(0.dp)
                            val mvRowHeight = mvCoverWidth * 9f / 16f + 54.dp
                            val mvListHeight = minOf(maxListHeight, mvRowHeight * 2 + 6.dp + 2.dp)
                            LazyColumn(
                                state = homeOuterState,
                                modifier = Modifier.fillMaxSize().padding(bottom = miniInset)
                                    // 内层块已到底且无显式跨区出口时，由外层兜底滚动露出下一区段
                                    .verticalFocusFallback(homeOuterState, step = 120.dp),
                            ) {
                                if (playlists.isNotEmpty()) {
                                    item(key = "rec_section") {
                                        Column {
                                            MusicSectionTitle("推荐歌单")
                                            Spacer(Modifier.height(4.dp))
                                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                                val gap = 7.dp
                                                // 固定每屏 5 张的宽度；两侧各 6dp 容纳首/末张聚焦放大，不被横向滚动容器裁切
                                                val rowPad = 6.dp
                                                val cardWidth = (maxWidth - rowPad * 2 - gap * 4) / 5
                                                LazyRow(
                                                    state = playlistRowState,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    contentPadding = PaddingValues(horizontal = rowPad),
                                                    horizontalArrangement = Arrangement.spacedBy(gap),
                                                ) {
                                                    itemsIndexed(
                                                        items = playlists,
                                                        key = { _, pl -> pl.id },
                                                    ) { i, pl ->
                                                        RecommendPlaylistCard(
                                                            playlist = pl,
                                                            requester = playlistRequester(pl),
                                                            leftBoundary = i == 0,
                                                            // 右侧不设边界：最后一张按右键显式跳到排行榜
                                                            rightBoundary = false,
                                                            onFocused = {
                                                                lastPlaylistIndex = i
                                                                onRowFocused(0, 0, i, true)
                                                            },
                                                            onDownKey = when {
                                                                newSongs.isNotEmpty() -> {
                                                                    { focusNewSongs((i * 3 / 5).coerceIn(0, 2)) }
                                                                }
                                                                mvs.isNotEmpty() -> {
                                                                    { focusMvsFromNew(i.coerceIn(0, 4)) }
                                                                }
                                                                else -> null
                                                            },
                                                            onClick = { onOpenPlaylist(pl) },
                                                            modifier = Modifier.width(cardWidth),
                                                            onLeftKey = if (i > 0) {
                                                                { focusPlaylistAt(i - 1) }
                                                            } else null,
                                                            onRightKey = {
                                                                if (i < playlists.lastIndex) {
                                                                    focusPlaylistAt(i + 1)
                                                                } else {
                                                                    // 最后一张再往右：焦点进入右列排行榜顶部
                                                                    val firstRank = ranks.firstOrNull()
                                                                    if (firstRank != null) {
                                                                        launchFocusJump {
                                                                            runCatching { homeRightState.scrollToItem(0) }
                                                                            delay(30)
                                                                            requestFocusWithRetry(
                                                                                rankRequester(firstRank.topId),
                                                                                attempts = 12,
                                                                                intervalMs = 30,
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(6.dp))
                                        }
                                    }
                                }
                                if (newSongs.isNotEmpty()) {
                                    item(key = "new_section") {
                                        Column {
                                            Box(
                                                Modifier.fillMaxWidth().height(26.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                MusicSectionTitle("新歌速递")
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            LazyColumn(
                                                state = homeListState,
                                                modifier = Modifier.fillMaxWidth().height(newListHeight)
                                                    .verticalFocusFallback(homeListState),
                                                contentPadding = PaddingValues(bottom = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                val rowSongs = newSongs.take(21)
                                                val rows = rowSongs.chunked(3)
                                                rows.forEachIndexed { ri, trio ->
                                                    item(key = "new_row_$ri") {
                                                        Row(
                                                            Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        ) {
                                                            trio.forEachIndexed { ci, song ->
                                                                val songIndex = ri * 3 + ci
                                                                NewSongCompactRow(
                                                                    song = song,
                                                                    requester = newRequester(songIndex),
                                                                    leftBoundary = ci == 0,
                                                                    // 右侧不设边界：右列可继续右移到排行榜卡片
                                                                    rightBoundary = false,
                                                                    onUpKey = if (ri == 0) ({ focusPlaylistFromNew() }) else null,
                                                                    onDownKey = if (ri == rows.lastIndex) {
                                                                        when {
                                                                            mvs.isNotEmpty() -> ({ focusMvsFromNew((ci * 2).coerceIn(0, 4)) })
                                                                            currentIndex >= 0 -> onBottomReached
                                                                            else -> null
                                                                        }
                                                                    } else null,
                                                                    onFocused = { onRowFocused(0, 1, ri, false) },
                                                                    onClick = { onPlayNew(songIndex) },
                                                                    modifier = Modifier.weight(1f),
                                                                )
                                                            }
                                                            // 末行不足三列时补占位，保证列宽与上一行一致
                                                            repeat(3 - trio.size) { Spacer(Modifier.weight(1f)) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (mvs.isNotEmpty()) {
                                    item(key = "mv_section") {
                                        Column {
                                            Box(
                                                Modifier.fillMaxWidth().height(26.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                MusicSectionTitle("精选MV")
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            // 精选 MV 块与「新歌速递」同款：固定块高上限、块内滚动
                                            LazyColumn(
                                                state = homeMvState,
                                                modifier = Modifier.fillMaxWidth().height(mvListHeight)
                                                    .verticalFocusFallback(homeMvState),
                                                contentPadding = PaddingValues(bottom = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                val mvList = mvs.take(30)
                                                val rows = mvList.chunked(5)
                                                rows.forEachIndexed { ri, five ->
                                                    item(key = "mv_row_$ri") {
                                                        Row(
                                                            Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        ) {
                                                            five.forEachIndexed { ci, mv ->
                                                                val mvIndex = ri * 5 + ci
                                                                MvCard(
                                                                    mv = mv,
                                                                    requester = mvRequester(mvIndex),
                                                                    leftBoundary = ci == 0,
                                                                    rightBoundary = false,
                                                                    onUpKey = if (ri == 0) {
                                                                        ({ focusNewFromMv((ci * 3 / 5).coerceIn(0, 2)) })
                                                                    } else null,
                                                                    onDownKey = if (ri == rows.lastIndex) {
                                                                        if (currentIndex >= 0) onBottomReached else null
                                                                    } else null,
                                                                    onFocused = { onRowFocused(0, 2, ri, false) },
                                                                    onClick = { onOpenMv(mvIndex, mv) },
                                                                    modifier = Modifier.weight(1f),
                                                                )
                                                            }
                                                            repeat(5 - five.size) { Spacer(Modifier.weight(1f)) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                // 左列整体底部留白：迷你条显示时留出它的高度，
                                // 向下滚动时内容照旧经过迷你条下方，滚到底时这段留白上来托住末行
                                item(key = "home_bottom_space") {
                                    Spacer(Modifier.height(if (currentIndex >= 0) 90.dp else 4.dp))
                                }
                            }
                        }
                        // 右列：排行榜（标题在外；整块圆角毛玻璃面板内是分组标题 + 榜单卡片）
                        val rootView = LocalView.current
                        val backdropImage = remember { buildBackdropImage() }
                        var panelOffset by remember { mutableStateOf(Offset.Zero) }
                        val glassBlurPx = with(LocalDensity.current) { 26.dp.toPx() }
                        // BlurEffect 只随模糊半径创建一次，避免面板位置变化时反复重建渲染效果
                        val glassBlur = remember(glassBlurPx) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                BlurEffect(glassBlurPx, glassBlurPx, TileMode.Clamp)
                            } else null
                        }
                        val rootSize = IntSize(rootView.width, rootView.height)
                        Column(Modifier.width(226.dp).fillMaxHeight()) {
                            MusicSectionTitle("排行榜")
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.fillMaxWidth().weight(1f)
                                    // 面板底部止于迷你播放器上方：高度减去迷你条，不延伸到它下面
                                    .padding(bottom = if (currentIndex >= 0) 86.dp else 4.dp)
                                    .onGloballyPositioned { pos ->
                                        val p = pos.positionInRoot()
                                        // 取整像素，过滤亚像素抖动引起的无谓重组
                                        val rounded = Offset(
                                            p.x.roundToInt().toFloat(),
                                            p.y.roundToInt().toFloat(),
                                        )
                                        if (panelOffset != rounded) panelOffset = rounded
                                    }
                                    .clip(RoundedCornerShape(14.dp)),
                            ) {
                                // 毛玻璃底：同一张影院氛围底图按屏幕坐标截取当前区域，高斯模糊后叠玻璃色
                                Canvas(
                                    Modifier.fillMaxSize().graphicsLayer {
                                        if (glassBlur != null) renderEffect = glassBlur
                                    }
                                ) {
                                    translate(-panelOffset.x, -panelOffset.y) {
                                        drawImage(
                                            image = backdropImage,
                                            dstOffset = IntOffset.Zero,
                                            dstSize = rootSize,
                                            filterQuality = FilterQuality.High,
                                        )
                                    }
                                }
                                // 与根布局同等的压暗，再叠玻璃提亮 + 冷色雾化，让面板比原来更明显
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.10f),
                                                Color.White.copy(alpha = 0.045f),
                                                Color.White.copy(alpha = 0.075f),
                                            )
                                        )
                                    )
                                )
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.linearGradient(
                                            listOf(
                                                Color(0xFF9FB4D6).copy(alpha = 0.07f),
                                                Color(0xFF4A5878).copy(alpha = 0.07f),
                                            )
                                        )
                                    )
                                )
                                // 列表四周留出内边距，滚动内容在面板内侧被裁切，不贴着面板上下/左右边
                                Box(
                                    Modifier.fillMaxSize().padding(
                                        start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp,
                                    ),
                                ) {
                                    LazyColumn(
                                        state = homeRightState,
                                        modifier = Modifier.fillMaxSize()
                                            .verticalFocusFallback(homeRightState),
                                        // 底部多留一截，末张榜单卡片聚焦放大+外发光时不贴面板底边被裁
                                        contentPadding = PaddingValues(bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                    var rIdx = 0
                                    val entries = groups.entries.toList()
                                    var firstRankSeen = false
                                    entries.forEachIndexed { gi, (groupName, list) ->
                                        if (groupName.isNotBlank()) {
                                            item(key = "group_$gi") {
                                                MusicGroupTitle(groupName)
                                            }
                                            rIdx++
                                        }
                                        list.forEachIndexed { ri, rank ->
                                            val focusIndex = rIdx++
                                            val isFirst = !firstRankSeen
                                            firstRankSeen = true
                                            val isLastAll = gi == entries.lastIndex && ri == list.lastIndex
                                            item(key = "rank_card_${rank.topId}") {
                                                MusicRankCard(
                                                    rank = rank,
                                                    requester = rankRequester(rank.topId),
                                                    isFirst = isFirst,
                                                    isLast = isLastAll,
                                                    hasMini = currentIndex >= 0,
                                                    onFocused = { onRowFocused(1, 0, focusIndex, isFirst) },
                                                    onDownKey = if (isLastAll && currentIndex >= 0) onBottomReached else null,
                                                    onClick = { onOpenRank(rank) },
                                                    // 榜单最上面继续按上键：焦点回到顶部搜索框
                                                    upFocus = if (isFirst) searchEntryRequester else null,
                                                )
                                            }
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 音乐首页搜索入口（列表首项，随页面一起滚动；铺满内容宽度） */
/** 音乐首页顶部左侧品牌：logo + NeoTV 品牌字 + 分隔线 + 「音乐 · QQ音乐」（与首页顶栏同款样式） */
@Composable
private fun MusicHomeBrand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            colorLerp(Accent, Color.White, 0.24f),
                            Accent,
                            colorLerp(AccentEnd, Color.Black, 0.12f),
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
        Image(
            painter = painterResource(R.drawable.ic_brand_neo),
            contentDescription = "Neo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.width(48.dp).height(20.dp),
        )
        Icon(
            painter = painterResource(R.drawable.ic_brand_tv),
            contentDescription = "TV",
            tint = Accent,
            modifier = Modifier.width(36.dp).height(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(1.dp).height(12.dp).background(Color.White.copy(alpha = 0.16f)))
        Spacer(Modifier.width(12.dp))
        Text("音乐 · QQ音乐", color = TextSecondary, fontSize = 11.5.sp)
    }
}

@Composable
private fun MusicSearchEntry(
    isFocusTarget: Boolean,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onLostFocus: () -> Unit = {},
    onUpKey: () -> Unit,
    onDownKey: () -> Unit,
    onClick: () -> Unit,
) {
    // 与首页频道 tab 同款的常驻淡渐变描边
    val idleBorder = remember {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.20f),
                Accent.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        )
    }
    FocusableItem(
        isFocusTarget = isFocusTarget,
        leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
        requester = requester,
        onFocused = onFocused,
        onLostFocus = onLostFocus,
        onUpKey = onUpKey,
        onDownKey = onDownKey,
        onClick = onClick,
        shape = RoundedCornerShape(23.dp),
        backgroundColor = Surface.copy(alpha = 0.5f),
        focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
        restingBorder = idleBorder,
        focusScale = TvFocus.SCALE_CONTROL,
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

/** 加载失败时的重试按钮（音乐首页 / 榜单页共用） */
@Composable
private fun MusicRetryButton(
    requester: FocusRequester,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = true, rightBoundary = true, upBoundary = false, downBoundary = false,
        requester = requester,
        onFocused = onFocused, onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        backgroundColor = Accent,
        focusedBackgroundColor = Accent.copy(alpha = 0.82f),
        modifier = Modifier.height(36.dp),
    ) {
        Text(
            "重新加载",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

/** 独立搜索页：顶部输入框 + 结果列表 */
@Composable
private fun MusicSearchView(
    keyword: TextFieldValue,
    onKeywordChange: (TextFieldValue) -> Unit,
    loading: Boolean,
    songs: List<MusicTrack>,
    hasMiniPlayer: Boolean,
    isActive: Boolean,
    inputRequester: FocusRequester,
    listState: LazyListState,
    rowRequester: (Int) -> FocusRequester,
    onPlay: (Int) -> Unit,
    onBottomReached: () -> Unit,
    playingId: String?,
) {
    var inputFocused by remember { mutableStateOf(false) }
    val inputFocusedLatest = rememberUpdatedState(inputFocused)
    val keyboard = LocalSoftwareKeyboardController.current
    val follower = rememberFocusCentering()
    val density = LocalDensity.current
    // TV 上软键盘是独立窗口：弹出/收起时应用窗口会失焦，Compose 会因此清掉焦点。
    // 记录失焦前焦点是否在输入框，窗口焦点恢复（键盘收起）后把它补回来，
    // 否则会出现「整页没有任何焦点、按方向键没反应」。
    val view = LocalView.current
    DisposableEffect(view, isActive) {
        var restoreInput = false
        var disposed = false
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (disposed || !isActive) return@OnWindowFocusChangeListener
            if (!hasFocus) {
                restoreInput = inputFocusedLatest.value
            } else if (restoreInput) {
                restoreInput = false
                view.post {
                    // 离开搜索页时软键盘收起触发的回焦不再把焦点抢回已销毁的输入框
                    if (!disposed && isActive) runCatching { inputRequester.requestFocus() }
                }
            }
        }
        if (isActive) view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {
            disposed = true
            view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)
        }
    }
    // 与首页频道 tab 同款的常驻淡渐变描边（未聚焦时显示，聚焦切 Accent 实色框）
    val idleBorder = remember {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.20f),
                Accent.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        )
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.fillMaxWidth().height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (inputFocused) SurfaceLight.copy(alpha = 0.5f) else Surface.copy(alpha = 0.5f))
                    .border(
                        1.5.dp,
                        if (inputFocused) SolidColor(Accent) else idleBorder,
                        RoundedCornerShape(20.dp),
                    )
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
                    textStyle = TextStyle(color = OnSurface, fontSize = 14.sp, lineHeight = 18.sp),
                    cursorBrush = SolidColor(Accent),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                        .onFocusChanged {
                            inputFocused = it.isFocused
                            if (it.isFocused) keyboard?.show()
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
                                songs.isNotEmpty()
                            ) {
                                keyboard?.hide()
                                runCatching { rowRequester(0).requestFocus() }
                                true
                            } else false
                        }
                        .focusRequester(inputRequester)
                        .focusable(),
                    decorationBox = { inner ->
                        // 统一用 Box 居中 + 相同行高，占位提示与输入光标垂直对齐，
                        // 避免未输入时 FocusRequester 光标比占位文字高出半行
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            if (keyword.text.isEmpty()) {
                                Text(
                                    "搜索歌曲、歌手",
                                    color = TextSecondary,
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // 结果数与输入提示同一行、靠右对齐，不再单独占一行挤占列表空间
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "确定键输入 · 下键进入结果 · 返回键回到音乐首页",
                color = TextSecondary.copy(alpha = 0.78f), fontSize = 11.sp,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (songs.isNotEmpty() && !loading) {
                Text(
                    "共找到 ${songs.size} 首相关歌曲",
                    color = TextSecondary, fontSize = 12.sp, maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MusicLoading()
            }
            keyword.text.isBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("输入歌曲名或歌手名开始搜索", color = TextSecondary, fontSize = 14.sp)
            }
            songs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有找到相关结果", color = TextSecondary, fontSize = 14.sp)
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                        .verticalFocusFallback(listState),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(songs, key = { _, item -> "search_${item.id}" }) { index, item ->
                        MusicSongRow(
                            song = item, index = index,
                            requester = rowRequester(index),
                            upBoundary = false,
                            playing = playingId == item.id,
                            detailRow = true,
                            // 焦点居中按迷你条是否显示动态预留底部空间，不让高亮行落到迷你条后面
                            onFocused = {
                                follower.centerList(
                                    listState, index,
                                    bottomInsetPx = if (hasMiniPlayer) with(density) { 76.dp.toPx() } else 0f,
                                )
                            },
                            onDownKey = if (hasMiniPlayer && index == songs.lastIndex) onBottomReached else null,
                            onPlay = { onPlay(index) },
                        )
                    }
                    // 尾部留白作为普通项：与排行榜列表页一致，保证末行可滚到迷你条上方
                    item(key = "search_bottom_space") {
                        Spacer(Modifier.height(if (hasMiniPlayer) 90.dp else 12.dp))
                    }
                }
            }
        }
    }
}

/** 榜单页：榜单信息 + 播放全部 + 完整曲目列表（页头随列表滚动，焦点居中跟随） */
@Composable
private fun MusicChartView(
    title: String,
    coverUrl: String,
    chart: MusicChart?,
    loading: Boolean,
    hasMiniPlayer: Boolean,
    playAllRequester: FocusRequester,
    retryRequester: FocusRequester,
    listState: LazyListState,
    rowRequester: (Int) -> FocusRequester,
    backToHeaderTick: Int,
    onPlayAllFocused: () -> Unit,
    onRowFocused: (Int) -> Unit,
    onRetry: () -> Unit,
    onPlayAll: () -> Unit,
    onPlay: (List<MusicTrack>, Int) -> Unit,
    onOpenMv: (MusicTrack) -> Unit,
    onBottomReached: () -> Unit,
    playingId: String?,
) {
    val scope = rememberCoroutineScope()
    val follower = rememberFocusCentering()
    val isMv = chart?.isMv == true
    DisposableEffect(Unit) { onDispose { follower.cancel() } }

    // 列表上按返回：直接回顶并聚焦「播放全部」（MV 榜聚焦第一行；页头 item 滚回可见后再落焦）
    LaunchedEffect(backToHeaderTick, isMv) {
        if (backToHeaderTick <= 0) return@LaunchedEffect
        runCatching { listState.scrollToItem(0) }
        val target = if (isMv) rowRequester(0) else playAllRequester
        requestFocusWithRetry(target, attempts = 14, intervalMs = 40)
    }
    LaunchedEffect(chart?.topId, loading) { follower.cancel() }

    Box(Modifier.fillMaxSize()) {
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MusicLoading()
            }
            chart == null || chart.songs.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("榜单数据加载失败", color = TextSecondary, fontSize = 13.5.sp)
                        Spacer(Modifier.height(14.dp))
                        MusicRetryButton(requester = retryRequester, onClick = onRetry)
                    }
                }
            }
            else -> {
                val songs = chart.songs
                // 页头（标题/信息/播放全部）作为列表首项：往下翻时整体平滑移出视野，列表占满上部；
                // 关闭系统瞬时 bringIntoView，纵向居中统一由 follower 缓动跟随。
                ManualBringIntoView {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                            .verticalFocusFallback(listState),
                        // 只留横向 20dp：纵向底 padding 会把视口中心算偏，底部留白改用尾部占位项
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item(key = "chart_header") {
                            val meta = listOfNotNull(
                                chart.updateTime.takeIf { it.isNotBlank() }?.let { "$it 更新" },
                                chart.updateTips.takeIf { it.isNotBlank() },
                                chart.totalNum.takeIf { it > 0 }?.let {
                                    if (chart.isMv) "共 $it 支 MV" else "共 $it 首"
                                },
                            ).joinToString(" · ")
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MusicCover(
                                    url = coverUrl,
                                    modifier = Modifier.size(116.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    iconSize = 34.dp,
                                )
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        title, color = Color.White, fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    if (meta.isNotBlank()) {
                                        Text(
                                            "QQ音乐 · $meta",
                                            color = TextSecondary, fontSize = 12.sp,
                                            maxLines = 1, softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!chart.isMv) {
                                        Spacer(Modifier.height(10.dp))
                                        FocusableItem(
                                            isFocusTarget = false,
                                            leftBoundary = true, rightBoundary = true,
                                            upBoundary = true, downBoundary = false,
                                            requester = playAllRequester,
                                            onFocused = {
                                                onPlayAllFocused()
                                                // 播放全部获焦时，列表回顶
                                                if (listState.firstVisibleItemIndex != 0 ||
                                                    listState.firstVisibleItemScrollOffset != 0
                                                ) {
                                                    scope.launch {
                                                        runCatching { listState.animateScrollToItem(0) }
                                                    }
                                                }
                                            },
                                            onClick = onPlayAll,
                                            shape = RoundedCornerShape(22.dp),
                                            // 主题色 → 辅助色 50/50 渐变背景（与 MV 按钮同款），获焦时同渐变略提亮
                                            backgroundColor = Color.Transparent,
                                            backgroundBrush = Brush.linearGradient(
                                                colorStops = arrayOf(
                                                    0f to Accent,
                                                    0.50f to Accent,
                                                    1f to Gold,
                                                )
                                            ),
                                            focusedBackgroundBrush = Brush.linearGradient(
                                                colorStops = arrayOf(
                                                    0f to androidx.compose.ui.graphics.lerp(Accent, Color.White, 0.14f),
                                                    0.50f to androidx.compose.ui.graphics.lerp(Accent, Color.White, 0.14f),
                                                    1f to androidx.compose.ui.graphics.lerp(Gold, Color.White, 0.14f),
                                                )
                                            ),
                                            modifier = Modifier.width(160.dp).height(44.dp),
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
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    "播放全部", color = Color.White,
                                                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        itemsIndexed(
                            songs,
                            // 兜底拼接 index：MV 榜等数据源可能出现空/重复 id，避免 key 重复直接崩溃
                            key = { index, item -> "chart_${item.id}_$index" },
                        ) { index, item ->
                            MusicSongRow(
                                song = item, index = index,
                                requester = rowRequester(index),
                                upBoundary = false,
                                playing = playingId == item.id,
                                showRankBadge = true,
                                isMv = chart.isMv,
                                focusScale = TvFocus.SCALE_CONTROL,
                                onFocused = {
                                    onRowFocused(index)
                                    // 页头是 index 0，歌曲行在 LazyColumn 里的位置要 +1
                                    follower.centerList(listState, index + 1)
                                },
                                onDownKey = if (hasMiniPlayer && index == songs.lastIndex) onBottomReached else null,
                                onPlay = {
                                    if (chart.isMv) onOpenMv(item) else onPlay(songs, index)
                                },
                            )
                        }
                        // 底部留白作为普通项：不参与居中计算，保证聚焦歌曲在视口内真正上下居中
                        item(key = "chart_bottom_space") {
                            Spacer(Modifier.height(if (hasMiniPlayer) 90.dp else 14.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 音乐模块统一加载态：与视频模块一致的强调色环形进度 + 次级文字。
 * 整页 / 区块加载直接居中展示，紧凑场景可传 compact = true（如页脚 / 行内）。
 */
@Composable
internal fun MusicLoading(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val infinite = rememberInfiniteTransition(label = "musicLoading")
    // 整体一亮一暗缓慢呼吸
    val pulse by infinite.animateFloat(
        initialValue = 0.42f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    // 一道高光从左向右在图标与文字上流动
    val sweep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = pulse
                }
                .drawWithContent {
                    drawContent()
                    val w = size.width
                    val band = w * 0.42f
                    val left = -band + (w + band * 2f) * sweep
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.85f),
                                Color.Transparent,
                            ),
                            start = Offset(left, 0f),
                            end = Offset(left + band, size.height),
                        ),
                        blendMode = BlendMode.SrcAtop,
                    )
                },
        ) {
            Image(
                painter = painterResource(R.drawable.player_brand),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(if (compact) 24.dp else 36.dp),
            )
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
            // 与 TV. 图标同款圆头几何笔画的 NEO / TV，保证字形风格完全一致
            Image(
                painter = painterResource(R.drawable.ic_brand_neo),
                contentDescription = "Neo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.width(if (compact) 35.dp else 52.dp)
                    .height(if (compact) 15.dp else 22.dp),
            )
            Icon(
                painter = painterResource(R.drawable.ic_brand_tv),
                contentDescription = "TV",
                tint = Accent,
                modifier = Modifier.width(if (compact) 26.dp else 39.dp)
                    .height(if (compact) 15.dp else 22.dp),
            )
        }
    }
}

@Composable
private fun MusicSectionTitle(title: String) {
    // 参考图：块标题前带主题辅助色圆角竖条
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 2.dp, bottom = 1.dp),
    ) {
        Box(Modifier.width(3.5.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
        Spacer(Modifier.width(7.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun MusicGroupTitle(title: String) {
    // 面板内的分组名（巅峰榜 / 地区榜…）：辅助色圆点 + 白色粗体文字；
    // 左侧 7dp 与榜单卡片内容内边距对齐，分组标题和卡片左边在同一条竖线上
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 7.dp, top = 4.dp, bottom = 1.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Accent))
        Spacer(Modifier.width(7.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 13.5.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** 迷你条歌词：进度每 350ms 更新时只在歌词行真正变化时才重组这一行 Text */
@Composable
private fun MiniLyricText(
    lyrics: List<LyricLine>,
    positionState: State<Long>,
    fallback: String,
    modifier: Modifier = Modifier,
) {
    val line by remember(lyrics) {
        derivedStateOf {
            val pos = positionState.value
            var idx = -1
            for (i in lyrics.indices) {
                if (lyrics[i].timeMs <= pos) idx = i else break
            }
            if (idx in lyrics.indices) lyrics[idx].text else ""
        }
    }
    Text(
        line.ifBlank { fallback },
        color = OnSurface.copy(alpha = 0.94f),
        fontSize = 12.5.sp,
        maxLines = 1,
        textAlign = TextAlign.Center,
        style = TextStyle(
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.65f),
                blurRadius = with(LocalDensity.current) { 3.dp.toPx() },
            ),
        ),
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** 迷你条进度填充：比例在 graphicsLayer 内读取，进度更新只更新绘制层不触发重组 */
@Composable
private fun MiniProgressFill(
    positionState: State<Long>,
    durationState: State<Long>,
) {
    Box(
        Modifier.fillMaxHeight().fillMaxWidth()
            .graphicsLayer {
                val d = durationState.value
                val ratio = if (d > 0) (positionState.value.toFloat() / d).coerceIn(0f, 1f) else 0f
                scaleX = ratio
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .background(Accent),
    )
}

/** 迷你播放器模糊背景的单层封面：透明度与缩放在绘制阶段读取动画状态，动画期间不重组 */
@Composable
private fun MiniBackdropLayer(
    url: String,
    progress: State<Float>,
    baseAlpha: Float,
    oldLayer: Boolean,
    blurEffect: RenderEffect?,
) {
    val context = LocalContext.current
    val request = remember(context, url) {
        ImageRequest.Builder(context).data(url).crossfade(false).build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().graphicsLayer {
            val t = progress.value
            alpha = (if (oldLayer) 1f - t else t) * baseAlpha
            val s = (if (oldLayer) 1.08f else 1.035f) + 0.045f * t
            scaleX = s
            scaleY = s
            if (blurEffect != null) renderEffect = blurEffect
        },
    )
}

/**
 * 迷你播放器氛围底：切歌时保留上一张封面缓缓淡出并轻微推近，下一张同步淡入落定，
 * 避免直接替换 URL 造成的「咔一下」硬切。
 */
@Composable
private fun MiniPlayerBackdrop(
    coverUrl: String,
    active: Boolean,
    blurPx: Float,
) {
    var previousUrl by remember { mutableStateOf<String?>(null) }
    var shownUrl by remember { mutableStateOf(coverUrl) }
    val fade = remember { Animatable(1f) }

    LaunchedEffect(coverUrl) {
        if (coverUrl == shownUrl) {
            // 上一次过渡被中断且目标恰好仍是当前封面时，把残留旧图层收干净
            if (previousUrl != null) {
                fade.animateTo(1f, animationSpec = tween(320, easing = FastOutSlowInEasing))
                previousUrl = null
            }
            return@LaunchedEffect
        }
        previousUrl = shownUrl.ifBlank { null }
        shownUrl = coverUrl
        fade.snapTo(0f)
        fade.animateTo(1f, animationSpec = tween(520, easing = FastOutSlowInEasing))
        previousUrl = null
    }

    val baseAlpha = if (active) 0.85f else 0.78f
    // 模糊只在半径变化时构建一次，避免切歌动画每帧重建 BlurEffect
    val blurEffect = remember(blurPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BlurEffect(blurPx, blurPx, TileMode.Clamp)
        } else null
    }
    val progress = remember(fade) { derivedStateOf { fade.value } }
    Box(Modifier.fillMaxSize()) {
        val old = previousUrl
        if (!old.isNullOrBlank()) {
            MiniBackdropLayer(old, progress, baseAlpha, oldLayer = true, blurEffect)
        }
        if (shownUrl.isNotBlank()) {
            MiniBackdropLayer(shownUrl, progress, baseAlpha, oldLayer = false, blurEffect)
        }
    }
}

/** 统一封面：无图/加载失败时显示音符占位，避免一片空白（播放器与列表共用） */
@Composable
internal fun MusicCover(
    url: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    iconSize: Dp = 20.dp,
) {
    var failed by remember(url) { mutableStateOf(false) }
    Box(modifier.clip(shape).background(SurfaceLight), contentAlignment = Alignment.Center) {
        if (url.isNotBlank() && !failed) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(false).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                tint = TextSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** 模糊底专用低分辨率封面：CDN 支持 R<w>x<h> 缩略图，避免与清晰封面重复加载全分辨率图 */
private fun blurThumbUrl(url: String): String = url.replace(Regex("R\\d+x\\d+"), "R100x100")

/**
 * 推荐歌单卡片（对齐参考图）：
 * 整卡 3:4，背景是封面模糊铺满；上方是清晰封面（底部压暗，
 * v_tag 叠在图片下方），图片下方是单行歌单名，落在模糊底色上。
 */
@Composable
private fun RecommendPlaylistCard(
    playlist: MusicPlaylist,
    requester: FocusRequester,
    leftBoundary: Boolean,
    rightBoundary: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLeftKey: (() -> Unit)? = null,
    onRightKey: (() -> Unit)? = null,
    onDownKey: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var blurFallback by remember(playlist.coverUrl) { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(7.dp)
    val imageShape = RoundedCornerShape(7.dp)
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = leftBoundary, rightBoundary = rightBoundary,
        upBoundary = false, downBoundary = false,
        requester = requester,
        onFocused = onFocused, onClick = onClick,
        onLeftKey = onLeftKey, onRightKey = onRightKey, onDownKey = onDownKey,
        shape = cardShape,
        backgroundColor = Surface.copy(alpha = 0.72f),
        focusedBackgroundColor = SurfaceLight,
        modifier = modifier.aspectRatio(0.71f),
    ) {
        Box(Modifier.fillMaxSize()) {
            // 1. 背景：歌单封面模糊放大铺满整张卡
            if (playlist.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(if (blurFallback) playlist.coverUrl else blurThumbUrl(playlist.coverUrl))
                        .size(96)
                        .crossfade(false)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { if (!blurFallback) blurFallback = true },
                    modifier = Modifier.fillMaxSize()
                        .blur(16.dp, BlurredEdgeTreatment.Unbounded),
                )
                // 压暗模糊底，让下方白色歌单名清晰、与上方图片拉开层次
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.26f)))
            }
            Column(Modifier.fillMaxSize()) {
                // 2. 上方：清晰的歌单图片，正方形完整展示（封面本身是方图），四角圆角
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(imageShape)) {
                    MusicCover(
                        url = playlist.coverUrl,
                        modifier = Modifier.fillMaxSize(),
                        shape = imageShape,
                        iconSize = 20.dp,
                    )
                    // 图片底部渐变压暗，让 v_tag 压得住
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0.68f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.58f),
                            )
                        )
                    )
                    val tag = playlist.tags.take(2).joinToString(" · ").ifBlank { playlist.creator }
                    if (tag.isNotBlank()) {
                        Text(
                            tag,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 9.5.sp,
                            lineHeight = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(start = 7.dp, end = 7.dp, bottom = 5.dp),
                        )
                    }
                }
                // 3. 图片下方：歌单名称固定两行高度（minLines=maxLines=2），文字块在标题区垂直居中；
                //    一行标题只占第一行、第二行留空，所以一行/两行的首行上边始终对齐，上下留白对称
                Box(
                    Modifier.fillMaxWidth().weight(1f).padding(horizontal = 7.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        playlist.title,
                        color = Color.White,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 精选 MV 卡片（参考图五列网格）：16:9 封面 + 歌名 + 歌手 + 播放量 */
@Composable
private fun MvCard(
    mv: MusicMv,
    requester: FocusRequester,
    leftBoundary: Boolean,
    rightBoundary: Boolean,
    onUpKey: (() -> Unit)?,
    onDownKey: (() -> Unit)?,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = leftBoundary, rightBoundary = rightBoundary,
        upBoundary = false, downBoundary = false,
        requester = requester,
        onFocused = onFocused, onUpKey = onUpKey, onDownKey = onDownKey, onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        backgroundColor = Color.Transparent,
        focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
        focusScale = TvFocus.SCALE_CONTROL,
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 4.dp)) {
            MusicCover(
                url = mv.coverUrl,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                shape = RoundedCornerShape(6.dp),
                iconSize = 20.dp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                mv.title, color = Color.White, fontSize = 11.5.sp, lineHeight = 14.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                mv.artist.ifBlank { " " }, color = TextSecondary, fontSize = 9.5.sp, lineHeight = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (mv.playText.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play_rounded),
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(10.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        mv.playText, color = TextSecondary, fontSize = 9.sp, lineHeight = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 新歌速递紧凑行：小封面 + 歌名 + 歌手·专辑（参考图两列网格） */
@Composable
private fun NewSongCompactRow(
    song: MusicTrack,
    requester: FocusRequester,
    leftBoundary: Boolean,
    rightBoundary: Boolean,
    onDownKey: (() -> Unit)?,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onUpKey: (() -> Unit)? = null,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = leftBoundary, rightBoundary = rightBoundary,
        upBoundary = false, downBoundary = false,
        requester = requester,
        onFocused = onFocused, onDownKey = onDownKey, onUpKey = onUpKey, onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        backgroundColor = Color.Transparent,
        focusedBackgroundColor = SurfaceLight.copy(alpha = 0.5f),
        focusScale = TvFocus.SCALE_CONTROL,
        // 上下左右边距一致：封面 48dp + 上下各 7dp = 62dp，左右同样 7dp
        modifier = modifier.height(62.dp),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MusicCover(
                url = song.coverUrl,
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(7.dp),
                iconSize = 20.dp,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song.title, color = Color.White, fontSize = 11.5.sp, lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                // 文字大小不变，仅把歌名与歌手·专辑两行之间的间距稍微加大
                Spacer(Modifier.height(3.dp))
                val sub = listOf(song.artist, song.album)
                    .filter { it.isNotBlank() }.joinToString(" · ")
                Text(
                    sub, color = TextSecondary, fontSize = 9.5.sp, lineHeight = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 排行榜卡片：上方榜单封面+榜单名+日期播放量，下方另起三行歌曲（参考图） */
@Composable
private fun MusicRankCard(
    rank: MusicRank,
    requester: FocusRequester,
    isFirst: Boolean,
    isLast: Boolean,
    hasMini: Boolean,
    onDownKey: (() -> Unit)? = null,
    onClick: () -> Unit,
    onFocused: () -> Unit = {},
    upFocus: FocusRequester? = null,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = false, rightBoundary = true,
        upBoundary = isFirst, downBoundary = false,
        requester = requester,
        upFocus = upFocus,
        onFocused = onFocused, onDownKey = onDownKey, onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        backgroundColor = Color.Transparent,
        focusedBackgroundColor = Color.White.copy(alpha = 0.10f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MusicCover(
                    url = rank.coverUrl,
                    modifier = Modifier.size(32.dp),
                    shape = RoundedCornerShape(6.dp),
                    iconSize = 14.dp,
                )
                Spacer(Modifier.width(7.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        rank.title, color = Color.White, fontSize = 12.5.sp, lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        rank.updateTime.takeIf { it.isNotBlank() },
                        rank.listenText.takeIf { it.isNotBlank() }?.let { "${it}播放" },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta, color = TextSecondary, fontSize = 9.sp, lineHeight = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            rank.songs.take(3).forEachIndexed { index, song ->
                Row(
                    Modifier.fillMaxWidth().height(15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${index + 1}", color = Accent, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 12.sp,
                        modifier = Modifier.width(11.dp),
                    )
                    Text(
                        buildAnnotatedString {
                            append(song.title)
                            if (song.artist.isNotBlank()) {
                                withStyle(SpanStyle(color = TextSecondary)) {
                                    append(" - ${song.artist}")
                                }
                            }
                        },
                        color = OnSurface, fontSize = 10.sp, lineHeight = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MusicSongRow(
    song: MusicTrack,
    index: Int,
    requester: FocusRequester?,
    upBoundary: Boolean,
    playing: Boolean,
    /** 榜单详情：封面更大、排名数字叠在封面左下角；搜索结果保持紧凑行 */
    showRankBadge: Boolean = false,
    /** 大行样式（60dp 圆角行 + 48dp 封面 + 榜单同款文字），不依赖是否显示排名角标；默认同 showRankBadge */
    detailRow: Boolean = showRankBadge,
    /** MV 榜条目：行尾展示 MV 标签（无时长） */
    isMv: Boolean = false,
    /** 大行左侧显示序号（专辑曲目列表用） */
    showOrderNumber: Boolean = false,
    focusScale: Float = 1.02f,
    canFocusEnabled: Boolean = true,
    onFocused: () -> Unit = {},
    onDownKey: (() -> Unit)? = null,
    onPlay: () -> Unit,
) {
    val rankLabel = if (song.rank > 0) song.rank.toString().padStart(2, '0')
    else (index + 1).toString().padStart(2, '0')
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = true, rightBoundary = true,
        upBoundary = upBoundary, downBoundary = false,
        requester = requester,
        canFocusEnabled = canFocusEnabled,
        onFocused = onFocused,
        onDownKey = onDownKey,
        onClick = onPlay,
        shape = if (detailRow) RoundedCornerShape(10.dp) else NovaDimens.ShapeControl,
        // 正在播放行：主题色 → 辅助色 50/50 渐变底（带透明度透出页面背景）
        backgroundColor = if (playing) Color.Transparent else Surface.copy(alpha = 0.72f),
        backgroundBrush = if (playing) {
            remember {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Accent.copy(alpha = 0.80f),
                        0.50f to Accent.copy(alpha = 0.80f),
                        1f to Gold.copy(alpha = 0.80f),
                    )
                )
            }
        } else null,
        focusedBackgroundColor = SurfaceLight,
        focusScale = focusScale,
        modifier = Modifier
            .fillMaxWidth()
            .height(if (detailRow) 60.dp else 58.dp),
    ) { active ->
        Row(
            Modifier.fillMaxSize().padding(
                // 榜单行：上下左右统一 6dp（48dp 封面 + 6dp*2 = 60dp 行高），边距一致
                horizontal = if (detailRow) 6.dp else 14.dp,
                vertical = if (detailRow) 6.dp else 0.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!detailRow || showOrderNumber) {
                Text(
                    rankLabel,
                    color = if (playing || active) Color.White else Accent,
                    fontSize = if (detailRow) 13.sp else 14.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.width(if (detailRow) 28.dp else 36.dp),
                )
                if (detailRow) Spacer(Modifier.width(4.dp))
            }
            Box {
                val coverSize = if (detailRow) 48.dp else 42.dp
                MusicCover(
                    url = song.coverUrl,
                    modifier = Modifier.size(coverSize),
                    shape = RoundedCornerShape(if (detailRow) 5.dp else 6.dp),
                    iconSize = if (detailRow) 20.dp else 18.dp,
                )
                if (showRankBadge) {
                    // 排名角标：嵌在图片盒子左下角，只有右上角圆角、左下贴合封面圆弧；
                    // 前三名用主题色底，其余用黑色半透明底
                    val rankNo = song.rank.takeIf { it > 0 } ?: (index + 1)
                    Box(
                        Modifier.align(Alignment.BottomStart)
                            .size(width = 22.dp, height = 16.dp)
                            .clip(RoundedCornerShape(bottomStart = 5.dp))
                            .background(
                                if (rankNo <= 3) Accent else Color.Black.copy(alpha = 0.55f),
                                RoundedCornerShape(topEnd = 5.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            rankLabel,
                            color = if (rankNo <= 3) Color.White else Color.White.copy(alpha = 0.85f),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 11.sp,
                        )
                    }
                }
            }
            Spacer(Modifier.width(if (detailRow) 14.dp else 12.dp))
            Column(
                Modifier.weight(1f).then(if (detailRow) Modifier.height(48.dp) else Modifier),
                verticalArrangement = if (detailRow) Arrangement.Center else Arrangement.Top,
            ) {
                // 榜单行文字与底部迷你播放器一致：歌名 13sp Bold、歌手·专辑 11sp
                Text(song.title, color = if (playing || active) Color.White else OnSurface,
                    fontSize = if (detailRow) 13.sp else 15.sp,
                    fontWeight = if (playing || detailRow) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = if (detailRow) 15.sp else 19.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detailRow) Spacer(Modifier.height(3.dp))
                Text(listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                    color = if (playing) Color.White.copy(alpha = 0.82f) else TextSecondary,
                    fontSize = if (detailRow) 11.sp else 12.sp,
                    lineHeight = if (detailRow) 13.sp else 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (song.durationText.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    song.durationText,
                    color = if (playing || active) Color.White.copy(alpha = 0.92f) else TextSecondary,
                    fontSize = 12.sp,
                )
            } else if (isMv) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(4.dp))
                        .background(Accent.copy(alpha = 0.18f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("MV", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MiniIconButton(
    iconRes: Int,
    contentDescription: String,
    primary: Boolean = false,
    requester: FocusRequester? = null,
    size: Dp = 32.dp,
    canFocusEnabled: Boolean = true,
    onFocused: () -> Unit = {},
    onLostFocus: (() -> Unit)? = null,
    onLeftKey: (() -> Unit)? = null,
    onRightKey: (() -> Unit)? = null,
    onUpKey: (() -> Unit)? = null,
    onDownKey: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = false, rightBoundary = false,
        upBoundary = false, downBoundary = false,
        requester = requester,
        onFocused = onFocused,
        onLostFocus = onLostFocus,
        canFocusEnabled = canFocusEnabled,
        onLeftKey = onLeftKey,
        onRightKey = onRightKey,
        onUpKey = onUpKey,
        onDownKey = onDownKey,
        onClick = onClick,
        shape = CircleShape,
        backgroundColor = if (primary) Accent else Color.White.copy(alpha = 0.08f),
        focusedBackgroundColor = if (primary) AccentEnd else Accent,
        focusBorderWidth = 2.dp,
        focusScale = TvFocus.SCALE_CARD,
        modifier = modifier.size(size),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(size * 0.46f),
            )
        }
    }
}
