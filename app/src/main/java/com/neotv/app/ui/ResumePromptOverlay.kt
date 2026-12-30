package com.neotv.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.neotv.app.model.WatchRecord
import com.neotv.app.theme.Accent
import com.neotv.app.theme.Background
import com.neotv.app.theme.Gold
import com.neotv.app.theme.NovaDimens
import com.neotv.app.theme.Surface
import com.neotv.app.theme.SurfaceLight
import com.neotv.app.theme.TextSecondary
import com.neotv.app.theme.TvFocus
import kotlinx.coroutines.delay

private const val RESUME_PROMPT_SECONDS = 10

/**
 * 冷启动一次性「最近观看」悬浮卡：首页底部居中横条，默认直接获焦，按 OK 立即续播；
 * 10 秒倒计时自动关闭，任意方向键移走焦点或按返回键也立即关闭，不占用首页排版空间。
 */
@Composable
fun BoxScope.ResumePromptOverlay(
    record: WatchRecord,
    visible: Boolean,
    onDismiss: () -> Unit,
    onResume: (WatchRecord) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    // 焦点保险：首页顶栏首次也有一处 isFocusTarget，这里稍晚再抢一次确保浮层默认获焦
    LaunchedEffect(visible, record) {
        if (!visible) return@LaunchedEffect
        delay(180)
        runCatching { focusRequester.requestFocus() }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)) +
            slideInVertically(tween(280, easing = TvFocus.SCROLL_EASING)) { it / 3 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 3 },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 22.dp)
            .width(600.dp)
            .height(78.dp),
    ) {
        ResumePromptCard(
            record = record,
            canFocus = visible,
            focusRequester = focusRequester,
            onDismiss = onDismiss,
            onResume = onResume,
        )
    }
}

@Composable
private fun ResumePromptCard(
    record: WatchRecord,
    canFocus: Boolean,
    focusRequester: FocusRequester,
    onDismiss: () -> Unit,
    onResume: (WatchRecord) -> Unit,
) {
    var secondsLeft by remember(record) { mutableIntStateOf(RESUME_PROMPT_SECONDS) }
    LaunchedEffect(record) {
        for (s in RESUME_PROMPT_SECONDS downTo 1) {
            secondsLeft = s
            delay(1000)
        }
        onDismiss()
    }
    // 主背景色系的渐变半透明底：轻微透出底层氛围，又不至于让卡片文字串上来
    val idleBrush = remember(Background, Surface) {
        Brush.horizontalGradient(
            listOf(
                Background.copy(alpha = 0.95f),
                Background.copy(alpha = 0.89f),
                Surface.copy(alpha = 0.82f),
            ),
        )
    }
    val focusedBrush = remember(Surface, SurfaceLight) {
        Brush.horizontalGradient(
            listOf(
                Surface.copy(alpha = 0.96f),
                Surface.copy(alpha = 0.90f),
                SurfaceLight.copy(alpha = 0.84f),
            ),
        )
    }
    FocusableItem(
        isFocusTarget = true,
        leftBoundary = true, rightBoundary = true, upBoundary = true, downBoundary = true,
        // 任意方向键都关闭浮层并归位焦点，不让焦点飞到被遮住的首页内容上
        onLeftKey = onDismiss,
        onRightKey = onDismiss,
        onUpKey = onDismiss,
        onDownKey = onDismiss,
        onLostFocus = onDismiss,
        onFocused = {},
        onClick = { onResume(record) },
        requester = focusRequester,
        canFocusEnabled = canFocus,
        shape = NovaDimens.ShapePanel,
        backgroundColor = Surface,
        backgroundBrush = idleBrush,
        focusedBackgroundColor = SurfaceLight,
        focusedBackgroundBrush = focusedBrush,
        focusColor = Gold,
        focusScale = TvFocus.SCALE_WIDE,
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(
            Modifier.fillMaxSize().padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(46.dp).height(66.dp)
                    .clip(NovaDimens.ShapePoster)
                    .background(SurfaceLight),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(record.item.posterUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // 压扁后改为横向紧凑排布：标签 + 片名一行，倒计时靠右
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("继续观看", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = record.item.title,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("$secondsLeft 秒后关闭", color = TextSecondary, fontSize = 11.sp)
                }
                Spacer(Modifier.height(4.dp))
                val sub = buildList {
                    if (record.episode.name.isNotBlank()) add(record.episode.name)
                    add("上次看到 ${formatResumeTime(record.positionMs)}")
                }.joinToString(" · ")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = sub,
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("按 OK 键继续", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(record.fraction.coerceAtLeast(0.05f)).fillMaxHeight()
                            .clip(CircleShape).background(Accent),
                    )
                }
            }
        }
    }
}

private fun formatResumeTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0L)
    return "%02d:%02d".format(total / 60, total % 60)
}
