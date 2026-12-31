package com.neotv.app.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/** 播放层对外回调：只暴露 UI 需要知道的三件事 */
interface PlayerListener {
    fun onPlayStateChanged(isPlaying: Boolean) {}
    fun onBufferingChanged(buffering: Boolean) {}
    fun onPlaybackEnded() {}
    fun onError(message: String) {}
}

/**
 * 播放层封装：UI 不直接依赖 ExoPlayer，全部通过此类。
 * 换源、重试、进度、错误回调都在这里处理，不动 UI。
 */
class PlayerManager(context: Context) {
    val player: ExoPlayer = run {
        // 允许跨协议重定向（如 https 的聚合地址 302 跳到 http 的真实流），
        // 否则 Media3 默认会拒绝这类降级跳转，导致虎牙等直播源报 302 播不了
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        val dataSourceFactory = AdFilteringDataSource.Factory(
            DefaultDataSource.Factory(context.applicationContext, httpFactory)
        )
        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_ALL)
                    .build(),
                true,
            )
            .build()
    }.apply {
        setHandleAudioBecomingNoisy(true)
    }

    /** 当前播放倍速（同一播放器实例内换源/重试保持） */
    private var speed: Float = 1.0f

    /** 起播；startPositionMs > 0 时从上次看到的位置续播 */
    fun play(url: String, startPositionMs: Long = 0L) {
        if (url.isBlank()) return
        val start = startPositionMs.coerceAtLeast(0L)
        if (start > 0L) player.setMediaItem(MediaItem.fromUri(url), start)
        else player.setMediaItem(MediaItem.fromUri(url))
        player.setPlaybackSpeed(speed)
        player.prepare()
        player.playWhenReady = true
    }

    /** 设置播放倍速（0.25x ~ 3x），换媒体后仍保持 */
    fun setSpeed(value: Float) {
        speed = value.coerceIn(0.25f, 3.0f)
        player.setPlaybackSpeed(speed)
    }

    /** 出错后重试当前媒体 */
    fun retry() {
        player.prepare()
        player.playWhenReady = true
    }

    fun pause() {
        player.playWhenReady = false
    }

    /** 立即停止当前播放（切歌时先停掉上一首，等新歌解析完成再 play） */
    fun stop() {
        player.stop()
    }

    fun play() {
        player.playWhenReady = true
    }

    fun togglePlayPause() {
        // 用 playWhenReady 判断播放意图：缓冲中 isPlaying 会是 false，按旧逻辑会把「暂停」变成「播放」
        if (player.playWhenReady) player.pause() else player.play()
    }

    /** 从头播放当前媒体（历史提示里的「从头开始」用） */
    fun seekToStart() {
        player.seekTo(0L)
    }

    /** 相对当前进度跳转，自动夹在 0..duration 之间。直播流（duration 未知）忽略负值越界。 */
    fun seekBy(deltaMs: Long) {
        val duration = player.duration
        val target = player.currentPosition + deltaMs
        val clamped = if (duration > 0) target.coerceIn(0L, duration) else target.coerceAtLeast(0L)
        player.seekTo(clamped)
    }

    val isPlaying: Boolean get() = player.isPlaying
    val currentPositionMs: Long get() = player.currentPosition.coerceAtLeast(0L)
    val durationMs: Long get() = player.duration

    /** 注册监听；返回的 Player.Listener 交给调用方在销毁时移除 */
    fun addListener(listener: PlayerListener): Player.Listener {
        val raw = object : Player.Listener {
            // 上报「播放意图」(playWhenReady)：缓冲时不会把暂停图标错显示成播放图标
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                listener.onPlayStateChanged(playWhenReady)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                listener.onBufferingChanged(playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_ENDED) listener.onPlaybackEnded()
            }

            override fun onPlayerError(error: PlaybackException) {
                listener.onError("${error.errorCodeName} · ${error.message?.take(80).orEmpty()}")
            }
        }
        player.addListener(raw)
        return raw
    }

    fun removeListener(listener: Player.Listener) {
        player.removeListener(listener)
    }

    fun release() {
        player.release()
    }
}
