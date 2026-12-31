package com.neotv.app.player

/**
 * HLS 播放列表广告过滤：聚合源（fengbao 系、maowushi 系等）会把赌博广告作为独立分片插进点播 m3u8，
 * 用 EXT-X-DISCONTINUITY 包裹（如 `/video/adjump/time/xxx.ts` 6 片 25.7s），或换成另一个日期目录的短分片组。
 * 这里在播放列表文本层面把这些分片组连同包裹它们的 DISCONTINUITY 标记一起剔除，ExoPlayer 就是无缝连播正片。
 *
 * 两条保守规则（宁可漏删广告，绝不误删正片）：
 * 1. 分片 URL 含 `/adjump/`（fengbao 系广告目录）；
 * 2. 被两个 DISCONTINUITY 夹住的连续短分片组：分片数 ≤ 20、总时长 ≤ 90s、组内同目录，
 *    且目录与前后正片分片都不同（覆盖 maowushi 这种换目录插播）；首尾无前后分片可比时不删。
 */
internal object HlsAdFilter {
    private const val AD_PATH_MARKER = "/adjump/"
    private const val MAX_AD_SEGMENTS = 20
    private const val MAX_AD_BLOCK_MS = 90_000L

    /** 过滤播放列表文本；非媒体列表（如 master playlist）或无可删内容时返回 null，调用方原样透传 */
    fun filter(text: String): String? {
        if (!text.startsWith("#EXTM3U")) return null
        if (text.contains("#EXT-X-STREAM-INF")) return null
        if (!text.contains("#EXTINF:")) return null
        // 只处理已完结的点播列表；直播列表持续刷新，不动它
        if (!text.contains("#EXT-X-ENDLIST")) return null

        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val items = parse(lines)
        if (items.isEmpty()) return null

        val remove = BooleanArray(items.size)
        var changed = false

        // 规则 1：`/adjump/` 广告目录
        for (i in items.indices) {
            val item = items[i]
            if (item is Item.Seg && item.uri.contains(AD_PATH_MARKER)) {
                remove[i] = true
                changed = true
            }
        }

        // 规则 2：被 DISCONTINUITY 夹住的短外链分片组（目录与前后正片不同）
        val discIdx = items.indices.filter { items[it] is Item.Disc }
        for (k in 0 until discIdx.size - 1) {
            val left = discIdx[k]
            val right = discIdx[k + 1]
            val run = (left + 1 until right).map { items[it] }
            if (run.isEmpty() || run.any { it !is Item.Seg }) continue
            val segs = run.map { it as Item.Seg }
            if (segs.size > MAX_AD_SEGMENTS) continue
            val totalMs = segs.sumOf { it.durationMs }
            if (totalMs <= 0L || totalMs > MAX_AD_BLOCK_MS) continue
            val dir = dirOf(segs.first().uri)
            if (segs.any { dirOf(it.uri) != dir }) continue
            // 广告组里已经全被规则 1 命中的情况无需重复判断；这里只处理规则 1 漏掉的换目录广告
            val prevSeg = findPrevSeg(items, left)
            val nextSeg = findNextSeg(items, right)
            if (prevSeg == null || nextSeg == null) continue
            val prevDir = dirOf(prevSeg.uri)
            val nextDir = dirOf(nextSeg.uri)
            if (dir != prevDir && dir != nextDir) {
                for (i in left + 1 until right) remove[i] = true
                changed = true
            }
        }

        if (!changed) return null

        // 广告段两侧的 DISCONTINUITY 标记一并剔除：删掉广告后前后正片本来就是连续的，留着反而多一次时间轴重置
        for (i in items.indices) {
            if (remove[i] && items[i] is Item.Seg) {
                var p = i - 1
                while (p >= 0 && items[p] is Item.Seg && remove[p]) p--
                if (p >= 0 && items[p] is Item.Disc) remove[p] = true
                var n = i + 1
                while (n < items.size && items[n] is Item.Seg && remove[n]) n++
                if (n < items.size && items[n] is Item.Disc) remove[n] = true
            }
        }

        val sb = StringBuilder(text.length)
        for (i in items.indices) {
            if (remove[i]) continue
            when (val item = items[i]) {
                is Item.Disc -> sb.append(item.line).append('\n')
                is Item.Seg -> {
                    item.preLines.forEach { sb.append(it).append('\n') }
                    sb.append(item.uriLine).append('\n')
                }
                is Item.Other -> sb.append(item.line).append('\n')
            }
        }
        return sb.toString()
    }

    private fun findPrevSeg(items: List<Item>, from: Int): Item.Seg? {
        var i = from - 1
        while (i >= 0) {
            val item = items[i]
            if (item is Item.Seg) return item
            if (item is Item.Disc) return null
            i--
        }
        return null
    }

    private fun findNextSeg(items: List<Item>, from: Int): Item.Seg? {
        var i = from + 1
        while (i < items.size) {
            val item = items[i]
            if (item is Item.Seg) return item
            if (item is Item.Disc) return null
            i++
        }
        return null
    }

    /** 分片 URL 的目录部分（去掉文件名与查询串）；无目录返回空串 */
    private fun dirOf(uri: String): String {
        val path = uri.substringBefore('?').substringBefore('#')
        val slash = path.lastIndexOf('/')
        return if (slash >= 0) path.substring(0, slash) else ""
    }

    private sealed class Item {
        data class Disc(val line: String) : Item()
        data class Seg(val preLines: List<String>, val uriLine: String, val uri: String, val durationMs: Long) : Item()
        data class Other(val line: String) : Item()
    }

    private fun parse(lines: List<String>): List<Item> {
        val items = ArrayList<Item>(lines.size)
        val pending = ArrayList<String>()
        var pendingDurationMs = 0L
        for (raw in lines) {
            val line = raw
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> pending.add(line)
                trimmed.startsWith("#EXT-X-DISCONTINUITY") -> {
                    flushOther(pending, items)
                    pendingDurationMs = 0L
                    items.add(Item.Disc(line))
                }
                trimmed.startsWith("#EXTINF:") -> {
                    pending.add(line)
                    pendingDurationMs = parseExtinfMs(trimmed)
                }
                trimmed.startsWith("#") -> pending.add(line)
                else -> {
                    // URI 行：把累积的标签行（EXTINF 等）挂到分片条目上
                    val pre = ArrayList(pending)
                    pending.clear()
                    items.add(Item.Seg(pre, line, trimmed, pendingDurationMs))
                    pendingDurationMs = 0L
                }
            }
        }
        flushOther(pending, items)
        return items
    }

    private fun flushOther(pending: MutableList<String>, items: MutableList<Item>) {
        if (pending.isEmpty()) return
        pending.forEach { items.add(Item.Other(it)) }
        pending.clear()
    }

    private fun parseExtinfMs(tag: String): Long {
        // #EXTINF:5.000,
        val value = tag.substringAfter(':').substringBefore(',').trim()
        val sec = value.toDoubleOrNull() ?: return 0L
        return (sec * 1000).toLong().coerceAtLeast(0L)
    }
}
