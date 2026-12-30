package com.neotv.app.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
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
import com.neotv.app.model.WatchRecord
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
 * 弹窗液态玻璃的 AGSL 着色器：只对弹窗圆角矩形内部做背景模糊 + 边缘折射，
 * 卡片以外的像素原样返回（外面不做任何玻璃/模糊效果）。
 * 输入坐标系为该图层像素坐标（首页 Column 与根容器原点一致）。
 */
private const val GLASS_AGSL = """
uniform shader content;
uniform float2 center;
uniform float2 halfSize;
uniform float radius;
uniform float blurRadius;
uniform float refraction;
uniform float opacity;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 p = coord - center;
    float d = sdRoundBox(p, halfSize, radius);
    float inside = smoothstep(0.75, -0.75, d);
    if (inside <= 0.001) {
        return content.eval(coord);
    }
    half4 base = content.eval(coord);

    // 边缘透镜：靠近玻璃边缘时采样坐标向中心偏移，背景在边缘产生弯曲/放大折射
    float edge = clamp(1.0 + d / max(refraction, 0.001), 0.0, 1.0);
    float bend = edge * edge;
    float2 dir = p / max(length(p), 0.0001);
    float2 samplePos = coord - dir * bend * refraction * 0.34;

    // 高斯模糊：25 点双环采样
    half4 acc = half4(0.0);
    float total = 0.0;
    for (int i = 0; i < 12; i++) {
        float ang = 0.5235988 * float(i);
        float2 v = float2(cos(ang), sin(ang));
        acc += content.eval(samplePos + v * blurRadius * 0.55) * 0.70;
        float ang2 = ang + 0.2617994;
        float2 v2 = float2(cos(ang2), sin(ang2));
        acc += content.eval(samplePos + v2 * blurRadius) * 0.42;
        total += 1.12;
    }
    acc += content.eval(samplePos) * 1.9;
    total += 1.9;
    acc /= total;

    // 冷白玻璃底色：微提亮、低饱和，靠近边缘带一点乳白雾化（模糊+折射的一体感）
    half3 t = acc.rgb;
    t = mix(t, t * 0.72 + half3(0.74, 0.84, 0.96) * 0.36, edge * 0.42);
    t = t * 1.02 + half3(0.015, 0.022, 0.032);
    acc = half4(t, acc.a);

    return mix(base, acc, inside * clamp(opacity, 0.0, 1.0));
}
"""

private val GlassCorner = 22.dp

/** 首页（对照极光TV 实机界面重做）：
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
/** 记录首页每一行在滚动内容中的位置/高度：所有行常驻组合后，切换焦点时按行中心计算滚动目标 */
private class HomeRowMetrics {
    val tops = HashMap<String, Float>()
    val heights = HashMap<String, Float>()
    var viewportHeight: Float = 0f

    fun record(key: String, coords: LayoutCoordinates) {
        tops[key] = coords.positionInParent().y
        heights[key] = coords.size.height.toFloat()
    }
}

/** 行列表的稳定包装：配合 @Immutable 的 MediaItem/MediaRow，避免首页其它状态变化时带着整页行重组 */
@Immutable
private class HomeRowsHolder(val rows: List<MediaRow>)

/** 单行渲染需要的稳定数据（不含回调）：内容不变时整行可跳过重组 */
@Immutable
private class HomeRowModel(
    val title: String,
    val items: List<MediaItem>,
    val prevRowTitle: String?,
    val prevRowLastKey: String?,
    val nextRowTitle: String?,
    val nextRowFirstKey: String?,
)

