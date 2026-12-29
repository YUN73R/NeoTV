package com.neotv.app.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.neotv.app.R
import com.neotv.app.model.MusicTrack
import com.neotv.app.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * 歌曲 MV 全屏播放页：
 * - 独立 ExoPlayer 实例播放 QQ 音乐 mvUrl 接口拿到的 mp4 直链，不占用音乐播放器实例；
 * - 页面不设可聚焦控件，由返回键直接退出，确定键暂停/播放，左右键 ±5 秒；
 * - 播放时标题/提示自动淡出，暂停时中央出现暂停图标、标题下移渐显、提示上移渐显；
 * - 底边常驻极淡进度条，已播放部分透明度略高。
 */
@Composable
internal fun MusicMvView(
    track: MusicTrack,
    url: String?,
    loading: Boolean,
    error: String?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val keyRequester = remember { FocusRequester() }
    val exo = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { exo.release() } }

    var paused by remember { mutableStateOf(false) }
    var overlayVisible by remember { mutableStateOf(true) }
    var centerIconVisible by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        delay(60)
        for (i in 0 until 10) {
            if (runCatching { keyRequester.requestFocus() }.isSuccess) break
            delay(40)
        }
    }
    BackHandler { onClose() }

    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        runCatching {
            exo.setMediaItem(MediaItem.fromUri(url))
            exo.prepare()
            exo.playWhenReady = true
        }
        paused = false
        overlayVisible = true
        centerIconVisible = false
    }

    // 播放 3 秒后自动隐藏标题与操作提示；暂停时保持显示
    LaunchedEffect(url, paused) {
        if (url.isNullOrBlank() || paused) {
            overlayVisible = true
            return@LaunchedEffect
        }
        delay(3000)
        overlayVisible = false
    }

    // 进度条轮询（无焦点、无滑块）
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        while (true) {
            val dur = exo.duration
            progress = if (dur > 0) (exo.currentPosition.toFloat() / dur).coerceIn(0f, 1f) else 0f
            delay(300)
        }
    }

    fun togglePause() {
        if (url.isNullOrBlank()) return
        paused = !paused
        exo.playWhenReady = !paused
        overlayVisible = paused
        // 暂停即渐显缩小出现，恢复播放立刻开始渐隐放大消失，不做额外延迟
        centerIconVisible = paused
    }

    val maskAlpha by animateFloatAsState(
        targetValue = if (overlayVisible) 1f else 0f,
        animationSpec = tween(220),
        label = "mvMask",
    )

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(keyRequester)
            .focusable(interactionSource = MutableInteractionSource())
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_BACK -> {
                        onClose()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_MENU,
                    -> {
                        togglePause()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!url.isNullOrBlank()) {
                            exo.seekTo((exo.currentPosition - 5_000L).coerceAtLeast(0L))
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!url.isNullOrBlank()) {
                            val dur = exo.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                            exo.seekTo((exo.currentPosition + 5_000L).coerceAtMost(dur))
                            true
                        } else false
                    }
                    else -> false
                }
            },
    ) {
        if (!url.isNullOrBlank()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        player = exo
                    }
                },
            )
        }

        // 顶部 / 底部渐变与标题、提示同步淡入淡出
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(72.dp)
                .alpha(maskAlpha)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.48f), Color.Transparent))),
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(70.dp)
                .alpha(maskAlpha)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.52f)))),
        )

        val showOverlay = overlayVisible && !loading && error == null && !url.isNullOrBlank()
        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(tween(220)) + slideInVertically(initialOffsetY = { -24 }),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Row(
                Modifier.padding(start = 20.dp, top = 14.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_mv),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.width(26.dp).height(13.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "${track.title} - ${track.artist}",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        lineHeight = 13.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            LineHeightStyle.Alignment.Center,
                            LineHeightStyle.Trim.None,
                        ),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(tween(220)) + slideInVertically(initialOffsetY = { 28 }),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Text(
                "确定键播放/暂停 · 左右键快进快退 · 返回键退出",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 14.dp),
            )
        }

        // 中央播放图标：暂停时渐显并由大缩小落定；恢复播放时短暂保留后渐隐放大消失（无焦点）
        AnimatedVisibility(
            visible = centerIconVisible && !loading && error == null && !url.isNullOrBlank(),
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 1.35f, animationSpec = tween(240)),
            exit = fadeOut(tween(240)) + scaleOut(targetScale = 1.35f, animationSpec = tween(240)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.34f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play_rounded),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        // 底边极淡进度条：轨道高透明，已播放部分透明度略低
        if (!url.isNullOrBlank()) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f)),
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(progress)
                        .background(Color.White.copy(alpha = 0.34f)),
                )
            }
        }

        if (loading) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                MusicLoading()
            }
        } else if (error != null || url.isNullOrBlank()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error ?: "暂无MV播放地址", color = TextSecondary, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("按返回键回到播放器", color = TextSecondary.copy(alpha = 0.6f), fontSize = 11.sp)
                }
            }
        }
    }
}
