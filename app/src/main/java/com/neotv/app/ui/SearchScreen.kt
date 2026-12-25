package com.neotv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.model.MediaItem
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Gold
import com.neotv.app.theme.Background
import com.neotv.app.theme.BackgroundTop
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.OnSurface
import com.neotv.app.theme.Surface
import com.neotv.app.theme.TextSecondary
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.delay

/**
 * 搜索页：输入即搜（防抖在顶层做），没有搜索按钮。
 *  - 空输入：展示搜索历史 + 热门搜索，点一个词直接搜
 *  - 有输入：下方直接出结果网格（5 列海报卡，与片库一致）
 *  - 焦点：进来先落在输入框；点热门词或按确认/下键后焦点自动进结果区；
 *          从详情返回搜索页时焦点停在刚才点的那部影片上，结果和关键词都还在
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    keyword: String,
    results: List<MediaItem>,
    searching: Boolean,
    searchedKeyword: String,
    history: List<String>,
    hotKeywords: List<String>,
    onKeywordChange: (String) -> Unit,
    onKeywordPicked: (String) -> Unit,
    onResultClick: (MediaItem) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current

    // 输入法是否真的可见（不是我们自己记的状态：按返回键时 IME 可能自己收起，
    // 必须读系统 insets，否则返回键会连续两三次都被当成「先收键盘」而退不出去）
    var imeVisible by remember { mutableStateOf(false) }
    DisposableEffect(view) {
        val listener = ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            insets
        }
        ViewCompat.requestApplyInsets(view)
        onDispose { ViewCompat.setOnApplyWindowInsetsListener(view, null) }
    }

    // 键盘可见时返回键先收键盘、不退出；键盘已收起才回上一页。
    // IME 自己处理返回键时会先收起，insets 监听会把 imeVisible 更新掉，下一发返回键才退出。
    BackHandler {
        if (imeVisible) keyboard?.hide() else onBack()
    }

    // 从详情返回时结果已经在，焦点直接给第一条结果；否则先聚焦输入框。
    // autoFocusGrid 只在进入页面时取一次：避免首条结果先拿到焦点、又立刻被输入框抢回去。
    val autoFocusGrid = remember { results.isNotEmpty() }
    var pendingGridFocus by remember { mutableStateOf(autoFocusGrid) }
    var inputFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(180)
        if (!autoFocusGrid) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else {
            // 从详情返回、结果已经在：焦点给结果，键盘保持收起
            keyboard?.hide()
        }
    }

    // 搜索真正完成且没有结果时，焦点回到输入框，避免悬空；
    // 用 settled（searchedKeyword == 当前输入）判断，点热门词后正在等待结果的阶段不会误抢焦点
    LaunchedEffect(searching, results, keyword, searchedKeyword) {
        val trimmed = keyword.trim()
        val settled = !searching && trimmed.isNotEmpty() && searchedKeyword == trimmed
        if (settled && results.isEmpty()) {
            pendingGridFocus = false
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    fun goResults() {
        if (results.isNotEmpty()) {
            // 有结果才收键盘并把焦点交给结果卡；没结果时保持键盘，让用户直接改词
            keyboard?.hide()
            pendingGridFocus = true
            focusManager.clearFocus()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize().padding(start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 18.dp)) {
            // 标题行
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                Spacer(Modifier.width(9.dp))
                Text("搜索", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text("输入即搜 · 豆瓣影视库", color = TextSecondary, fontSize = 12.5.sp)
            }
            Spacer(Modifier.height(12.dp))

            // 搜索框（没有搜索按钮，输入自动出结果）
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.weight(1f).height(52.dp)
                        .clip(NovaDimens.ShapeAction)
                        .background(Surface.copy(alpha = 0.5f))
                        .border(
                            1.5.dp,
                            if (inputFocused) Accent else Color.White.copy(alpha = 0.10f),
                            NovaDimens.ShapeAction,
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = keyword,
                        onValueChange = onKeywordChange,
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { goResults() }),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                            .focusRequester(focusRequester)
                            .onFocusChanged {
                                inputFocused = it.isFocused
                                // 键盘生命周期跟着输入框焦点走：获焦才弹，失焦立即收起
                                if (it.isFocused) keyboard?.show() else keyboard?.hide()
                            }
                            .onPreviewKeyEvent { event ->
                                val native = event.nativeKeyEvent
                                if (native.action != android.view.KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                                when (native.keyCode) {
                                    // 下：收起软键盘，把焦点交给下方结果（或热门/历史词）
                                    android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                                    -> {
                                        if (results.isNotEmpty() || hotKeywords.isNotEmpty() || history.isNotEmpty()) {
                                            keyboard?.hide()
                                            focusManager.moveFocus(FocusDirection.Down)
                                            true
                                        } else false
                                    }
                                    // 确认键：收起软键盘并进入结果区
                                    android.view.KeyEvent.KEYCODE_ENTER,
                                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                    -> {
                                        goResults()
                                        true
                                    }
                                    else -> false
                                }
                            },
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (keyword.isEmpty()) {
                                    Text("输入片名，边输边搜", color = TextSecondary, fontSize = 15.sp)
                                }
                                innerTextField()
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (keyword.isBlank()) {
                    // 空态：搜索历史 + 热门搜索
                    Column {
                        if (history.isNotEmpty()) {
                            Text("搜索历史", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(9.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                history.forEach { kw ->
                                    KeywordChip(kw, onClick = {
                                        keyboard?.hide()
                                        onKeywordPicked(kw)
                                        pendingGridFocus = true
                                    })
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                        }
                        if (hotKeywords.isNotEmpty()) {
                            Text("热门搜索", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(9.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                hotKeywords.forEach { kw ->
                                    KeywordChip(kw, onClick = {
                                        keyboard?.hide()
                                        onKeywordPicked(kw)
                                        pendingGridFocus = true
                                    })
                                }
                            }
                        }
                        if (history.isEmpty() && hotKeywords.isEmpty()) {
                            Text("输入片名开始搜索", color = TextSecondary, fontSize = 14.sp,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                } else {
                    val trimmed = keyword.trim()
                    val settled = !searching && searchedKeyword == trimmed
                    Column(Modifier.fillMaxSize()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (settled) "搜索结果 · ${results.size} 部" else "正在搜索…",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            )
                            if (searching && searchedKeyword.isNotBlank()) {
                                Spacer(Modifier.width(10.dp))
                                Text("搜索中…", color = Gold, fontSize = 12.5.sp)
                            }
                        }
                        if (results.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (settled) "没有找到《$trimmed》相关的影片" else "正在豆瓣搜索《$trimmed》…",
                                        color = OnSurface.copy(alpha = 0.9f), fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = if (settled) "换个片名试试，或检查有没有打错字" else "马上就好",
                                        color = TextSecondary, fontSize = 13.sp,
                                    )
                                }
                            }
                        } else {
                            PaddedVerticalBringIntoView(topPadding = 10.dp, bottomPadding = 24.dp) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(5),
                                state = gridState,
                                modifier = Modifier.fillMaxSize().verticalFocusFallback(gridState),
                                // 外层 Column 已统一 NovaDimens.Gutter，这里水平不再重复加边距
                                contentPadding = PaddingValues(top = 10.dp, bottom = 26.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(results, key = { _, item -> item.id }) { index, item ->
                                    PosterCard(
                                        item = item,
                                        isFocusTarget = pendingGridFocus && index == 0,
                                        isFirst = index % 5 == 0,
                                        isLast = index % 5 == 4 || index == results.lastIndex,
                                        onFocused = { if (index == 0) pendingGridFocus = false },
                                        onClick = { onResultClick(item) },
                                        modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun KeywordChip(keyword: String, onClick: () -> Unit) {
    // 与首页频道 tab 同款的常驻淡渐变描边
    val idleBorder = remember { Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.20f),
                Accent.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        ) }
    FocusableItem(
        isFocusTarget = false,
        leftBoundary = false, rightBoundary = false,
        upBoundary = false, downBoundary = false,
        onFocused = {}, onClick = onClick,
        shape = NovaDimens.ShapeControl,
        backgroundColor = Surface.copy(alpha = 0.5f),
        focusedBackgroundColor = Accent,
        focusColor = Color.White,
        restingBorder = idleBorder,
        modifier = Modifier.height(NovaDimens.ChipHeight),
    ) { active ->
        Box(
            Modifier.fillMaxHeight().padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = keyword,
                color = if (active) Color.White else OnSurface.copy(alpha = 0.86f),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
