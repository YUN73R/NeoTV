package com.neotv.demo.model

/** 推荐页三个一级分类：豆瓣的 movie / tv / 综艺（接口仍走 tv/recommend + 形式=综艺） */
enum class RecommendCategory(val id: String, val label: String, val seedTag: String) {
    MOVIE("movie", "电影", "电影"),
    TV("tv", "电视剧", "电视剧"),
    PROGRAM("program", "综艺", "综艺");

    companion object {
        fun fromId(id: String): RecommendCategory = entries.firstOrNull { it.id == id } ?: MOVIE
    }
}

/** 排序选项：name 传给接口，text 给用户看 */
data class RecommendSort(val name: String, val text: String)

/** 某个一级分类下的类型 / 地区 / 排序选项 */
data class RecommendCategoryFilters(
    val category: RecommendCategory,
    val types: List<String>,
    val areas: List<String>,
    val sorts: List<RecommendSort>,
)

/** 推荐页全部筛选元数据 */
data class RecommendMeta(
    val categories: List<RecommendCategoryFilters>,
    val years: List<String>,
) {
    fun filtersOf(categoryId: String): RecommendCategoryFilters {
        val category = RecommendCategory.fromId(categoryId)
        return categories.firstOrNull { it.category == category }
            ?: fallback().categories.first { it.category == category }
    }

    companion object {
        private val COMMON_AREAS = listOf(
            "全部", "华语", "欧美", "国外", "韩国", "日本", "中国大陆", "中国香港", "美国", "英国",
            "泰国", "中国台湾", "意大利", "法国", "德国", "西班牙", "俄罗斯", "瑞典", "巴西",
            "丹麦", "印度", "加拿大", "爱尔兰", "澳大利亚",
        )
        private val COMMON_YEARS = listOf(
            "全部", "2020年代", "2026", "2025", "2024", "2023", "2022", "2021", "2020", "2019",
            "2010年代", "2000年代", "90年代", "80年代", "70年代", "60年代", "更早",
        )

        /** 接口失败时的兜底选项，保证筛选区仍可使用 */
        fun fallback(): RecommendMeta = RecommendMeta(
            categories = listOf(
                RecommendCategoryFilters(
                    RecommendCategory.MOVIE,
                    types = listOf(
                        "全部", "喜剧", "爱情", "悬疑", "动作", "科幻", "动画", "剧情", "惊悚", "犯罪",
                        "恐怖", "战争", "奇幻", "冒险", "家庭", "历史", "音乐", "歌舞", "武侠", "古装", "灾难", "纪录",
                    ),
                    areas = COMMON_AREAS,
                    sorts = listOf(
                        RecommendSort("T", "综合排序"), RecommendSort("U", "近期热度"),
                        RecommendSort("R", "首映时间"), RecommendSort("S", "高分优先"),
                    ),
                ),
                RecommendCategoryFilters(
                    RecommendCategory.TV,
                    types = listOf(
                        "全部", "喜剧", "爱情", "悬疑", "动画", "武侠", "古装", "家庭", "犯罪", "科幻",
                        "恐怖", "历史", "战争", "动作", "冒险", "传记", "剧情", "奇幻", "惊悚", "灾难", "歌舞", "音乐",
                    ),
                    areas = COMMON_AREAS,
                    sorts = listOf(
                        RecommendSort("T", "综合排序"), RecommendSort("U", "近期热度"),
                        RecommendSort("R", "首播时间"), RecommendSort("S", "高分优先"),
                    ),
                ),
                RecommendCategoryFilters(
                    RecommendCategory.PROGRAM,
                    types = listOf("全部", "真人秀", "脱口秀", "音乐", "歌舞"),
                    areas = COMMON_AREAS,
                    sorts = listOf(
                        RecommendSort("T", "综合排序"), RecommendSort("U", "近期热度"),
                        RecommendSort("R", "首播时间"), RecommendSort("S", "高分优先"),
                    ),
                ),
            ),
            years = COMMON_YEARS,
        )
    }
}

/** 推荐列表一页数据；nextStart 按接口原始返回条数推进，过滤掉混入的豆列不影响翻页 */
data class RecommendPage(
    val items: List<MediaItem>,
    val nextStart: Int,
    val hasMore: Boolean,
    val total: Int? = null,
)
