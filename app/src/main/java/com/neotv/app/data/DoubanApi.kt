package com.neotv.app.data

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import com.neotv.app.config.AppConfig
import com.neotv.app.model.MediaItem
import com.neotv.app.model.RecommendCategory
import com.neotv.app.model.RecommendCategoryFilters
import com.neotv.app.model.RecommendMeta
import com.neotv.app.model.RecommendPage
import com.neotv.app.model.RecommendSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** 豆瓣 rexxar 接口的原始返回结构（只声明用得上的字段） */
private data class DoubanSubject(
    val id: String?,
    val title: String?,
    val pic: DoubanPic?,
    @SerializedName("cover_url") val coverUrl: String?,
    val rating: DoubanRating?,
    @SerializedName("card_subtitle") val cardSubtitle: String?,
    val intro: String?,
    val year: String?,
    val genres: List<String>?,
    val durations: List<String>?,
    val directors: List<DoubanPerson>?,
    val actors: List<DoubanPerson>?,
    val countries: List<String>?,
    // 推荐接口会混入 type=playlist / list_type=ugc_doulist 的豆列条目，需要过滤
    val type: String? = null,
    @SerializedName("list_type") val listType: String? = null,
)

private data class DoubanPic(val normal: String?, val large: String?)
private data class DoubanRating(val value: Double?)
private data class DoubanPerson(val name: String?)

private data class DoubanListResponse(val items: List<DoubanSubject>? = null)

private data class RecommendResponse(
    val items: List<DoubanSubject>? = null,
    val total: Int? = null,
    val sorts: List<RecommendSortJson>? = null,
    @SerializedName("recommend_categories") val recommendCategories: List<RecommendCategoryJson>? = null,
)

private data class RecommendSortJson(val name: String? = null, val text: String? = null)

private data class RecommendCategoryJson(
    val type: String? = null,
    val data: List<RecommendCategoryData>? = null,
)

private data class RecommendCategoryData(
    val text: String? = null,
    val tags: List<String>? = null,
)

private data class FilterTagsResponse(val tags: List<FilterTagGroup>? = null)
private data class FilterTagGroup(val type: String? = null, val tags: List<String>? = null)

/**
 * 豆瓣数据源：只负责「影视信息 + 封面图」，不碰播放地址。
 * 使用 rexxar 移动接口，直连可用；带 UA / Referer 头模拟移动端。
 */
class DoubanApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson(),
) {
    private fun get(path: String): String? {
        val request = Request.Builder()
            .url(AppConfig.DOUBAN_BASE + path)
            .header("User-Agent", AppConfig.UA)
            .header("Referer", AppConfig.DOUBAN_REFERER)
            .header("Accept", "application/json")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w("NeoTVNet", "douban ${response.code} $path")
                    return null
                }
                response.body?.string()
            }
        } catch (e: Exception) {
            Log.w("NeoTVNet", "douban failed: ${e.message}")
            null
        }
    }

    /** 分类列表：subject/recent_hot/{url} */
    suspend fun loadTab(tab: AppConfig.DoubanTab): List<MediaItem> = withContext(Dispatchers.IO) {
        val encodedCategory = URLEncoder.encode(tab.category, "UTF-8")
        val encodedType = URLEncoder.encode(tab.type, "UTF-8")
        val path = "subject/recent_hot/${tab.url}?start=0&limit=${tab.limit}" +
            "&category=$encodedCategory&type=$encodedType"
        val body = get(path) ?: return@withContext emptyList()
        val items = runCatching { gson.fromJson(body, DoubanListResponse::class.java)?.items }.getOrNull()
            ?: return@withContext emptyList()
        items.map { it.toMediaItem(tab.title) }
    }

    /** 每周口碑榜，用作首页 Banner */
    suspend fun loadWeekly(count: Int = 8): List<MediaItem> = withContext(Dispatchers.IO) {
        val path = "subject_collection/movie_weekly_best/items?start=0&count=$count&items_only=1"
        val body = get(path) ?: return@withContext emptyList()
        // 口碑榜接口字段是 subject_collection_items，每项里再嵌一个 subject
        val items = runCatching {
            val root = gson.fromJson(body, JsonObject::class.java)
            val arr = root?.getAsJsonArray("subject_collection_items")
                ?: root?.getAsJsonObject("data")?.getAsJsonArray("items")
                ?: root?.getAsJsonArray("items")
            arr?.mapNotNull { el -> gson.fromJson(el, DoubanSubject::class.java) }
        }.getOrNull() ?: return@withContext emptyList()
        items.map { it.toMediaItem("口碑榜") }
    }

    /** 影片详情 */
    suspend fun loadDetail(id: String, fallback: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val body = get("movie/${id}?for_mobile=1") ?: return@withContext fallback
        val raw = runCatching { gson.fromJson(body, DoubanSubject::class.java) }.getOrNull()
            ?: return@withContext fallback
        raw.toMediaItem(fallback.category).copy(
            id = id,
            rating = raw.rating?.value?.takeIf { it > 0.0 }?.let { String.format("%.1f", it) }
                ?: fallback.rating,
            year = raw.year?.takeIf { it.isNotBlank() } ?: raw.toMediaItem(fallback.category).year,
            intro = raw.intro ?: fallback.intro,
            genres = raw.genres?.joinToString("/") ?: fallback.genres,
            director = raw.directors?.firstOrNull()?.name ?: fallback.director,
            actors = raw.actors?.take(5)?.joinToString("/") { it.name ?: "" } ?: fallback.actors,
            region = raw.countries?.filter { it.isNotBlank() }?.joinToString(" / ") ?: fallback.region,
        )
    }

    /** 搜索建议：movie.douban.com/j/subject_suggest */
    suspend fun search(keyword: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val url = "https://movie.douban.com/j/subject_suggest?q=" +
            URLEncoder.encode(keyword, "UTF-8")
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", AppConfig.UA)
            .header("Referer", "https://movie.douban.com/")
            .build()
        val body = try {
            client.newCall(request).execute().use { it.body?.string() }
        } catch (e: Exception) {
            Log.w("NeoTVNet", "search failed: ${e.message}")
            null
        } ?: return@withContext emptyList()

        // 返回示例：{"sub_title":"...","title":"...","pic":"...","id":"...","url":"...","type":"movie","year":"..."}
        val suggestions = runCatching {
            gson.fromJson(body, Array<DoubanSuggest>::class.java).orEmpty().map { s ->
                MediaItem(
                    id = s.id.orEmpty(),
                    title = s.title.orEmpty(),
                    subtitle = s.subTitle.orEmpty(),
                    posterUrl = s.img.orEmpty(),
                    year = s.year.orEmpty(),
                    category = "搜索",
                )
            }
        }.getOrElse { emptyList() }
        if (suggestions.isEmpty()) return@withContext emptyList()

        // 搜索建议接口只有片名/海报/年份，补齐评分、地区、演员，让搜索卡片与片库卡片信息一致
        coroutineScope {
            val enriched = suggestions.take(20).map { item ->
                async(Dispatchers.IO) {
                    runCatching {
                        if (item.id.isBlank()) item else loadDetail(item.id, item)
                    }.getOrDefault(item).let { full ->
                        full.copy(
                            title = full.title.ifBlank { item.title },
                            posterUrl = full.posterUrl.ifBlank { item.posterUrl },
                            category = "搜索",
                        )
                    }
                }
            }.awaitAll()
            enriched + suggestions.drop(20)
        }
    }

    private data class DoubanSuggest(
        val id: String?,
        val title: String?,
        val img: String?,
        val year: String?,
        @SerializedName("sub_title") val subTitle: String?,
    )


    // ---------------- 推荐页（对应旧项目 RecommendPage / recommendService） ----------------

    /** 推荐页筛选元数据：年代、电影/电视剧/综艺的类型/地区/排序 */
    suspend fun loadRecommendMeta(): RecommendMeta = withContext(Dispatchers.IO) {
        coroutineScope {
            val filterDeferred = async {
                runCatching { get("tv/recommend/filter_tags?selected_category=" + encodeParam("{}")) }.getOrNull()
            }
            val movieDeferred = async {
                runCatching { get(buildRecommendPath("movie", "全部", "全部", "全部", "T", 0, 20)) }.getOrNull()
            }
            val tvDeferred = async {
                runCatching { get(buildRecommendPath("tv", "全部", "全部", "全部", "T", 0, 20)) }.getOrNull()
            }
            val filterJson = filterDeferred.await()
            val movieResp = parseRecommend(movieDeferred.await())
            val tvResp = parseRecommend(tvDeferred.await())
            val fallback = RecommendMeta.fallback()

            val movieFallback = fallback.categories.first { it.category == RecommendCategory.MOVIE }
            val tvFallback = fallback.categories.first { it.category == RecommendCategory.TV }
            val programFallback = fallback.categories.first { it.category == RecommendCategory.PROGRAM }

            val movieTypes = normalizeAll(extractTypeTexts(movieResp, section = null)).ifEmpty { movieFallback.types }
            val movieAreas = normalizeAll(extractAreas(movieResp)).ifEmpty { movieFallback.areas }
            val movieSorts = extractSorts(movieResp).ifEmpty { movieFallback.sorts }

            val tvTypes = normalizeAll(extractTypeTexts(tvResp, section = "电视剧")).ifEmpty { tvFallback.types }
            val programTypes = normalizeAll(extractTypeTexts(tvResp, section = "综艺")).ifEmpty { programFallback.types }
            val tvAreas = normalizeAll(extractAreas(tvResp)).ifEmpty { tvFallback.areas }
            val tvSorts = extractSorts(tvResp).ifEmpty { tvFallback.sorts }

            val years = parseYears(filterJson).ifEmpty { fallback.years }

            RecommendMeta(
                categories = listOf(
                    RecommendCategoryFilters(RecommendCategory.MOVIE, movieTypes, movieAreas, movieSorts),
                    RecommendCategoryFilters(RecommendCategory.TV, tvTypes, tvAreas, tvSorts),
                    RecommendCategoryFilters(RecommendCategory.PROGRAM, programTypes, tvAreas, tvSorts),
                ),
                years = years,
            )
        }
    }

    /** 推荐列表分页：start 按接口原始条数推进 */
    suspend fun loadRecommendPage(
        categoryId: String,
        type: String,
        area: String,
        year: String,
        sortName: String,
        start: Int,
        count: Int = 20,
    ): RecommendPage = withContext(Dispatchers.IO) {
        val path = buildRecommendPath(categoryId, type, area, year, sortName, start, count)
        val body = get(path) ?: throw IllegalStateException("推荐接口请求失败")
        val resp = runCatching { gson.fromJson(body, RecommendResponse::class.java) }.getOrNull()
            ?: throw IllegalStateException("推荐数据解析失败")
        val raw = resp.items.orEmpty()
        val items = raw.asSequence()
            .filter { s ->
                // 只保留真正的影视条目：过滤推荐里混入的豆列(playlist)/榜单(chart)以及无海报条目
                !s.id.isNullOrBlank() && !s.title.isNullOrBlank() &&
                    (s.type == "movie" || s.type == "tv") && s.listType == null &&
                    (s.pic?.normal != null || s.pic?.large != null)
            }
            .map { it.toMediaItem("推荐") }
            .distinctBy { it.id }
            .toList()
        val nextStart = start + raw.size
        val total = resp.total?.takeIf { it > 0 }
        val hasMore = if (raw.isEmpty()) false
        else if (total != null) nextStart < total
        else raw.size >= count
        RecommendPage(items = items, nextStart = nextStart, hasMore = hasMore, total = total)
    }

    private fun buildRecommendPath(
        categoryId: String,
        type: String,
        area: String,
        year: String,
        sortName: String,
        start: Int,
        count: Int,
    ): String {
        val service = if (categoryId == "movie") "movie" else "tv"
        val selected = LinkedHashMap<String, String>()
        val typeFilter = type.takeIf { it.isNotBlank() && it != "全部" }
        when (categoryId) {
            "movie" -> if (typeFilter != null) selected["类型"] = typeFilter
            "tv" -> {
                selected["形式"] = "电视剧"
                if (typeFilter != null) selected["类型"] = typeFilter
            }
            else -> {
                selected["形式"] = "综艺"
                if (typeFilter != null) selected["类型"] = typeFilter
            }
        }
        if (area.isNotBlank() && area != "全部") selected["地区"] = area

        val tags = mutableListOf<String>()
        if (typeFilter != null) tags.add(typeFilter)
        if (area.isNotBlank() && area != "全部") tags.add(area)
        if (year.isNotBlank() && year != "全部") tags.add(year)
        // 默认无筛选标签时，豆瓣会只返回不足一页的推荐；用分类名作为种子标签可拿到正常分页数据
        val tagsParam = if (tags.isEmpty()) RecommendCategory.fromId(categoryId).seedTag else tags.joinToString(",")
        val sort = sortName.ifBlank { "T" }
        return "$service/recommend?refresh=0&start=$start&count=$count&score_range=0,10&uncollect=false" +
            "&tags=${encodeParam(tagsParam)}" +
            "&sort=${encodeParam(sort)}" +
            "&selected_categories=${encodeParam(gson.toJson(selected))}"
    }

    private fun parseRecommend(json: String?): RecommendResponse? =
        json?.let { runCatching { gson.fromJson(it, RecommendResponse::class.java) }.getOrNull() }

    private fun normalizeAll(values: List<String>): List<String> {
        val cleaned = values.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return emptyList()
        return if (cleaned.first() == "全部") cleaned else listOf("全部") + cleaned
    }

    private fun extractTypeTexts(resp: RecommendResponse?, section: String?): List<String> {
        val category = resp?.recommendCategories?.firstOrNull { it.type == "类型" } ?: return emptyList()
        return if (section == null) {
            category.data.orEmpty().mapNotNull { it.text }
        } else {
            category.data.orEmpty().firstOrNull { it.text == section }?.tags.orEmpty()
        }
    }

    private fun extractAreas(resp: RecommendResponse?): List<String> {
        val category = resp?.recommendCategories?.firstOrNull { it.type == "地区" } ?: return emptyList()
        return category.data.orEmpty().mapNotNull { it.text }
    }

    private fun extractSorts(resp: RecommendResponse?): List<RecommendSort> =
        resp?.sorts.orEmpty().mapNotNull { s ->
            val name = s.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val text = s.text?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            RecommendSort(name, text)
        }.distinctBy { it.name }

    private fun parseYears(json: String?): List<String> {
        val resp = json?.let { runCatching { gson.fromJson(it, FilterTagsResponse::class.java) }.getOrNull() }
        val raw = resp?.tags?.firstOrNull { it.type == "年代" }?.tags.orEmpty()
        if (raw.isEmpty()) return emptyList()
        return sortYears(raw)
    }

    /** 与旧项目 sortedYears 一致：全部最前、更早最后、四位年份靠前、其余按数字降序 */
    private fun sortYears(years: List<String>): List<String> {
        fun yearNumber(item: String): Int {
            if (item == "全部") return Int.MAX_VALUE
            if (item == "更早") return Int.MIN_VALUE
            val digits = Regex("\\d+").find(item)?.value?.toIntOrNull() ?: return 0
            return if (digits < 100) 1900 + digits else digits
        }
        fun isPureYear(item: String): Boolean = Regex("^\\d{4}$").matches(item)
        return years.sortedWith { a, b ->
            when {
                a == "全部" && b == "全部" -> 0
                a == "全部" -> -1
                b == "全部" -> 1
                a == "更早" -> 1
                b == "更早" -> -1
                isPureYear(a) != isPureYear(b) -> if (isPureYear(a)) -1 else 1
                else -> yearNumber(b) - yearNumber(a)
            }
        }
    }

    private fun encodeParam(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun DoubanSubject.toMediaItem(category: String): MediaItem {
        val subtitleParts = cardSubtitle?.split(" / ")?.map { it.trim() }.orEmpty()
        // 列表接口通常没有 countries / actors 字段，从 card_subtitle 的「年份 / 地区 / 类型 / 导演 / 演员」里取
        val regionText = countries?.filter { it.isNotBlank() }?.take(2)?.joinToString(" / ")
            .orEmpty()
            .ifBlank { subtitleParts.getOrNull(1).orEmpty() }
        val actorText = actors?.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
            ?.take(3)?.joinToString(" / ")
            .orEmpty()
            .ifBlank {
                subtitleParts.getOrNull(4).orEmpty()
                    .split(" ").map { it.trim() }.filter { it.isNotBlank() }
                    .take(3).joinToString(" / ")
            }
        return MediaItem(
            id = id.orEmpty(),
            title = title.orEmpty(),
            subtitle = cardSubtitle.orEmpty(),
            // cover_url 可能是空字符串：空串不能挡住 pic 里的可用地址，否则海报会空白
            posterUrl = listOfNotNull(coverUrl, pic?.normal, pic?.large)
                .firstOrNull { it.isNotBlank() }.orEmpty(),
            // 豆瓣对未上映/评价人数不足的影片返回 0，不展示“★ 0.0”
            rating = rating?.value?.takeIf { it > 0.0 }?.let { String.format("%.1f", it) }.orEmpty(),
            year = subtitleParts.getOrNull(0).orEmpty().ifBlank { year.orEmpty() },
            genres = subtitleParts.getOrNull(2).orEmpty(),
            director = subtitleParts.getOrNull(3).orEmpty(),
            actors = actorText,
            intro = intro.orEmpty(),
            region = regionText,
            category = category,
        )
    }
}
