package com.neotv.app.model

/** 歌曲：QQ 音乐搜索/榜单的统一模型 */
data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val coverUrl: String = "",
    val durationSec: Int = 0,
    /** QQ 音乐 mid：取播放地址与歌词用 */
    val mid: String = "",
    /** 榜单排名（0 表示非榜单来源） */
    val rank: Int = 0,
) {
    val durationText: String
        get() = if (durationSec <= 0) "" else
            "%02d:%02d".format(durationSec / 60, durationSec % 60)
}

/** 榜单概览：QQ 音乐 GetAll 返回的真实榜单 */
data class MusicRank(
    val topId: Int,
    val title: String,
    val coverUrl: String,
    val listenNum: Long = 0L,
    val updateTime: String = "",
    val songs: List<MusicTrack> = emptyList(),
) {
    val listenText: String
        get() = when {
            listenNum >= 100_000_000 -> String.format("%.1f亿", listenNum / 100_000_000f)
            listenNum >= 10_000 -> "${listenNum / 10_000}万"
            listenNum > 0 -> "$listenNum"
            else -> ""
        }
}

/** 播放地址解析结果 */
data class MusicPlaySource(
    val url: String,
    /** qq = QQ 音乐直链；kwood = 无损站兜底 */
    val from: String,
    /** 无损 / HQ / 标准 */
    val quality: String,
)

/** LRC 歌词行 */
data class LyricLine(val timeMs: Long, val text: String)
