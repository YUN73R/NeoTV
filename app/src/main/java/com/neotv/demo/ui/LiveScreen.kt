package com.neotv.demo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.neotv.demo.model.MediaItem
import com.neotv.demo.player.PlayerManager
import com.neotv.demo.theme.Accent
import com.neotv.demo.theme.Background
import com.neotv.demo.theme.BackgroundTop
import com.neotv.demo.theme.NovaDimens
import com.neotv.demo.theme.OnSurface
import com.neotv.demo.theme.Surface
import com.neotv.demo.theme.TextSecondary

/**
 * 直播页（极光TV 风格）：左侧频道列表（焦点切到哪个台就换台），右侧实时预览 + 全屏播放。
 */
@Composable
fun LiveScreen(
    channels: List<MediaItem>,
    onBack: () -> Unit,
    onFullScreen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }
    var selectedIndex by remember { mutableStateOf(0) }
    val channelListState = rememberLazyListState()
    val context = LocalContext.current
    val playerManager = remember { PlayerManager(context) }

    DisposableEffect(Unit) { onDispose { playerManager.release() } }
    val current = channels.getOrNull(selectedIndex)
    LaunchedEffect(current?.id) {
        if (current != null) playerManager.play(current.sourceUrl)
    }

    Box(
        modifier = modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(BackgroundTop, Background, Background))
        ),
    ) {
        Column(Modifier.fillMaxSize().padding(start = NovaDimens.Gutter, end = NovaDimens.Gutter, top = 18.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
                Spacer(Modifier.width(9.dp))
                Text("电视直播", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text("${channels.size} 个频道 · 上下换台 · 确认键全屏", color = TextSecondary, fontSize = 12.5.sp)
            }
            Spacer(Modifier.height(14.dp))

            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                PaddedVerticalBringIntoView(topPadding = 8.dp, bottomPadding = 16.dp) {
                LazyColumn(
                    state = channelListState,
                    modifier = Modifier.width(292.dp).fillMaxSize().verticalFocusFallback(channelListState),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(channels, key = { _, item -> item.id }) { index, item ->
                        val selected = index == selectedIndex
                        FocusableItem(
                            isFocusTarget = index == 0,
                            leftBoundary = true, rightBoundary = false,
                            upBoundary = index == 0, downBoundary = index == channels.lastIndex,
                            onFocused = { selectedIndex = index },
                            onClick = { if (selected) onFullScreen(item) else selectedIndex = index },
                            shape = NovaDimens.ShapeCard,
                            backgroundColor = if (selected) Accent.copy(alpha = 0.20f) else Surface,
                            focusedBackgroundColor = Accent,
                            modifier = Modifier.fillMaxWidth().height(60.dp),
                        ) { active ->
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = (index + 1).toString().padStart(2, '0'),
                                    color = if (active) Color.White else Accent,
                                    fontSize = 17.sp, fontWeight = FontWeight.Black,
                                    modifier = Modifier.width(34.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(item.title,
                                        color = if (active || selected) Color.White else OnSurface.copy(alpha = 0.9f),
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.subtitle, color = if (active) Color.White.copy(alpha = 0.75f) else TextSecondary,
                                        fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (selected) {
                                    Box(Modifier.width(8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Accent))
                                }
                            }
                        }
                    }
                }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        Modifier.fillMaxWidth().weight(1f).clip(NovaDimens.ShapePanel).background(Color.Black),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = playerManager.player
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            update = { it.player = playerManager.player },
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            Modifier.align(Alignment.TopStart).fillMaxWidth().height(90.dp).background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                                )
                            )
                        )
                        Column(Modifier.align(Alignment.TopStart).padding(16.dp)) {
                            Text(current?.title.orEmpty(), color = Color.White,
                                fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("正在播放 · 按确认键全屏", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FocusableItem(
                            isFocusTarget = false,
                            leftBoundary = false, rightBoundary = true, upBoundary = false, downBoundary = true,
                            onFocused = {}, onClick = { current?.let { onFullScreen(it) } },
                            shape = NovaDimens.ShapeAction,
                            backgroundColor = Accent, focusedBackgroundColor = Accent,
                            modifier = Modifier.height(NovaDimens.ActionHeight),
                        ) { active ->
                            Box(
                                Modifier.fillMaxHeight().padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("全屏播放", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text("左侧选台即时预览", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
