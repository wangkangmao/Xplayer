package com.wangkm.xplayer.model

/**
 * 播放历史与续播记录：最近播放列表（去重、置顶、上限裁剪）+ 每条的续播位置。
 * 纯逻辑，序列化为简单文本行便于 SharedPreferences/文件持久化，无 Android 依赖。
 * 对标 VLC / Nova 的最近播放与续播。
 */
data class HistoryEntry(
    val uri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedAtMs: Long
) {
    /** 观看进度 0f..1f，时长未知返回 0。 */
    val progress: Float
        get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** 是否已看完（进度>=95% 或剩余<10秒，与 ResumePolicy 口径一致时由调用方判断）。 */
    val isFinished: Boolean get() = durationMs > 0 && progress >= 0.95f
}

class PlaybackHistory(private val maxEntries: Int = DEFAULT_MAX) {
    private val entries = mutableListOf<HistoryEntry>()

    /** 按最近播放倒序的只读快照。 */
    fun list(): List<HistoryEntry> = entries.sortedByDescending { it.lastPlayedAtMs }

    fun find(uri: String): HistoryEntry? = entries.firstOrNull { it.uri == uri }

    /**
     * 记录一次播放：同 uri 覆盖旧条目并置顶；超过上限裁剪最旧的。
     * 已看完的条目续播位置归零（下次从头播），但保留在历史中。
     */
    fun record(uri: String, title: String, positionMs: Long, durationMs: Long, nowMs: Long) {
        if (uri.isBlank()) return
        val pos = if (durationMs > 0 && positionMs >= durationMs * 0.95) 0L
                  else positionMs.coerceAtLeast(0)
        entries.removeAll { it.uri == uri }
        entries.add(HistoryEntry(uri, title.ifBlank { uri }, pos, durationMs, nowMs))
        while (entries.size > maxEntries) {
            val oldest = entries.minByOrNull { it.lastPlayedAtMs } ?: break
            entries.remove(oldest)
        }
    }

    fun remove(uri: String) { entries.removeAll { it.uri == uri } }
    fun clear() { entries.clear() }
    val size: Int get() = entries.size

    /** 序列化：每行 uri\ttitle\tposition\tduration\tlastPlayedAt，字段内 \t \n 转义。 */
    fun serialize(): String = list().joinToString("\n") { e ->
        listOf(escape(e.uri), escape(e.title), e.positionMs.toString(),
               e.durationMs.toString(), e.lastPlayedAtMs.toString()).joinToString("\t")
    }

    companion object {
        const val DEFAULT_MAX: Int = 100

        fun deserialize(text: String, maxEntries: Int = DEFAULT_MAX): PlaybackHistory {
            val history = PlaybackHistory(maxEntries)
            if (text.isBlank()) return history
            text.lineSequence().forEach { line ->
                val parts = line.split("\t")
                if (parts.size != 5) return@forEach // 跳过损坏行，不整体失败
                val pos = parts[2].toLongOrNull() ?: return@forEach
                val dur = parts[3].toLongOrNull() ?: return@forEach
                val at = parts[4].toLongOrNull() ?: return@forEach
                history.entries.add(HistoryEntry(unescape(parts[0]), unescape(parts[1]),
                    pos.coerceAtLeast(0), dur, at))
            }
            // 同 uri 去重保留最新一条，并按上限裁剪最旧的（与 record 口径一致）
            val deduped = history.entries.groupBy { it.uri }
                .values.map { group -> group.maxByOrNull { it.lastPlayedAtMs }!! }
                .sortedByDescending { it.lastPlayedAtMs }
                .take(maxEntries.coerceAtLeast(0))
            history.entries.clear()
            history.entries.addAll(deduped)
            return history
        }

        private fun escape(s: String): String =
            s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

        private fun unescape(s: String): String {
            val sb = StringBuilder()
            var i = 0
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
