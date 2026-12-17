package com.neotv.demo.data

import com.neotv.demo.model.MediaItem
import com.neotv.demo.model.RecommendPage

/**
 * 推荐分页器：豆瓣 movie/recommend、tv/recommend 单个查询条件最多只能翻到 500 条
 * （start>=500 返回空，total 也固定封顶 500），单条件翻到 500 就到底了。
 *
 * 这里把同一组筛选拆成多个子查询串起来：
 * 1. 先按用户当前排序翻到上限；
 * 2. 再依次换其它排序，拿不一样的结果集；
 * 3. 年代为「全部」时，继续按年代分桶（2020年代 / 2025 / ...）逐个翻。
 * 跨子查询按影片 id 去重，对 UI 表现成一个没有 500 上限的连续列表。
 */
class RecommendPager(
    private val categoryId: String,
    private val type: String,
    private val area: String,
    private val year: String,
    private val sortName: String,
    sorts: List<String>,
    years: List<String>,
    private val pageSize: Int = 20,
    private val maxRequestsPerPage: Int = 6,
    private val load: suspend (
        categoryId: String,
        type: String,
        area: String,
        year: String,
        sortName: String,
        start: Int,
        count: Int,
    ) -> RecommendPage,
) {
    private data class Source(val year: String, val sort: String)

    private val sources: List<Source> = buildSources(sorts, years)
    private var sourceIndex = 0
    private var start = 0
    private val seenIds = HashSet<String>()

    private fun buildSources(sorts: List<String>, years: List<String>): List<Source> {
        val sortOrder = (listOf(sortName) + sorts + listOf("T", "U", "R", "S")).distinct()
        val result = ArrayList<Source>()
        if (year != "全部") {
            // 已限定年代：同条件最多 500 条，依次借其它排序拿到更多不同影片
            sortOrder.forEach { result += Source(year, it) }
        } else {
            // 年代「全部」：先用用户当前排序，再换其它排序；仍不够时按年代分桶逐个翻
            sortOrder.forEach { result += Source("全部", it) }
            years.filter { it.isNotBlank() && it != "全部" }.forEach { bucket ->
                sortOrder.forEach { result += Source(bucket, it) }
            }
        }
        return result
    }

    suspend fun loadPage(count: Int = pageSize): RecommendPage {
        val collected = ArrayList<MediaItem>()
        var requests = 0
        while (collected.size < count && sourceIndex < sources.size && requests < maxRequestsPerPage) {
            val source = sources[sourceIndex]
            val requestStart = start
            val page = load(categoryId, type, area, source.year, source.sort, requestStart, count)
            requests++
            for (item in page.items) {
                if (item.id.isNotBlank() && seenIds.add(item.id)) collected += item
            }
            start = page.nextStart
            // 当前子查询已到上限 / 返回空 / 位置不再前进：切到下一个子查询
            if (!page.hasMore || page.nextStart <= requestStart) {
                sourceIndex++
                start = 0
            }
        }
        return RecommendPage(
            items = collected,
            nextStart = start,
            // 还有子查询没翻完就一直能继续加载；total 不返回（接口的 500 不是真实总数），由 UI 显示已加载数量
            hasMore = sourceIndex < sources.size,
            total = null,
        )
    }
}
