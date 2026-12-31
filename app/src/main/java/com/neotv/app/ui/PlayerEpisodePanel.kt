package com.neotv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.model.Episode
import com.neotv.app.theme.Accent
import com.neotv.app.theme.NovaDimens

/** 选集面板每行集数 */
internal const val episodePanelColumns = 5

/**
 * 播放中选集浮层：与线路/睡眠定时同款透明遮罩 + 网格紧凑卡片。
 * 当前集高亮并挂载 requester（找不到同名集时退回首集），选中其他集即切换播放并关闭；
 * 返回键 / 菜单键关闭。
 */
@Composable
internal fun PlayerEpisodePanel(
    episodes: List<Episode>,
    currentEpisodeName: String?,
    onSelect: (Episode) -> Unit,
    listState: LazyListState = rememberLazyListState(),
    currentRequester: FocusRequester? = null,
) {
    if (episodes.isEmpty()) return
    val rows = remember(episodes, episodePanelColumns) { episodes.chunked(episodePanelColumns) }
    val currentIndex = episodes.indexOfFirst { it.name == currentEpisodeName }
        .let { if (it >= 0) it else 0 }
    val chipWidth = 144.dp
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .pointerInput(Unit) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(modifier = Modifier.width(760.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.width(4.dp).height(16.dp)
                        .clip(NovaDimens.ShapeBadge).background(Accent),
                )
                Spacer(Modifier.width(9.dp))
                Text("选集", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(
                    "共 ${episodes.size} 集 · 当前 ${currentIndex + 1}/${episodes.size} · 返回关闭",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                state = listState,
                modifier = Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(rows) { rowIdx, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { colIdx, episode ->
                            val index = rowIdx * episodePanelColumns + colIdx
                            val isCurrent = index == currentIndex
                            FocusableItem(
                                isFocusTarget = isCurrent,
                                leftBoundary = colIdx == 0,
                                rightBoundary = colIdx == row.lastIndex,
                                upBoundary = rowIdx == 0,
                                downBoundary = rowIdx == rows.lastIndex,
                                onFocused = {},
                                onClick = { onSelect(episode) },
                                requester = if (isCurrent) currentRequester else null,
                                shape = NovaDimens.ShapeControl,
                                backgroundColor = if (isCurrent) {
                                    Accent.copy(alpha = 0.22f)
                                } else {
                                    Color.White.copy(alpha = 0.10f)
                                },
                                focusedBackgroundColor = Accent,
                                focusColor = Color.White,
                                focusBorderEnabled = false,
                                focusScale = 1f,
                                modifier = Modifier.width(chipWidth).height(46.dp),
                            ) { active ->
                                Box(
                                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = episode.name,
                                        color = if (active) Color.White
                                        else if (isCurrent) Accent
                                        else Color.White.copy(alpha = 0.92f),
                                        fontSize = 13.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
