package com.neotv.app.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.neotv.app.config.LiveSourceEntry
import com.neotv.app.config.SourceSite
import com.neotv.app.model.Episode
import com.neotv.app.model.MediaItem
import com.neotv.app.model.MusicTrack
import com.neotv.app.model.WatchRecord

/**
 * 本地持久化：播放源配置、收藏、历史、直播 m3u 地址、播放进度。
 * 用 SharedPreferences + Gson，无额外依赖。所有读写都在调用方协程里执行。
 */
class AppStore(context: Context) {
    private val gson = Gson()
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("neotv_prefs", Context.MODE_PRIVATE)

    // ---- 内存缓存：列表类配置只读一次 SP + Gson 解析，写入时同步刷新缓存 ----
    private var sourcesCache: List<SourceSite>? = null
    private var liveSourcesCache: List<LiveSourceEntry>? = null
    private var favoritesCache: List<MediaItem>? = null
    private var historyCache: List<WatchRecord>? = null
    private var searchHistoryCache: List<String>? = null
    private var musicFavoritesCache: List<MusicTrack>? = null

    // ---- 播放源配置 ----
    var sources: List<SourceSite>
        get() = sourcesCache ?: (getJson(KEY_SOURCES, object : TypeToken<List<SourceSite>>() {}.type) ?: emptyList<SourceSite>()).also { sourcesCache = it }
        set(value) {
            sourcesCache = value
            putJson(KEY_SOURCES, value)
        }

    // ---- 直播 m3u 地址 ----
    var m3uUrl: String
        get() = sp.getString(KEY_M3U, "").orEmpty()
        set(value) = sp.edit().putString(KEY_M3U, value).apply()

    /** 用户保存的直播源列表（默认源不入库，用空地址表示） */
    var liveSources: List<LiveSourceEntry>
        get() = liveSourcesCache ?: (getJson(KEY_LIVE_SOURCES, object : TypeToken<List<LiveSourceEntry>>() {}.type) ?: emptyList<LiveSourceEntry>()).also { liveSourcesCache = it }
        set(value) {
            liveSourcesCache = value
            putJson(KEY_LIVE_SOURCES, value)
        }

    /** App 内自更新：用户填写的版本清单地址（Gitee version.json 直链） */
    var updateUrl: String
        get() = sp.getString(KEY_UPDATE_URL, "").orEmpty()
        set(value) = sp.edit().putString(KEY_UPDATE_URL, value).apply()

    // ---- 直播频道缓存：公开列表与自定义列表分别缓存，附带更新时间 ----
    /** 公开列表缓存对应的地址：默认源地址换了以后旧缓存自动失效 */
    var livePublicUrl: String
        get() = sp.getString(KEY_LIVE_PUBLIC_URL, "").orEmpty()
        set(value) = sp.edit().putString(KEY_LIVE_PUBLIC_URL, value).apply()

    var livePublicM3u: String
        get() = sp.getString(KEY_LIVE_PUBLIC_M3U, "").orEmpty()
        set(value) = sp.edit().putString(KEY_LIVE_PUBLIC_M3U, value).apply()

    var livePublicUpdatedAt: Long
        get() = sp.getLong(KEY_LIVE_PUBLIC_AT, 0L)
        set(value) = sp.edit().putLong(KEY_LIVE_PUBLIC_AT, value).apply()

    var liveCustomUrl: String
        get() = sp.getString(KEY_LIVE_CUSTOM_URL, "").orEmpty()
        set(value) = sp.edit().putString(KEY_LIVE_CUSTOM_URL, value).apply()

    var liveCustomM3u: String
        get() = sp.getString(KEY_LIVE_CUSTOM_M3U, "").orEmpty()
        set(value) = sp.edit().putString(KEY_LIVE_CUSTOM_M3U, value).apply()

    var liveCustomUpdatedAt: Long
        get() = sp.getLong(KEY_LIVE_CUSTOM_AT, 0L)
        set(value) = sp.edit().putLong(KEY_LIVE_CUSTOM_AT, value).apply()

