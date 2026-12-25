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
    /** QQ 音乐专辑 mid：打开专辑详情用 */
    val albumMid: String = "",
    /** QQ 音乐歌手 mid：打开歌手详情用 */
    val singerMid: String = "",
    /** QQ 音乐 MV vid（非空表示该歌曲有 MV） */
    val mvVid: String = "",
    /** 榜单排名（0 表示非榜单来源） */
    val rank: Int = 0,
) {
    val durationText: String
        get() = if (durationSec <= 0) "" else
            "%02d:%02d".format(durationSec / 60, durationSec % 60)
}

/** 推荐歌单：QQ 音乐 PlaylistSquare.GetRecommendFeed 返回 */
data class MusicPlaylist(
    val id: String,
    val title: String,
    val coverUrl: String,
    val creator: String = "",
    val desc: String = "",
    val songCount: Int = 0,
    val playCount: Long = 0L,
    val tags: List<String> = emptyList(),
) {
    val playText: String
        get() = when {
            playCount >= 100_000_000 -> String.format("%.1f亿", playCount / 100_000_000f)
            playCount >= 10_000 -> "${playCount / 10_000}万"
            playCount > 0 -> "$playCount"
            else -> ""
        }
}

/** 精选 MV：QQ 音乐 MvService.MvInfoProServer.GetAllocMvInfo 返回 */
data class MusicMv(
    val vid: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val playCount: Long = 0L,
) {
    val playText: String
        get() = when {
            playCount >= 100_000_000L -> String.format("%.1f亿", playCount / 100_000_000f)
            playCount >= 10_000L -> String.format("%.1f万", playCount / 10_000f)
            playCount > 0L -> playCount.toString()
            else -> ""
        }

    /** 复用现有 MV 全屏播放：以 vid 作为 mvVid 构造一条可播放的曲目 */
    fun toTrack(): MusicTrack = MusicTrack(
        id = "mv_$vid",
        title = title,
        artist = artist,
        coverUrl = coverUrl,
        mvVid = vid,
    )
}

/** 榜单概览：QQ 音乐 GetAll 返回的真实榜单 */
data class MusicRank(
    val topId: Int,
    val title: String,
    val coverUrl: String,
    val listenNum: Long = 0L,
    val updateTime: String = "",
    /** 所属分组：巅峰榜 / 地区榜 / 特色榜 / 全球榜 */
    val groupName: String = "",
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

/** 榜单详情：标题、更新时间、曲目总数与完整歌曲列表 */
data class MusicChart(
    val topId: Int,
    val title: String,
    val updateTime: String = "",
    val updateTips: String = "",
    val totalNum: Int = 0,
    val songs: List<MusicTrack> = emptyList(),
    /** 是否为 MV 榜（条目为 MV 视频：songId 为 0，只有 vid，点击应播放 MV） */
    val isMv: Boolean = false,
)

/** 专辑 / 歌手详情页数据（对应极简TV 的 AlbumInfo / SingerInfo + 歌曲列表） */
data class MusicCatalogPage(
    val mid: String,
    val title: String,
    val subtitle: String = "",
    val coverUrl: String = "",
    val meta: List<String> = emptyList(),
    val desc: String = "",
    val songSum: Int = 0,
    val songs: List<MusicTrack> = emptyList(),
    /** 专辑详情可跳转到歌手页 */
    val singerMid: String = "",
    val actionText: String = "播放全部",
    val sectionTitle: String = "曲目",
    val isSinger: Boolean = false,
    /** 推荐歌单详情（标题/封面/简介来自歌单接口，歌手跳转不适用） */
    val isPlaylist: Boolean = false,
)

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
