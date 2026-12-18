package com.neotv.demo.data

import com.neotv.demo.config.AppConfig
import com.neotv.demo.config.SourceSite
import com.neotv.demo.model.MediaItem
import com.neotv.demo.model.MediaRow
import com.neotv.demo.model.RecommendMeta
import com.neotv.demo.model.RecommendPage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * 统一数据入口：UI 只依赖它，不关心数据来自豆瓣、播放源还是本地存储。
 */
class MediaRepository(
    private val douban: DoubanApi = DoubanApi(),
    private val sources: PlaySourceRepository = PlaySourceRepository(),
    private val store: AppStore,
    private val live: LiveRepository = LiveRepository(store),
) {
    suspend fun getHomeRows(): Pair<List<MediaItem>, List<MediaRow>> {
        val banner = runCatching { douban.loadWeekly() }.getOrDefault(emptyList())
        val rows = coroutineScope {
            AppConfig.DOUBAN_TABS.map { tab ->
                async { MediaRow(tab.title, douban.loadTab(tab)) }
            }.awaitAll().filter { it.items.isNotEmpty() }
        }
        return banner to rows
    }

    /** 豆瓣详情（评分/导演/主演/简介/地区），失败时回退到列表里的数据 */
    suspend fun getDoubanDetail(item: MediaItem): MediaItem =
        runCatching { douban.loadDetail(item.id, item) }.getOrDefault(item)

    /** 渐进式查询全部播放源（内置 19 个 + 自定义），每查完一个源就推一次 */
    fun resolveSources(item: MediaItem, configured: List<SourceSite>): Flow<SourceResolveState> =
        sources.resolve(item, configured)

    /** 搜索结果为空时返回兜底提示由 UI 处理，这里只返回数据 */
    suspend fun search(keyword: String): List<MediaItem> =
        runCatching { douban.search(keyword) }.getOrDefault(emptyList())

    /** 加载直播频道（缓存优先，失败回退内置测试流） */
    suspend fun getChannels(customM3uUrl: String = store.m3uUrl): LiveChannels =
        live.loadChannels(customM3uUrl)

    /** 强制刷新直播频道列表；失败返回 null */
    suspend fun refreshChannels(customM3uUrl: String = store.m3uUrl): LiveChannels? =
        live.refreshChannels(customM3uUrl)

    /** 公开频道缓存是否过期，需要后台刷新 */
    fun isLiveCacheStale(): Boolean = live.isPublicCacheStale()

    /** 推荐页筛选元数据（失败时返回内置兜底选项） */
    suspend fun getRecommendMeta(): RecommendMeta =
        runCatching { douban.loadRecommendMeta() }.getOrNull() ?: RecommendMeta.fallback()

    /** 推荐列表一页（异常交给 UI 展示重试态） */
    suspend fun getRecommendPage(
        categoryId: String,
        type: String,
        area: String,
        year: String,
        sortName: String,
        start: Int,
        count: Int = 20,
    ): RecommendPage = douban.loadRecommendPage(categoryId, type, area, year, sortName, start, count)
}