@Composable
fun HomeScreen(
    banner: List<MediaItem>,
    rows: List<MediaRow>,
    loading: Boolean,
    /** 冷启动一次性悬浮卡候选；关闭或续播后由 onResumeCandidateHandled 消费 */
    resumeCandidate: WatchRecord? = null,
    onResumeCandidateHandled: () -> Unit = {},
    onResume: (WatchRecord) -> Unit = {},
    onItemClick: (MediaItem) -> Unit,
    onSearchClick: () -> Unit,
    onRecommendClick: () -> Unit = {},
    onLiveClick: () -> Unit,
    onMusicClick: () -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    activeTab: String = "精选",
    onActiveTabChange: (String) -> Unit = {},
    focusTargetId: String? = null,
    onFocusChanged: (String) -> Unit = {},
    onExitApp: () -> Unit = {},
    /** 从其它页面返回时的滚动位置：首帧直接复位，避免先显示顶部再等焦点恢复滚下来 */
    restoreScrollOffset: Int = 0,
) {
    val initialTarget = remember { focusTargetId }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 绑定在当前 active 频道胶囊上的 FocusRequester：内容区按上键时直接指向它，避免先落到几何最近的其它 tab 再跳转闪一下
    val activeTabRequester = remember { FocusRequester() }
    // 纵向跟随居中：单独按动带缓动，按住连发瞬时紧跟焦点
    val verticalFollower = rememberFocusCentering()
    // 每行在滚动内容里的位置/高度：整页行常驻组合后，切换焦点按行中心算滚动目标
    val rowMetrics = remember { HomeRowMetrics() }

    // 焦点是否在下方内容列表（Banner / 海报卡）：只在这个布尔切换时触发重组
    var focusInList by remember { mutableStateOf(false) }
    var tabFocusTick by remember { mutableIntStateOf(0) }

    // 已经完成纵向居中的行：同一行内左右切换焦点时不再动纵向列表，只有换行才平滑居中
    var anchoredRow by remember { mutableStateOf<String?>(null) }

    // 行数据包一层稳定容器，配合 @Immutable 的 MediaItem/MediaRow，让行在首页其它状态变化时跳过重组
    val rowsHolder = remember(rows) { HomeRowsHolder(rows) }
    val rowModels = remember(rowsHolder, initialTarget, banner.isNotEmpty(), loading) {
        val list = rowsHolder.rows
        list.mapIndexed { index, row ->
            val prevRow = list.getOrNull(index - 1)
            val nextRow = list.getOrNull(index + 1)
            HomeRowModel(
                title = row.title,
                items = row.items,
                prevRowTitle = prevRow?.title,
                prevRowLastKey = prevRow?.let { pr ->
                    pr.items.lastOrNull()?.let { "card_${pr.title}_${it.id}" }
                },
                nextRowTitle = nextRow?.title,
                nextRowFirstKey = nextRow?.let { nr ->
                    nr.items.firstOrNull()?.let { "card_${nr.title}_${it.id}" }
                },
            )
        }
    }

    // 跨行循环目标卡片的 key：各行按自己的 key 前缀派生读取，只有目标行会因此重组
    val pendingFocusKeyState = remember { mutableStateOf<String?>(null) }

    val reportFocus: (String) -> Unit = { id ->
        val inList = id.startsWith("card_") || id.startsWith("banner_")
        val cameFromList = focusInList
        // 从内容列表向上翻到频道条时，焦点统一落到当前 active 的 tab（而不是几何最近的那个）；
        // 立即同步转移焦点，避免先亮在别的 tab 上等到下一帧才跳走而闪一下
        if (cameFromList && id.startsWith("__tab_") && id != "__tab_$activeTab") {
            runCatching { activeTabRequester.requestFocus() }
        }
        if (focusInList != inList) focusInList = inList
        if (!inList) {
            // 焦点离开内容区（顶栏 / 频道条）后，下次回到列表重新对齐当前焦点行
            anchoredRow = null
            verticalFollower.cancel()
        } else {
            val rowTitle = if (id.startsWith("banner_")) {
                null
            } else {
                rowModels.firstOrNull { id.startsWith("card_${it.title}_") }?.title
            }
            val rowKey = if (id.startsWith("banner_")) "__hero__" else rowTitle?.let { "row_$it" }
            if (rowKey != null && rowKey != anchoredRow) {
                anchoredRow = rowKey
                val top = rowMetrics.tops[rowKey]
                val viewport = rowMetrics.viewportHeight
                if (top != null && viewport > 0f) {
                    val h = rowMetrics.heights[rowKey] ?: 0f
                    // 整行滚到可见区域正中：单次按动带缓动；按住连发时瞬时紧跟焦点，不卡顿不掉出视口
                    verticalFollower.centerScroll(scrollState, top + h / 2f - viewport / 2f)
                }
            }
        }
        onFocusChanged(id)
    }
    // 行只拿稳定引用：首页自身重组（频道切换、焦点进出列表、弹窗过渡）时不带着整页行一起重组
    val latestReportFocus = rememberUpdatedState(reportFocus)
    val rowsOnFocusChanged = remember { { id: String -> latestReportFocus.value(id) } }
    val latestItemClick = rememberUpdatedState(onItemClick)
    val rowsOnItemClick = remember { { item: MediaItem -> latestItemClick.value(item) } }
    val clearPendingFocus = remember { { pendingFocusKeyState.value = null } }
    val requestCardFocus = remember { { _: String, key: String -> pendingFocusKeyState.value = key } }

    // 数据 / 加载态变化后列表结构变了，之前记录的行锚点失效
    LaunchedEffect(rows, banner, loading) { anchoredRow = null }

    fun scrollToTab(title: String) {
        val target = if (title == "精选") {
            0
        } else {
            rowMetrics.tops["row_$title"]?.minus(with(density) { 14.dp.toPx() })?.toInt()
        }
        if (target != null) scope.launch { scrollState.animateScrollTo(target.coerceAtLeast(0)) }
        anchoredRow = null
    }

    // 从其它页面返回时首帧瞬时复位滚动位置；不依赖 120ms 后的焦点恢复再滚回来，消除「先顶部→再跳到焦点」两段跳
    LaunchedEffect(Unit) {
        if (restoreScrollOffset <= 0) return@LaunchedEffect
        withFrameNanos { }
        scrollState.scrollTo(restoreScrollOffset)
    }

    // 首次数据到达时先出首行，其余行逐帧补齐：避免一帧内组合全部分类造成长帧卡顿；
    // 补齐后所有行常驻组合，纵向滚动只做位移，不再临时组合新行
    // 返回恢复场景直接全量出齐，保证首帧内容高度足够、ScrollState 不被压回顶部
    var revealedRows by remember {
        mutableIntStateOf(if (restoreScrollOffset > 0 && rows.isNotEmpty()) rows.size else 0)
    }
    LaunchedEffect(rows) {
        if (rows.isEmpty()) {
            revealedRows = 0
            return@LaunchedEffect
        }
        if (revealedRows == 0) revealedRows = 1
        while (revealedRows < rows.size) {
            withFrameNanos { }
            revealedRows += 1
        }
        if (revealedRows > rows.size) revealedRows = rows.size
    }

    // 首页退出询问：一次返回弹出确认弹窗；弹窗已弹出时再按返回只关闭弹窗，需点「退出」才真正退出
    var exitConfirm by remember { mutableStateOf(false) }

    // 冷启动一次性悬浮卡：候选到达时显示，关闭/倒计时/续播后消费掉，不参与首页焦点记忆
    var resumePromptVisible by remember { mutableStateOf(resumeCandidate != null) }
    LaunchedEffect(resumeCandidate) {
        if (resumeCandidate != null) resumePromptVisible = true
    }
    fun dismissResumePrompt() {
        if (!resumePromptVisible) return
        resumePromptVisible = false
        onResumeCandidateHandled()
        // 关闭后焦点归位到当前 active 频道 tab（与首页回顶/返回键的落点一致）
        runCatching { activeTabRequester.requestFocus() }
    }

    // 弹窗显隐过渡：遮罩淡入淡出 + 卡片弹性缩放/淡入淡出；current/target 任一为 true 时保持挂载
    val dialogTransition = updateTransition(targetState = exitConfirm, label = "exitDialog")
    val dialogMounted = dialogTransition.currentState || dialogTransition.targetState
    val dialogScrimAlpha = dialogTransition.animateFloat(
        transitionSpec = { tween(if (targetState) 220 else 180) },
        label = "dialogScrimAlpha",
    ) { if (it) 1f else 0f }
    val dialogContentAlpha = dialogTransition.animateFloat(
        transitionSpec = { tween(if (targetState) 200 else 180) },
        label = "dialogContentAlpha",
    ) { if (it) 1f else 0f }
    val dialogContentScale = dialogTransition.animateFloat(
        transitionSpec = {
            if (targetState) spring(dampingRatio = 0.78f, stiffness = 420f) else tween(190)
        },
        label = "dialogContentScale",
    ) { if (it) 1f else 0.90f }

    fun listScrolledDown(): Boolean {
        // 轻微滚动不动：超过约 120dp 才算「滚动条在下面」，避免顶部附近一按返回就猛跳回顶
        val threshold = with(density) { 120.dp.toPx() }
        return scrollState.value > threshold
    }

    // 弹窗已弹出时再按返回只关闭弹窗（不直接退出应用）；否则只要列表滚动条在下面（不管焦点在哪），
    // 按返回都先滚回顶部并把焦点交给 active tab；列表在顶部时焦点在内容区则回 active tab，
    // 焦点已在顶栏则弹出退出确认
    BackHandler(enabled = exitConfirm) { exitConfirm = false }
    // 悬浮续播卡在时，返回键只关闭它，不触发首页的回顶/退出确认
    BackHandler(enabled = resumePromptVisible && !exitConfirm && !dialogMounted) {
        dismissResumePrompt()
    }
    BackHandler(enabled = !exitConfirm && !dialogMounted && !resumePromptVisible) {
        when {
            listScrolledDown() -> {
                tabFocusTick++
                anchoredRow = null
                scope.launch { scrollState.animateScrollTo(0) }
            }
            focusInList -> {
                tabFocusTick++
                scrollToTab(activeTab)
            }
            else -> exitConfirm = true
        }
    }

    // 液态玻璃只作用于弹窗卡片：用 AGSL 着色器对首页图层做「圆角矩形内模糊+折射」，
    // 行外像素原样透出（首页不模糊、不缩放），由弹窗的纯黑遮罩负责压暗
    var glassBounds by remember { mutableStateOf<Rect?>(null) }
    val glassShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(GLASS_AGSL) else null
    }
    val glassEffectState = remember { mutableStateOf<androidx.compose.ui.graphics.RenderEffect?>(null) }
    // 每帧按弹窗动画的缩放/透明度重建玻璃效果：创建前先写 uniform，
    // LaunchedEffect 只在弹窗过渡期间驱动小状态更新，不触发首页重组
    LaunchedEffect(dialogMounted, glassBounds, glassShader, density) {
        val shader = glassShader
        val b = glassBounds
        if (!dialogMounted || shader == null || b == null) {
            glassEffectState.value = null
            return@LaunchedEffect
        }
        snapshotFlow { dialogContentScale.value to dialogContentAlpha.value }
            .collect { (s, a) ->
                with(density) {
                    shader.setFloatUniform("center", b.center.x, b.center.y)
                    shader.setFloatUniform("halfSize", b.width / 2f * s, b.height / 2f * s)
                    shader.setFloatUniform("radius", GlassCorner.toPx() * s)
                    shader.setFloatUniform("blurRadius", 22.dp.toPx() * s)
                    shader.setFloatUniform("refraction", 20.dp.toPx() * s)
                    shader.setFloatUniform("opacity", a)
                }
                glassEffectState.value = android.graphics.RenderEffect
                    .createRuntimeShaderEffect(shader, "content")
                    .asComposeRenderEffect()
            }
    }

    // 顶栏 + 列表上下排布：列表的焦点分组必须从顶栏下方开始，否则二维焦点搜索从频道条
    // 按下键时，整屏 LazyColumn 的分组矩形与频道条重叠，会被判定为「不在下方」而移不出去。
    // 弹窗海报列表按 banner/rows 缓存，避免首页每次重组都重新 flatMap/distinct
    val exitPosters = remember(banner, rows) {
        (banner + rows.flatMap { it.items })
            .filter { it.posterUrl.isNotBlank() }
            .distinctBy { it.id }
            .take(3)
    }
    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier.fillMaxSize()
            // 液态玻璃 RenderEffect 只在退出确认弹窗挂载期间附加到整页图层；
            // 平时不加这个图层，避免首页列表滚动时整页被强制走额外图层合成而掉帧
            .then(
                if (dialogMounted) {
                    Modifier.graphicsLayer { renderEffect = glassEffectState.value }
                } else {
                    Modifier
                }
            ),
    ) {
        HomeHeader(
            activeTab = activeTab,
            activeTabRequester = activeTabRequester,
            tabFocusTick = tabFocusTick,
            initialTarget = initialTarget,
            onSearch = onSearchClick,
            onRecommend = onRecommendClick,
            onContentTabFocus = { title ->
                // 频道条内左右移动（或从顶栏下移）获焦即切换 active 并滚到对应分类；
                // 从下方内容区按上键回来时 focusInList 仍为 true，由 reportFocus 统一指回当前 active tab，
                // 不因几何落点临时闪过的 tab 误切频道
                if (!focusInList && activeTab != title) {
                    onActiveTabChange(title)
                    scrollToTab(title)
                }
            },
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

        Box(
            Modifier.fillMaxWidth().weight(1f)
                .onSizeChanged { rowMetrics.viewportHeight = it.height.toFloat() }
        ) {
            // 禁用系统瞬时 bringIntoView，纵向居中由 reportFocus 按行位置平滑驱动
            ManualBringIntoView {
                // 所有分类行常驻组合（行数固定较少），上下换行只滚动位移、不临时组合新行，
                // 避免原来 LazyColumn 滚入新行时一帧内组合整行卡片造成的明显卡顿
                // 用显式 Spacer 复刻原 LazyColumn 的 contentPadding(top=14,bottom=32)
                // + spacedBy(SectionGap)：若沿用 Arrangement.spacedBy，首尾 Spacer 也会被
                // 插入 22dp 间距，导致口碑榜 Banner 上下留白凭空各多出 22dp
                Column(
                    modifier = Modifier.fillMaxSize()
                        .verticalFocusFallback(scrollState)
                        .verticalScroll(scrollState),
                ) {
                    Spacer(Modifier.height(14.dp))
                    if (banner.isNotEmpty()) {
                        HeroBanner(
                            items = banner,
                            focusTargetId = initialTarget,
                            upFocus = activeTabRequester,
                            onFocused = rowsOnFocusChanged,
                            onClick = rowsOnItemClick,
                            modifier = Modifier.onGloballyPositioned { rowMetrics.record("__hero__", it) },
                        )
                        Spacer(Modifier.height(NovaDimens.SectionGap))
                    }

                    if (loading) {
                        HomeSkeleton(
                            modifier = Modifier.onGloballyPositioned { rowMetrics.record("__loading__", it) }
                        )
                    } else if (rows.isEmpty()) {
                        Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("豆瓣暂时没有返回内容", color = OnSurface, fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                Text("检查网络后重新打开应用", color = TextSecondary, fontSize = 13.sp)
                            }
                        }
                    } else {
                        rowModels.forEachIndexed { rowIndex, model ->
                            if (rowIndex < revealedRows) {
                                if (rowIndex > 0) Spacer(Modifier.height(NovaDimens.SectionGap))
                                ContentRow(
                                    row = model,
                                    initialTarget = initialTarget,
                                    pendingFocusKeyState = pendingFocusKeyState,
                                    onClearPendingFocus = clearPendingFocus,
                                    onRequestFocus = requestCardFocus,
                                    onFocusChanged = rowsOnFocusChanged,
                                    onItemClick = rowsOnItemClick,
                                    topUpFocus = if (rowIndex == 0 && banner.isEmpty()) activeTabRequester else null,
                                    modifier = Modifier.onGloballyPositioned {
                                        rowMetrics.record("row_${model.title}", it)
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(32.dp))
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
        // 冷启动一次性悬浮续播卡：层级在首页内容之上、退出确认弹窗之下
        if (resumeCandidate != null) {
            ResumePromptOverlay(
                record = resumeCandidate,
                visible = resumePromptVisible,
                onDismiss = ::dismissResumePrompt,
                onResume = { record ->
                    resumePromptVisible = false
                    onResumeCandidateHandled()
                    onResume(record)
                },
            )
        }
        // 首页退出确认弹窗：一次返回弹出，点「退出」才真正退出；带显隐过渡动画
        ExitConfirmDialog(
            mounted = dialogMounted,
            items = exitPosters,
            scrimAlpha = dialogScrimAlpha,
            contentAlpha = dialogContentAlpha,
            contentScale = dialogContentScale,
            onExit = onExitApp,
            onCancel = { exitConfirm = false },
            onGlassBounds = { glassBounds = it },
        )
    }
}

/** 首页退出确认弹窗：口碑榜前三张海报 + 退出/再看一会儿按钮，卡片区域真实液态玻璃（模糊+折射） */
@Composable
private fun ExitConfirmDialog(
    mounted: Boolean,
    items: List<MediaItem>,
    scrimAlpha: State<Float>,
    contentAlpha: State<Float>,
    contentScale: State<Float>,
    onExit: () -> Unit,
    onCancel: () -> Unit,
    onGlassBounds: (Rect) -> Unit,
) {
    if (!mounted) return
    val exitRequester = remember { FocusRequester() }
    val cancelRequester = remember { FocusRequester() }
    val posterRequesters = remember { List(3) { FocusRequester() } }
    var lastPoster by remember { mutableIntStateOf(0) }
    val glassShape = remember { RoundedCornerShape(GlassCorner) }
    val shown = items.take(3)
    val hasPosters = shown.isNotEmpty()
    val posterUpTarget = if (hasPosters) posterRequesters[lastPoster.coerceIn(0, shown.lastIndex)] else null

    // 遮罩：纯黑均匀压暗首页（不做模糊/彩色），只有卡片区域内才由着色器做液态玻璃；整层随过渡淡入淡出
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = scrimAlpha.value }
                .background(Color.Black.copy(alpha = 0.46f))
                // 遮罩层吞掉鼠标/触摸点击，防止点穿弹窗操作到后面的首页内容
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        )
        Column(
            Modifier.align(Alignment.Center)
                .width(468.dp)
                // 把卡片在屏幕上的像素区域回报给首页图层着色器（圆角矩形内模糊+折射）；放在缩放入口外层，上报的是未缩放布局区域
                .onGloballyPositioned { onGlassBounds(it.boundsInRoot()) }
                .graphicsLayer {
                    alpha = contentAlpha.value
                    val s = contentScale.value
                    scaleX = s
                    scaleY = s
                }
                .shadow(
                    elevation = 30.dp,
                    shape = glassShape,
                    ambientColor = Color.Black.copy(alpha = 0.55f),
                    spotColor = Color.Black.copy(alpha = 0.40f),
                    clip = false,
                )
                .clip(glassShape)
                // 卡片自身只叠极薄的中性白光，模糊/折射都由背后着色器实际采样完成
                .background(Color.White.copy(alpha = 0.04f))
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    // 顶部大镜面反光：左上的一团柔和白色高光（玻璃弯月面）
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                            center = Offset(w * 0.32f, 0f),
                            radius = w * 0.46f,
                        ),
                        topLeft = Offset(w * 0.04f, -h * 0.06f),
                        size = Size(w * 0.56f, h * 0.24f),
                    )
                    // 底部内阴影：模拟玻璃下缘厚度
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.22f),
                        )
                    )
                    // 内缘斜面高光：上缘一道白弧，下缘再泛一点反光
                    val inset = 4.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.White.copy(alpha = 0.52f),
                                0.16f to Color.White.copy(alpha = 0.14f),
                                0.55f to Color.Transparent,
                                1f to Color.White.copy(alpha = 0.16f),
                            )
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size(w - inset * 2, h - inset * 2),
                        cornerRadius = CornerRadius((GlassCorner - 4.dp).toPx()),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    // 底部折射亮边：贴着内缘的一道细白光
                    val inner = 1.6.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.78f to Color.Transparent,
                                1f to Color.White.copy(alpha = 0.42f),
                            )
                        ),
                        topLeft = Offset(inner, inner),
                        size = Size(w - inner * 2, h - inner * 2),
                        cornerRadius = CornerRadius((GlassCorner - 1.6.dp).toPx()),
                        style = Stroke(width = 1.3.dp.toPx()),
                    )
                }
                // 外缘液态亮边：中性银白，上亮、下缘再亮一点形成立体玻璃边
                .border(
                    1.5.dp,
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.White.copy(alpha = 0.92f),
                            0.30f to Color.White.copy(alpha = 0.30f),
                            0.68f to Color.White.copy(alpha = 0.14f),
                            1f to Color.White.copy(alpha = 0.48f),
                        )
                    ),
                    glassShape,
                )
                .padding(horizontal = 26.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "确定要退出 NeoTV 吗？",
                color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(9.dp))
            Text(
                "退出后将回到电视桌面",
                color = Color.White.copy(alpha = 0.66f), fontSize = 13.sp,
            )
            Spacer(Modifier.height(18.dp))
            if (hasPosters) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    shown.forEachIndexed { index, item ->
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = index == 0,
                            rightBoundary = index == shown.lastIndex,
                            upBoundary = true,
                            downBoundary = false,
                            downFocus = exitRequester,
                            onFocused = { lastPoster = index },
                            onClick = {},
                            requester = posterRequesters[index],
                            shape = RoundedCornerShape(13.dp),
                            backgroundColor = Color.White.copy(alpha = 0.07f),
                            focusedBackgroundColor = Color.White.copy(alpha = 0.14f),
                            focusColor = Color.Transparent,
                            focusBorderWidth = 2.dp,
                            focusScale = TvFocus.SCALE_BANNER,
                            modifier = Modifier.weight(1f).aspectRatio(1.45f),
                        ) {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp))) {
                                // 复用首页海报加载（统一带豆瓣 Referer 头，避免部分图 403 不显示）
                                Poster(item.posterUrl, ContentScale.Crop)
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(
                                            0.55f to Color.Transparent,
                                            1f to Color.Black.copy(alpha = 0.55f),
                                        )
                                    )
                                )
                                Text(
                                    text = item.title,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.BottomStart)
                                        .padding(start = 8.dp, end = 8.dp, bottom = 7.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val focusGradient = Brush.linearGradient(listOf(Accent, Gold))
                // 退出：暗色胶囊，获焦时主题色→辅助色渐变背景，不加边框
                FocusableItem(
                    isFocusTarget = true,
                    leftBoundary = true, rightBoundary = false,
                    upBoundary = !hasPosters, downBoundary = true,
                    upFocus = posterUpTarget,
                    onRightKey = { runCatching { cancelRequester.requestFocus() } },
                    onFocused = {},
                    requester = exitRequester,
                    onClick = onExit,
                    shape = CircleShape,
                    backgroundColor = SurfaceLight.copy(alpha = 0.86f),
                    focusedBackgroundBrush = focusGradient,
                    focusBorderEnabled = false,
                    focusScale = TvFocus.SCALE_TAB,
                    modifier = Modifier.width(132.dp).height(42.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("退出", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                // 再看一会儿：暗色胶囊（同首页未选中的胶囊底），获焦时主题色→辅助色渐变背景，不加边框
                FocusableItem(
                    isFocusTarget = false,
                    leftBoundary = false, rightBoundary = true,
                    upBoundary = !hasPosters, downBoundary = true,
                    upFocus = posterUpTarget,
                    onLeftKey = { runCatching { exitRequester.requestFocus() } },
                    onFocused = {},
                    requester = cancelRequester,
                    onClick = onCancel,
                    shape = CircleShape,
                    backgroundColor = SurfaceLight.copy(alpha = 0.86f),
                    focusedBackgroundBrush = focusGradient,
                    focusBorderEnabled = false,
                    focusScale = TvFocus.SCALE_TAB,
                    modifier = Modifier.width(140.dp).height(42.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("再看一会儿", color = Color.White.copy(alpha = 0.88f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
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

/**
 * 首页「音乐」入口图标：按参考图那种音符轮廓与明暗层次，用白色明暗渐变绘制
 * （顶端与球头左上方最亮、右侧与底部渐暗），获焦时整体提亮。
 */
@Composable
private fun ShadedMusicNote(active: Boolean, modifier: Modifier = Modifier) {
    // 与其他顶栏图标保持同一亮度权重，获焦时提亮
    Canvas(modifier.graphicsLayer(alpha = if (active) 1f else 0.86f)) {
        val u = size.minDimension / 24f
        val boost = if (active) 0.1f else 0f
        val discC = Offset(12f * u, 12f * u)
        val discR = 10.6f * u
        val ballC = Offset(11.88f * u, 18.0f * u)

        // 圆盘内的深蓝底 + 光影（波浪层、同心声波细纹、星点），圆盘外保持透明
        clipPath(
            Path().apply {
                addOval(Rect(discC.x - discR, discC.y - discR, discC.x + discR, discC.y + discR))
            }
        ) {
            // 深蓝底盘：左上深、右下略亮
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFF3E77DA),
                        0.42f to Color(0xFF2B5CC2),
                        0.78f to Color(0xFF1B4499),
                        1f to Color(0xFF113072),
                    ),
                    center = Offset(13.6f * u, 16.4f * u),
                    radius = 18.6f * u,
                ),
                radius = discR,
                center = discC,
            )

            // 半透明波浪光影：两层起伏的山峦/极光剪影，带柔和泛光
            fun wavePath(baseY: Float, peaks: List<Float>): Path = Path().apply {
                moveTo(-1f * u, baseY * u)
                // peaks 为 6 个控制趋势点：峰/谷交替，用平滑三次曲线连到右边
                cubicTo(peaks[0] * u, (baseY - 2.4f) * u, peaks[1] * u, (baseY - 2.9f) * u, peaks[2] * u, (baseY - 1.2f) * u)
                cubicTo(peaks[3] * u, (baseY - 0.2f) * u, peaks[4] * u, (baseY - 2.8f) * u, peaks[5] * u, (baseY - 2.0f) * u)
                cubicTo((peaks[5] + 2.2f) * u, (baseY - 1.5f) * u, 22.4f * u, (baseY - 3.6f) * u, 26f * u, (baseY - 2.8f) * u)
                lineTo(26f * u, 26f * u)
                lineTo(-1f * u, 26f * u)
                close()
            }
            drawPath(
                path = wavePath(14.6f, listOf(2.2f, 5.4f, 9.4f, 12.4f, 15.2f, 18.0f)),
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF8FB8FF).copy(alpha = 0.30f + boost * 0.4f), Color(0xFF3B6FD4).copy(alpha = 0.04f)),
                    startY = 9.5f * u,
                    endY = 22f * u,
                ),
            )
            drawPath(
                path = wavePath(18.2f, listOf(3.0f, 6.6f, 10.6f, 14.2f, 17.6f, 21.0f)),
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF7FB0FF).copy(alpha = 0.22f + boost * 0.3f), Color(0xFF3B6FD4).copy(alpha = 0.02f)),
                    startY = 13.5f * u,
                    endY = 23f * u,
                ),
            )
            // 行星左侧的柔和亮雾
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFBFE2FF).copy(alpha = 0.32f), Color.Transparent),
                    center = Offset(5.2f * u, 14.2f * u),
                    radius = 4.4f * u,
                ),
                radius = 4.4f * u,
                center = Offset(5.2f * u, 14.2f * u),
            )

            // 右下方同心声波细纹：围绕球头的密集圆环（被符号遮住大半，只在右侧和底部露出）
            var r = 4.55f
            var alpha = 0.34f + boost
            while (r <= 11.4f) {
                drawCircle(
                    color = Color(0xFF9CC9FF).copy(alpha = alpha),
                    radius = r * u,
                    center = ballC,
                    style = Stroke(width = 0.11f * u),
                )
                r += 0.38f
                alpha -= 0.012f
            }

            // 四角星与小星点
            fun sparkle(cx: Float, cy: Float, rr: Float, a: Float) {
                val k = rr * 0.16f
                val path = Path().apply {
                    moveTo((cx) * u, (cy - rr) * u)
                    quadraticBezierTo((cx + k) * u, (cy - k) * u, (cx + rr) * u, cy * u)
                    quadraticBezierTo((cx + k) * u, (cy + k) * u, cx * u, (cy + rr) * u)
                    quadraticBezierTo((cx - k) * u, (cy + k) * u, (cx - rr) * u, cy * u)
                    quadraticBezierTo((cx - k) * u, (cy - k) * u, cx * u, (cy - rr) * u)
                    close()
                }
                drawPath(path, Color(0xFFB4D2FF).copy(alpha = a + boost * 0.5f))
            }
            sparkle(5.3f, 5.4f, 0.78f, 0.62f)
            sparkle(17.2f, 3.8f, 0.82f, 0.60f)
            sparkle(6.0f, 8.7f, 0.60f, 0.50f)
            sparkle(3.4f, 10.2f, 0.52f, 0.42f)
            for ((sx, sy, sa) in listOf(
                Triple(8.5f, 5.2f, 0.42f),
                Triple(14.3f, 8.5f, 0.34f),
                Triple(17.5f, 10.8f, 0.36f),
                Triple(7.0f, 11.6f, 0.30f),
            )) {
                drawCircle(Color(0xFFBBD6FF).copy(alpha = sa), radius = 0.13f * u, center = Offset(sx * u, sy * u))
            }
        }

        // 左下带环行星（蓝色球体 + 青蓝光环，跨在圆盘边缘）
        val planetC = Offset(3.65f * u, 14.95f * u)
        val planetR = 2.02f * u
        val ringTL = Offset(planetC.x - 3.25f * u, planetC.y - 1.05f * u)
        val ringSize = Size(6.5f * u, 2.1f * u)
        rotate(-20f, pivot = planetC) {
            drawArc(
                brush = Brush.linearGradient(
                    listOf(Color(0xFFBFF2FF), Color(0xFF58BDF5)),
                    start = Offset(ringTL.x, ringTL.y),
                    end = Offset(ringTL.x + ringSize.width, ringTL.y),
                ),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = ringTL,
                size = ringSize,
                style = Stroke(width = 0.42f * u),
            )
        }
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color(0xFFF2FAFF),
                    0.28f to Color(0xFFC3E1FF),
                    0.58f to Color(0xFF75ADFF),
                    0.84f to Color(0xFF3E6EE4),
                    1f to Color(0xFF2749BA),
                ),
                center = Offset(planetC.x - 0.68f * u, planetC.y - 0.72f * u),
                radius = planetR * 1.9f,
            ),
            radius = planetR,
            center = planetC,
        )
        rotate(-20f, pivot = planetC) {
            drawArc(
                brush = Brush.linearGradient(
                    listOf(Color(0xFFF2FDFF), Color(0xFF9AE7FF), Color(0xFF4BB5F2)),
                    start = Offset(ringTL.x, ringTL.y),
                    end = Offset(ringTL.x + ringSize.width, ringTL.y),
                ),
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = ringTL,
                size = ringSize,
                style = Stroke(width = 0.5f * u),
            )
        }

        // 右上小亮球
        val orbC = Offset(19.25f * u, 5.0f * u)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color(0xFFFFFFFF),
                    0.35f to Color(0xFFDDE7FF),
                    0.7f to Color(0xFFB2C7FF),
                    1f to Color(0xFF829CF3),
                ),
                center = Offset(orbC.x - 0.45f * u, orbC.y - 0.5f * u),
                radius = 2.4f * u,
            ),
            radius = 1.32f * u,
            center = orbC,
        )

        // ---- 音符剪影：按参考轮廓拟合（尖峰 → 上缘圆角 → 斜直符干 → 扁圆球头 → 符干右边 → 内凹下沿回峰）----
        val ns = 20.2f / 520f
        val nx0 = 12.4f - 135.5f * ns
        val ny0 = 1.8f
        val X = { px: Float -> (nx0 + px * ns) * u }
        val Y = { py: Float -> (ny0 + py * ns) * u }
        val note = Path().apply {
            moveTo(X(265f), Y(4f))
            cubicTo(X(240f), Y(38f), X(130f), Y(66f), X(56f), Y(72f))
            cubicTo(X(36f), Y(73f), X(23f), Y(80f), X(23f), Y(94f))
            lineTo(X(154f), Y(320f))
            arcTo(Rect(X(3f), Y(316f), X(241f), Y(518f)), 286.5f, -306.2f, false)
            lineTo(X(124f), Y(186f))
            cubicTo(X(170f), Y(152f), X(236f), Y(78f), X(265f), Y(4f))
            close()
        }
        // 悬浮投影
        translate(left = 0.28f * u, top = 0.5f * u) {
            drawPath(note, Color(0xFF0A1E52).copy(alpha = 0.30f))
            val shadowRect = Rect(X(3f), Y(316f), X(241f), Y(518f))
            drawOval(Color(0xFF0A1E52).copy(alpha = 0.30f), topLeft = shadowRect.topLeft, size = shadowRect.size)
        }
        // 青绿到亮白的立体音符（上缘偏白、下部偏青绿）
        val bodyShade = Brush.linearGradient(
            colorStops = arrayOf(
                0f to Color(0xFFF4FFF6),
                0.18f to Color(0xFFBDFFDC),
                0.45f to Color(0xFF7DF1C1),
                0.75f to Color(0xFF5CE4BC),
                1f to Color(0xFF43CFC2),
            ),
            start = Offset(X(70f), Y(50f)),
            end = Offset(X(240f), Y(340f)),
        )
        drawPath(note, bodyShade)
        // 轮廓亮边（发光感）
        drawPath(
            path = note,
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to Color(0xFFF8FFFA).copy(alpha = 0.85f),
                    0.5f to Color(0xFFB4FFE0).copy(alpha = 0.45f),
                    1f to Color(0xFF8CF5E0).copy(alpha = 0.65f),
                ),
                start = Offset(X(60f), Y(50f)),
                end = Offset(X(240f), Y(360f)),
            ),
            style = Stroke(width = 0.24f * u),
        )
        // 球头：立体球体明暗（左上白亮 → 青绿 → 底部偏蓝绿）
        val ballRect = Rect(X(3f), Y(316f), X(241f), Y(518f))
        drawOval(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color(0xFFFFFFFF),
                    0.22f to Color(0xFFD9FFEC),
                    0.5f to Color(0xFF8DF4CA),
                    0.76f to Color(0xFF58E1C4),
                    0.92f to Color(0xFF3CC2CC),
                    1f to Color(0xFF2C93C2),
                ),
                center = Offset(
                    ballRect.left + ballRect.width * 0.38f,
                    ballRect.top + ballRect.height * 0.34f,
                ),
                radius = ballRect.width * 0.78f,
            ),
            topLeft = ballRect.topLeft,
            size = ballRect.size,
        )
        // 球头高光斑
        val spec = Offset(
            ballRect.left + ballRect.width * 0.34f,
            ballRect.top + ballRect.height * 0.30f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0f)),
                center = spec,
                radius = 1.5f * u,
            ),
            radius = 1.5f * u,
            center = spec,
        )
    }
}

