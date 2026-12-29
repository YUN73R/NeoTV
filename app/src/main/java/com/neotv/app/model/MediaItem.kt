package com.neotv.app.model

import androidx.compose.runtime.Immutable

/**
 * 统一媒体模型：首页卡片、详情、播放页共用。
 *
 * 元数据来自豆瓣（标题/海报/评分/简介），播放地址来自播放源配置；
 * sourceUrl 在选中剧集后填入，kind 决定播放形态。
 *
 * 标 @Immutable：实例字段全部只读、列表按不可变使用，
 * 让 Compose 能对各页面里大量复用它的卡片/行做跳过重组（首页整页常驻组合后尤其关键）。
 */
@Immutable
data class MediaItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val kind: MediaKind = MediaKind.VOD,
    val sourceUrl: String = "",
    val category: String = "",
    val posterUrl: String = "",
    val rating: String = "",
    val year: String = "",
    val genres: String = "",
    val director: String = "",
    val actors: String = "",
    val intro: String = "",
    val region: String = "",
    /** 直播频道分组（央视 / 卫视 / 新闻…），仅直播频道使用 */
    val group: String = "",
    /** 直播备用地址：主地址播放失败时按顺序尝试 */
    val altUrls: List<String> = emptyList(),
    /** 直播频道号（从 1 开始，按分组和原始顺序编号） */
    val channelNo: Int = 0,
) {
    /** 评分是否可用（未上映 / 评价人数不足时豆瓣返回 0） */
    val hasRating: Boolean
        get() = rating.isNotBlank() && (rating.toFloatOrNull() ?: 0f) > 0f
    /** 卡片上展示的第二行：优先年份/类型，退回到 subtitle */
    val displaySubtitle: String
        get() = listOf(year, genres).filter { it.isNotBlank() }.joinToString(" · ")
            .ifBlank { subtitle }
}

enum class MediaKind {
    LIVE, VOD
}

/** 一个播放源站点解析出的剧集列表 */
data class PlaySource(
    val key: String,
    val name: String,
    val episodes: List<Episode>,
    val errorMessage: String = "",
) {
    val available: Boolean get() = episodes.isNotEmpty()
}

data class Episode(val name: String, val url: String)

/** 豆瓣详情（页面展示用） */
data class MediaDetail(
    val item: MediaItem,
    val sources: List<PlaySource> = emptyList(),
    val loadingSources: Boolean = false,
    /** 已完成的源数量（渐进式展示用） */
    val queriedSources: Int = 0,
    /** 参与查询的源总数 */
    val totalSources: Int = 0,
    /** false 表示全部源都没匹配到，sources 是兜底测试流 */
    val sourcesMatched: Boolean = true,
)

/** 首页一个横向分类行 */
@Immutable
data class MediaRow(val title: String, val items: List<MediaItem>)
