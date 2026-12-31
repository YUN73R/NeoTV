package com.neotv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.neotv.app.model.MediaItem
import com.neotv.app.model.WatchRecord
import com.neotv.app.theme.TvFocus
import com.neotv.app.theme.Accent
import com.neotv.app.theme.AccentEnd
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.TextSecondary

/**
 * 收藏 / 历史列表页，结构相同，标题和空态文案不同。遥控器返回键返回，顶部不放返回按钮。
 *
 * 删除交互（两页一致）：
 *  - 整页清空：第一张卡片按上键 → 焦点到页头「清空」按钮，按确定清空；
 *  - 单条删除：卡片上按遥控器菜单键，或长按确定键约 0.65 秒，卡片右侧唤出「删除」按钮
 *    并自动获焦，再按确定删除；按左键 / 返回键取消并回到原卡片。
 */
@Composable
fun LibraryScreen(
    title: String,
    items: List<MediaItem>,
    emptyText: String,
    /** 历史页传入，用于展示观看时间与播放进度；收藏页留空 */
    records: List<WatchRecord> = emptyList(),
    /** 本月已看时长（毫秒），仅历史页传入 */
    watchMonthMs: Long = 0L,
    /** 累计观看时长（毫秒），仅历史页传入 */
    watchTotalMs: Long = 0L,
    onItemClick: (MediaItem) -> Unit,
    onBack: () -> Unit,
    onClear: (() -> Unit)? = null,
    onDelete: (MediaItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    // 顶部焦点区（清空按钮 / 第一张卡片）回到视野或继续按上键时，把页头平滑滚回顶部
    val topScroll = rememberTopScroll(listState)
    val clearRequester = remember { FocusRequester() }
    val deleteRequester = remember { FocusRequester() }
    val cardRequesters = remember { mutableMapOf<String, FocusRequester>() }

    // 首张卡片的初始焦点只请求一次：滚出视口再回到组合时不能再次抢焦点，否则上滑会突然跳回顶部
    var initialFocusArmed by remember { mutableStateOf(true) }
    // 当前展开「删除」按钮的卡片 id
    var deleteTargetId by remember { mutableStateOf<String?>(null) }
    // 删除 / 取消删除后需要重新聚焦的卡片 id
    var pendingFocusId by remember { mutableStateOf<String?>(null) }
    var focusRequestTick by remember { mutableIntStateOf(0) }
    // 长按 / 确认删除时，确认键还处于按下状态：这期间所有确认键事件（含 repeatCount=0 的重复 DOWN）
    // 全部吞掉直到松手，否则重复事件会落到刚获焦的删除按钮或相邻卡片上，导致连续删除 / 误进详情
    var suppressConfirmUntilUp by remember { mutableStateOf(false) }

    fun requestCardFocus(id: String?) {
        pendingFocusId = id
        focusRequestTick++
    }

    fun cancelDelete() {
        val id = deleteTargetId ?: return
        deleteTargetId = null
        requestCardFocus(id)
    }

    fun confirmDelete(index: Int, item: MediaItem) {
        val nextId = items.getOrNull(index + 1)?.id ?: items.getOrNull(index - 1)?.id
        suppressConfirmUntilUp = true
        deleteTargetId = null
        requestCardFocus(nextId)
        onDelete(item)
    }

    // 等列表完成重组/布局后，把焦点还给原卡片或相邻卡片
    LaunchedEffect(items, focusRequestTick) {
        val id = pendingFocusId ?: return@LaunchedEffect
        if (items.none { it.id == id }) return@LaunchedEffect
        withFrameNanos { }
        val requester = cardRequesters[id] ?: return@LaunchedEffect
        if (runCatching { requester.requestFocus() }.isSuccess) {
            pendingFocusId = null
        }
    }

    BackHandler {
        if (deleteTargetId != null) cancelDelete() else onBack()
    }

    Box(
        modifier = modifier.fillMaxSize()
            .onPreviewKeyEvent { event ->
                val keyCode = event.nativeKeyEvent.keyCode
                if (keyCode != android.view.KeyEvent.KEYCODE_DPAD_CENTER &&
                    keyCode != android.view.KeyEvent.KEYCODE_ENTER &&
                    keyCode != android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                ) return@onPreviewKeyEvent false
                if (!suppressConfirmUntilUp) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) suppressConfirmUntilUp = false
                true
            }
    ) {
        PaddedVerticalBringIntoView {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().verticalFocusFallback(listState),
            contentPadding = PaddingValues(start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "__header__") {
                Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                    Spacer(Modifier.width(9.dp))
                    Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (items.isEmpty()) "暂无内容" else "共 ${items.size} 部",
                        color = TextSecondary, fontSize = 12.5.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    if (items.isNotEmpty()) {
                        Text(
                            "长按确定键 / 菜单键删除单条",
                            color = TextSecondary.copy(alpha = 0.62f),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                    if (onClear != null && items.isNotEmpty()) {
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = false,
                            onFocused = {
                                initialFocusArmed = false
                                topScroll.scrollToTop()
                            },
                            onUpKey = { topScroll.scrollToTop() },
                            requester = clearRequester,
                            onClick = onClear,
                            shape = NovaDimens.ShapeControl,
                            backgroundColor = Surface.copy(alpha = 0.5f), focusedBackgroundColor = Accent,
                            restingBorder = remember { Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.20f),
                Accent.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        ) },
                            modifier = Modifier.width(76.dp).height(NovaDimens.HeaderControlHeight),
                        ) { active ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "清空", color = if (active) Color.White else OnSurface.copy(alpha = 0.85f),
                                    fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
                // 历史页观影小结：本月已看 / 最常看类型 / 累计观看（本地统计，不抢焦点）
                if (records.isNotEmpty()) {
                    val summary = remember(records, watchMonthMs, watchTotalMs) {
                        buildWatchSummary(records, watchMonthMs, watchTotalMs)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.width(2.dp).height(11.dp)
                                .clip(RoundedCornerShape(1.dp)).background(Accent.copy(alpha = 0.9f)),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            summary,
                            color = TextSecondary.copy(alpha = 0.92f),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                }
            }

            if (items.isEmpty()) {
                item(key = "__empty__") {
                    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("这里还空着", color = OnSurface.copy(alpha = 0.85f), fontSize = 18.sp,
                                fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            Text(emptyText, color = TextSecondary, fontSize = 13.5.sp)
                            Spacer(Modifier.height(14.dp))
                            Text("按遥控器返回键回到首页", color = TextSecondary.copy(alpha = 0.7f), fontSize = 12.sp)
                        }
                    }
                }
            } else {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    val record = records.getOrNull(index)
                    val deleteVisible = deleteTargetId == item.id
                    val cardRequester = cardRequesters.getOrPut(item.id) { FocusRequester() }
                    Box(Modifier.fillMaxWidth()) {
                        FocusableItem(
                            isFocusTarget = initialFocusArmed && index == 0,
                            leftBoundary = true, rightBoundary = true,
                            upBoundary = index == 0, downBoundary = index == items.lastIndex,
                            onFocused = {
                                initialFocusArmed = false
                                if (index == 0) topScroll.scrollToTop()
                            },
                            // 第一张卡片上按上键：页面没回顶先回顶；已回顶则把焦点交给页头清空按钮
                            onUpKey = if (index == 0) ({
                                if (!topScroll.isAtTop) topScroll.scrollToTop()
                                else runCatching { clearRequester.requestFocus() }
                            }) else null,
                            onLongClick = { deleteTargetId = item.id },
                            onLongKey = {
                                deleteTargetId = item.id
                                // 遥控器按键还按着：屏蔽后续重复事件，松手后再按确定才删除
                                suppressConfirmUntilUp = true
                            },
                            onMenuKey = { deleteTargetId = item.id },
                            requester = cardRequester,
                            onClick = { onItemClick(item) },
                            shape = NovaDimens.ShapeCard, backgroundColor = Surface.copy(alpha = 0.5f),
                            restingBorder = remember { Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.20f),
                Accent.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        ) },
                            focusColor = Color.White,
                            // 通栏行只轻微放大，9dp 溢出被 16dp Gutter 吸收
                            focusScale = TvFocus.SCALE_CONTROL,
                            modifier = Modifier.fillMaxWidth().height(if (record != null) 108.dp else 96.dp),
                        ) {
                            Row(
                                Modifier.fillMaxSize().padding(
                                    start = 12.dp,
                                    end = if (deleteVisible) 102.dp else 12.dp,
                                    top = 10.dp, bottom = 10.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.width(48.dp).height(74.dp).clip(RoundedCornerShape(7.dp))) {
                                    Poster(item.posterUrl, ContentScale.Crop)
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.title, color = Color.White, fontSize = 16.5.sp,
                                        fontWeight = FontWeight.Medium, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    val meta = listOfNotNull(
                                        item.year.takeIf { it.isNotBlank() },
                                        item.region.takeIf { it.isNotBlank() },
                                        item.genres.replace("/", " · ").takeIf { it.isNotBlank() },
                                    ).joinToString(" · ").ifBlank { item.category }
                                    Text(
                                        meta, color = TextSecondary, fontSize = 12.5.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    if (record != null) {
                                        Spacer(Modifier.height(4.dp))
                                        val watchText = buildString {
                                            if (record.episode.name.isNotBlank()) {
                                                append("看到 ").append(record.episode.name)
                                            }
                                            if (record.watchedAt > 0) {
                                                if (isNotBlank()) append(" · ")
                                                append("观看于 ").append(formatWatchTime(record.watchedAt))
                                            }
                                            if (record.canResume) {
                                                if (isNotBlank()) append(" · ")
                                                append("已看 ").append(formatClock(record.positionMs))
                                                if (record.durationMs > 0) append(" / ").append(formatClock(record.durationMs))
                                            }
                                        }
                                        if (watchText.isNotBlank()) {
                                            Text(
                                                watchText, color = TextSecondary.copy(alpha = 0.9f),
                                                fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (record.canResume && record.durationMs > 0) {
                                            Spacer(Modifier.height(5.dp))
                                            Box(
                                                Modifier.fillMaxWidth().height(4.dp)
                                                    .clip(NovaDimens.ShapeBadge)
                                                    .background(Color.White.copy(alpha = 0.16f)),
                                            ) {
                                                Box(
                                                    Modifier.fillMaxWidth(record.fraction).height(4.dp)
                                                        .clip(NovaDimens.ShapeBadge)
                                                        .background(Accent),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (item.hasRating && !deleteVisible) {
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "★ ${item.rating}",
                                        color = com.neotv.app.theme.Gold,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(NovaDimens.ShapeBadge)
                                            .background(Color.Black.copy(alpha = 0.42f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }

                        // 单条删除按钮：浮在卡片右侧，出现后自动获焦；确定删除，左键/返回取消
                        if (deleteVisible) {
                            FocusableItem(
                                isFocusTarget = false,
                                leftBoundary = false, rightBoundary = true, upBoundary = true, downBoundary = true,
                                onFocused = {},
                                onLeftKey = { cancelDelete() },
                                onMenuKey = { cancelDelete() },
                                onClick = { confirmDelete(index, item) },
                                requester = deleteRequester,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = AccentEnd,
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
                                focusScale = TvFocus.SCALE_CARD,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 14.dp)
                                    .width(78.dp)
                                    .height(40.dp),
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "删除", color = Color.White, fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            LaunchedEffect(item.id) {
                                withFrameNanos { }
                                runCatching { deleteRequester.requestFocus() }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private fun formatWatchTime(timestampMs: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestampMs))

/** 历史页观影小结文案：本月已看 / 最常看类型 / 累计观看 */
private fun buildWatchSummary(
    records: List<WatchRecord>,
    watchMonthMs: Long,
    watchTotalMs: Long,
): String {
    val genreCounts = LinkedHashMap<String, Int>()
    records.forEach { rec ->
        rec.item.genres.split('/', '·', ',', '，', '、').forEach { raw ->
            val genre = raw.trim()
            if (genre.isNotEmpty()) genreCounts[genre] = (genreCounts[genre] ?: 0) + 1
        }
    }
    val topGenre = genreCounts.entries.maxByOrNull { it.value }?.key
    return buildString {
        append("本月已看 ")
        append(formatWatchDuration(watchMonthMs))
        if (topGenre != null) {
            append("  ·  最常看 ")
            append(topGenre)
        }
        if (watchTotalMs > 0L) {
            append("  ·  累计观看 ")
            append(formatWatchDuration(watchTotalMs))
        }
    }
}

private fun formatWatchDuration(ms: Long): String {
    if (ms <= 0L) return "0 分钟"
    val totalMinutes = ms / 60_000
    return when {
        totalMinutes < 1 -> "不足 1 分钟"
        totalMinutes < 60 -> "$totalMinutes 分钟"
        else -> {
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            if (minutes == 0L) "$hours 小时" else "$hours 小时 $minutes 分钟"
        }
    }
}

private fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}