    /** 上次观看的直播频道 id：再进直播页时恢复 */
    var liveLastChannelId: String
        get() = sp.getString(KEY_LIVE_LAST_CHANNEL, "").orEmpty()
        set(value) = sp.edit().putString(KEY_LIVE_LAST_CHANNEL, value).apply()

    // ---- 主题配色 id（空字符串 = 用默认主题）----
    var themeId: String
        get() = sp.getString(KEY_THEME, "").orEmpty()
        set(value) = sp.edit().putString(KEY_THEME, value).apply()

    // ---- 收藏 ----
    var favorites: List<MediaItem>
        get() = favoritesCache ?: (getJson(KEY_FAVORITES, object : TypeToken<List<MediaItem>>() {}.type) ?: emptyList<MediaItem>()).also { favoritesCache = it }
        set(value) {
            favoritesCache = value
            putJson(KEY_FAVORITES, value)
        }

    fun toggleFavorite(item: MediaItem): Boolean {
        val current = favorites.toMutableList()
        val exists = current.any { it.id == item.id }
        if (exists) current.removeAll { it.id == item.id } else current.add(0, item)
        favorites = current
        return !exists
    }

    fun isFavorite(id: String): Boolean = favorites.any { it.id == id }

    fun removeFavorite(id: String) {
        val current = favorites
        if (current.none { it.id == id }) return
        favorites = current.filterNot { it.id == id }
    }

    fun clearFavorites() { favorites = emptyList() }

    // ---- 历史（最多 30 条，按影片去重，带观看时间与进度）----
    var history: List<WatchRecord>
        get() = historyCache ?: loadHistory().also { historyCache = it }
        set(value) {
            historyCache = value
            putJson(KEY_HISTORY_V2, value)
        }

    /**
     * 只在真正开始播放后才调用：写入或顶置一条观看记录。
     * 已有记录会保留上次的进度，仅在播放开始后刷新剧集与观看时间。
     */
    fun addHistory(item: MediaItem, episode: Episode = Episode("", "")) {
        val current = history.toMutableList()
        val index = current.indexOfFirst { it.item.id == item.id }
        val old = if (index >= 0) current.removeAt(index) else null
        val record = if (old != null) {
            old.copy(
                item = item,
                episode = if (episode.name.isNotBlank()) episode else old.episode,
                watchedAt = System.currentTimeMillis(),
            )
        } else {
            WatchRecord(item = item, episode = episode, watchedAt = System.currentTimeMillis())
        }
        current.add(0, record)
        history = current.take(30)
    }

    fun removeHistory(id: String) {
        val current = history
        val target = current.firstOrNull { it.item.id == id } ?: return
        history = current.filterNot { it.item.id == id }
        // 历史删掉后同步清掉这一集的续播进度，避免之后再次播放时莫名从旧时间点继续
        if (target.canResume) {
            sp.edit().remove("${KEY_PROGRESS}_${target.progressKey}").apply()
        }
    }

    /** 退出播放器时记录观看时间与进度，并同步写入播放器读取的进度 key */
    fun saveWatch(item: MediaItem, episode: Episode, positionMs: Long, durationMs: Long) {
        saveProgress("${item.id}_${episode.name}", positionMs)
        val current = history.toMutableList()
        val index = current.indexOfFirst { it.item.id == item.id }
        val old = if (index >= 0) current.removeAt(index) else null
        val record = if (old != null) {
            old.copy(
                item = item, episode = episode, positionMs = positionMs,
                durationMs = if (durationMs > 0) durationMs else old.durationMs,
                watchedAt = System.currentTimeMillis(),
            )
        } else {
            WatchRecord(item, episode, positionMs, durationMs, System.currentTimeMillis())
        }
        current.add(0, record)
        history = current.take(30)
    }

    fun clearHistory() { history = emptyList() }

