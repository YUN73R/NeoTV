package com.neotv.app.model

/** 一条观看历史：影片 + 上次播放的剧集/进度/观看时间，用于历史页展示与续播。 */
data class WatchRecord(
    val item: MediaItem,
    val episode: Episode = Episode("", ""),
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedAt: Long = 0L,
    /** 上次播放实际选中的线路地址；播放中换线路后同步更新，历史直接续播时优先使用 */
    val lineUrl: String = "",
) {
    /** 与播放器保存进度使用的 key 保持一致 */
    val progressKey: String get() = "${item.id}_${episode.name}"

    /** 续播地址：优先使用记住的线路；旧版历史没有 lineUrl 字段（Gson 反序列化为 null）时回退到剧集地址 */
    val playbackUrl: String get() = lineUrl?.takeIf { it.isNotBlank() } ?: episode.url

    /** 有可用播放地址时，历史页可直接进入播放器续播 */
    val canResume: Boolean get() = episode.name.isNotBlank() && playbackUrl.isNotBlank()

    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}
