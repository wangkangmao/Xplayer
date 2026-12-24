package com.wangkm.xplayer.model

/**
 * 书签逻辑：为每个视频保存多个时间点书签（带备注），按时间排序、去重、序列化。
 * 纯逻辑，无 Android 依赖。对标 MX Player / mpv 的书签/章节跳转。
 */
data class Bookmark(val positionMs: Long, val label: String = "", val createdAtMs: Long = 0)

class Bookmarks {
    private val byUri = mutableMapOf<String, MutableList<Bookmark>>()

    /** 添加书签：同视频 1 秒内的已有书签视为重复，更新其备注而非新增。 */
    fun add(uri: String, positionMs: Long, label: String = "", nowMs: Long = 0): Bookmark {
        val pos = positionMs.coerceAtLeast(0)
        val list = byUri.getOrPut(uri) { mutableListOf() }
        val existing = list.firstOrNull { kotlin.math.abs(it.positionMs - pos) < 1000 }
        if (existing != null) {
            val updated = existing.copy(label = label.ifBlank { existing.label })
            list[list.indexOf(existing)] = updated
            return updated
        }
        val bookmark = Bookmark(pos, label, nowMs)
        list.add(bookmark)
        list.sortBy { it.positionMs }
        return bookmark
    }

    fun list(uri: String): List<Bookmark> = byUri[uri]?.sortedBy { it.positionMs } ?: emptyList()

    fun remove(uri: String, positionMs: Long) {
        byUri[uri]?.removeAll { it.positionMs == positionMs }
        if (byUri[uri]?.isEmpty() == true) byUri.remove(uri)
    }

    /** 当前位置之后的下一个书签（章节跳转用），没有返回 null。 */
    fun next(uri: String, positionMs: Long): Bookmark? =
        list(uri).firstOrNull { it.positionMs > positionMs + 500 }

    /** 当前位置之前的上一个书签。 */
    fun previous(uri: String, positionMs: Long): Bookmark? =
        list(uri).lastOrNull { it.positionMs < positionMs - 500 }

    val totalCount: Int get() = byUri.values.sumOf { it.size }

    /** 序列化：每行 uri\tposition\tlabel\tcreatedAt（复用历史的转义规则简化版）。 */
    fun serialize(): String = byUri.entries.flatMap { (uri, list) ->
        list.map { b -> listOf(esc(uri), b.positionMs.toString(), esc(b.label),
            b.createdAtMs.toString()).joinToString("\t") }
    }.joinToString("\n")

    companion object {
        fun deserialize(text: String): Bookmarks {
            val bookmarks = Bookmarks()
            if (text.isBlank()) return bookmarks
            text.lineSequence().forEach { line ->
                val p = line.split("\t")
                if (p.size != 4) return@forEach
                val pos = p[1].toLongOrNull() ?: return@forEach
                val at = p[3].toLongOrNull() ?: return@forEach
                bookmarks.byUri.getOrPut(unesc(p[0])) { mutableListOf() }
                    .add(Bookmark(pos.coerceAtLeast(0), unesc(p[2]), at))
            }
            bookmarks.byUri.values.forEach { it.sortBy { b -> b.positionMs } }
            return bookmarks
        }

        private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
        private fun unesc(s: String): String {
            val sb = StringBuilder(); var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        't' -> { sb.append('\t'); i += 2 }
                        'n' -> { sb.append('\n'); i += 2 }
                        '\\' -> { sb.append('\\'); i += 2 }
                        else -> { sb.append(s[i]); i++ }
                    }
                } else { sb.append(s[i]); i++ }
            }
            return sb.toString()
        }
    }
}