    @Suppress("UNCHECKED_CAST")
    private fun loadHistory(): List<WatchRecord> {
        sp.getString(KEY_HISTORY_V2, null)?.let { raw ->
            return runCatching {
                (gson.fromJson(raw, object : TypeToken<List<WatchRecord>>() {}.type) as? List<WatchRecord>)
                    ?.filter { it.item.id.isNotBlank() } ?: emptyList()
            }.getOrDefault(emptyList())
        }
        // 迁移旧版仅保存 MediaItem 的历史
        val old = getJson<List<MediaItem>>(KEY_HISTORY, object : TypeToken<List<MediaItem>>() {}.type)
            .orEmpty()
        return old.map { WatchRecord(item = it) }
    }

    // ---- 搜索历史（最多 12 条，去重，最新的在前）----
    var searchHistory: List<String>
        get() = searchHistoryCache ?: (getJson(KEY_SEARCH_HISTORY, object : TypeToken<List<String>>() {}.type) ?: emptyList<String>()).also { searchHistoryCache = it }
        set(value) {
            searchHistoryCache = value
            putJson(KEY_SEARCH_HISTORY, value)
        }

    fun addSearchHistory(keyword: String) {
        val kw = keyword.trim()
        if (kw.isEmpty()) return
        val list = searchHistory.filterNot { it == kw }.toMutableList()
        list.add(0, kw)
        searchHistory = list.take(12)
    }

    // ---- 音乐收藏 ----
    var musicFavorites: List<MusicTrack>
        get() = musicFavoritesCache
            ?: (getJson(KEY_MUSIC_FAVORITES, object : TypeToken<List<MusicTrack>>() {}.type)
                ?: emptyList<MusicTrack>()).also { musicFavoritesCache = it }
        set(value) {
            musicFavoritesCache = value
            putJson(KEY_MUSIC_FAVORITES, value)
        }

    fun toggleMusicFavorite(track: MusicTrack) {
        val list = musicFavorites.toMutableList()
        if (list.any { it.id == track.id }) list.removeAll { it.id == track.id }
        else list.add(0, track)
        musicFavorites = list
    }

    fun isMusicFavorite(id: String): Boolean = musicFavorites.any { it.id == id }

    // ---- 播放进度（key = 影片 id + 集名）----
    fun getProgress(key: String): Long = sp.getLong("${KEY_PROGRESS}_$key", 0L)
    fun saveProgress(key: String, positionMs: Long) {
        sp.edit().putLong("${KEY_PROGRESS}_$key", positionMs).apply()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> getJson(key: String, type: java.lang.reflect.Type): T? {
        val json = sp.getString(key, null) ?: return null
        return try { gson.fromJson<T>(json, type) } catch (e: Exception) { null }
    }

    private fun putJson(key: String, value: Any) {
        sp.edit().putString(key, gson.toJson(value)).apply()
    }

    companion object {
        private const val KEY_SOURCES = "sources"
        private const val KEY_M3U = "m3u_url"
        private const val KEY_LIVE_SOURCES = "live_sources"
        private const val KEY_UPDATE_URL = "update_url"
        private const val KEY_LIVE_PUBLIC_URL = "live_public_url"
        private const val KEY_LIVE_PUBLIC_M3U = "live_public_m3u"
        private const val KEY_LIVE_PUBLIC_AT = "live_public_updated_at"
        private const val KEY_LIVE_CUSTOM_URL = "live_custom_url"
        private const val KEY_LIVE_CUSTOM_M3U = "live_custom_m3u"
        private const val KEY_LIVE_CUSTOM_AT = "live_custom_updated_at"
        private const val KEY_LIVE_LAST_CHANNEL = "live_last_channel"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_HISTORY = "history"
        private const val KEY_HISTORY_V2 = "history_v2"
        private const val KEY_PROGRESS = "progress_"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_THEME = "theme_id"
        private const val KEY_MUSIC_FAVORITES = "music_favorites"
    }
}