/** 顶部固定头部：第一行品牌 + 工具按钮，第二行极光TV 式频道胶囊条 */
@Composable
private fun HomeHeader(
    activeTab: String,
    activeTabRequester: FocusRequester,
    tabFocusTick: Int,
    initialTarget: String?,
    onSearch: () -> Unit,
    onRecommend: () -> Unit,
    onContentTabFocus: (String) -> Unit,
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
        modifier.fillMaxWidth()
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
            // 与 loading 同款的圆头几何字形：Neo（白）+ TV（主题色），保持品牌字一致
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
            Text("豆瓣片库 · 全网片源", color = TextSecondary, fontSize = 11.5.sp)
            Spacer(Modifier.weight(1f))

            // 顶栏按钮去掉填充底色（透明，直接透出影院氛围背景），只保留淡渐变描边
            val headerIdleBorder = remember {
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Accent.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f),
                    )
                )
            }
            val utilities = listOf(
                HeaderAction("片库", "__recommend__", R.drawable.ic_recommend, onRecommend),
                HeaderAction("搜索", "__search__", R.drawable.ic_search, onSearch, iconOnly = true),
                HeaderAction("直播", "__live__", R.drawable.ic_live_badge, onLive, iconOnly = true),
                HeaderAction("音乐", "__music__", R.drawable.ic_music, onMusic, iconOnly = true),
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
                    backgroundColor = Color.Transparent,
                    restingBorder = headerIdleBorder,
                    focusedBackgroundColor = Accent,
                    modifier = Modifier.height(NovaDimens.HeaderControlHeight),
                ) { active ->
                    Row(
                        Modifier.fillMaxHeight().padding(horizontal = if (item.iconOnly) 11.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val iconSize = if (item.title == "音乐" || item.title == "直播") 18.dp
                        else if (item.title == "搜索") 15.dp
                        else if (item.iconOnly) 17.dp else 14.dp
                        if (item.title == "音乐") {
                            ShadedMusicNote(active, Modifier.size(iconSize))
                        } else if (item.title == "直播") {
                            Image(
                                painter = painterResource(R.drawable.ic_live_badge),
                                contentDescription = item.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(iconSize)
                                    .graphicsLayer(alpha = if (active) 1f else 0.86f),
                            )
                        } else {
                            Icon(
                                painter = painterResource(item.iconRes),
                                contentDescription = item.title,
                                tint = if (active) Color.White else tint,
                                modifier = Modifier.size(iconSize),
                            )
                        }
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
                runCatching { activeTabRequester.requestFocus() }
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
                    rightBoundary = index == contentTabs.lastIndex,
                    upBoundary = false,
                    downBoundary = false,
                    onFocused = {
                        onContentTabFocus(title)
                        onFocusChanged("__tab_$title")
                    },
                    onClick = { onContentTabClick(title) },
                    requester = if (selected) activeTabRequester else tabRequester,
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
    upFocus: FocusRequester? = null,
    onFocused: (String) -> Unit,
    onClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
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

    // 独立绘制层：上下滚动时 Banner 内容无需重绘，整层直接平移合成
    Column(
        modifier.fillMaxWidth().height(NovaDimens.BannerHeight)
            .padding(horizontal = NovaDimens.Gutter)
            .graphicsLayer()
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
                                upFocus = upFocus,
                                onLeftKey = { moveTo(goLeft) },
                                onRightKey = { moveTo(goRight) },
                                onFocused = {
                                    if (focusTarget != null) focusTarget = null
                                    onFocused("banner_${item.id}")
                                },
                                onClick = { onClick(item) },
                                shape = NovaDimens.ShapePanel,
                                backgroundColor = Surface,
                                // 卡片外沿加常驻淡金边光：光从卡片背后往左下打的柔和外发光 + 极细淡金亮边，
                                // 随焦点缩放一起放大；焦点态渐变边框保持默认不动
                                focusColor = Color.Transparent,
                                edgeGlowRadius = 7.dp,
                                focusScale = TvFocus.SCALE_TAB,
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
    // 豆瓣请求头由全局 ImageLoader（NeoTVApplication）按域名统一注入
    val imageRequest = remember(context, item.posterUrl) {
        ImageRequest.Builder(context).data(item.posterUrl)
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
            val meta = remember(item.year, item.region, item.genres, item.subtitle) {
                listOfNotNull(
                    item.year.takeIf { it.isNotBlank() },
                    item.region.takeIf { it.isNotBlank() },
                    item.genres.replace("/", " · ").takeIf { it.isNotBlank() },
                ).joinToString(" · ").ifBlank { item.subtitle }
            }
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
            Icon(
                painter = painterResource(R.drawable.ic_play_rounded),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
        }

    }
}

/** 横向内容行：一行一个分类，左右换片 */
@Composable
private fun ContentRow(
    row: HomeRowModel,
    initialTarget: String?,
    pendingFocusKeyState: State<String?>,
    onClearPendingFocus: () -> Unit,
    onRequestFocus: (rowTitle: String, key: String) -> Unit,
    onFocusChanged: (String) -> Unit,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    topUpFocus: FocusRequester? = null,
) {
    val title = row.title
    val items = row.items
    val prevRowTitle = row.prevRowTitle
    val prevRowLastKey = row.prevRowLastKey
    val nextRowTitle = row.nextRowTitle
    val nextRowFirstKey = row.nextRowFirstKey
    val rowState = rememberLazyListState()
    val rowFollower = rememberFocusCentering()

    // 只订阅本行自己的 pending key：其它行的跨行循环不会让本行重组
    val pendingFocusKey by remember(title, pendingFocusKeyState) {
        derivedStateOf {
            pendingFocusKeyState.value?.takeIf { it.startsWith("card_${title}_") }
        }
    }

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
        val index = items.indexOfFirst { "card_${title}_${it.id}" == target }
        if (index >= 0 && rowState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            rowState.animateScrollToItem(index)
        }
    }

    // 独立绘制层：整行（标题 + 一整列海报卡）缓存为一张图层，
    // 首页上下滚动换行时只需平移合成这张纹理，不再逐张重绘海报/渐变/文字
    Column(modifier = modifier.fillMaxWidth().graphicsLayer()) {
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
            Text("${items.size} 部", color = TextSecondary, fontSize = 12.sp)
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
                    upFocus = topUpFocus,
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
    upFocus: FocusRequester? = null,
) {
    FocusableItem(
        isFocusTarget = isFocusTarget,
        leftBoundary = isFirst && onLeftKey == null,
        rightBoundary = isLast && onRightKey == null,
        upBoundary = false, downBoundary = false,
        upFocus = upFocus,
        onFocused = onFocused, onClick = onClick,
        onLeftKey = onLeftKey, onRightKey = onRightKey,
        shape = NovaDimens.ShapePoster, backgroundColor = Surface,
        // 对齐奇异果 TV：细白边 + 更大卡间距，不要发光
        focusColor = Color.Transparent, focusScale = TvFocus.SCALE_CARD,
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
                val meta = remember(item.region, item.actors) {
                    listOf(item.region, item.actors)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                }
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

/** 首屏加载骨架：两行占位卡片，避免加载时页面空荡突兀 */
@Composable
private fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NovaDimens.SectionGap)) {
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
