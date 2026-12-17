package com.neotv.demo.model

/** 一条观看历史：影片 + 上次播放的剧集/进度/观看时间，用于历史页展示与续播。 */
data class WatchRecord(
    val item: MediaItem,
    val episode: Episode = Episode("", ""),
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedAt: Long = 0L,
) {
    /** 与播放器保存进度使用的 key 保持一致 */
    val progressKey: String get() = "${item.id}_${episode.name}"

    /** 有可用播放地址时，历史页可直接进入播放器续播 */
    val canResume: Boolean get() = episode.name.isNotBlank() && episode.url.isNotBlank()

    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}
