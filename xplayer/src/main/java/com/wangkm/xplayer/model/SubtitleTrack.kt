package com.wangkm.xplayer.model

/** 一条字幕 cue，时间单位 ms，[startMs, endMs)。 */
data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

/**
 * 外挂字幕（SRT / WebVTT）解析与按时间查找，纯逻辑无 Android 依赖。
 * 播放页自动匹配视频同目录同名 .srt/.vtt，渲染时叠加 [SubtitleSettings] 样式与延迟。
 */
object SubtitleParser {

    /** 自动识别 SRT / WebVTT 并解析；无法识别的块跳过，结果按开始时间排序。 */
    fun parse(content: String): List<SubtitleCue> {
        val normalized = content.replace("\r\n", "\n").replace('\r', '\n')
            .removePrefix("\uFEFF")
        val cues = mutableListOf<SubtitleCue>()
        for (block in normalized.split(Regex("\n\\s*\n"))) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            if (lines[0].startsWith("WEBVTT") || lines[0] == "NOTE" ||
                lines[0].startsWith("NOTE ") || lines[0] == "STYLE" || lines[0] == "REGION"
            ) continue
            val timeIdx = lines.indexOfFirst { it.contains("-->") }
            if (timeIdx < 0) continue
            val parts = lines[timeIdx].split("-->")
            if (parts.size != 2) continue
            val start = parseTimestamp(parts[0].trim()) ?: continue
            // VTT 时间行后可带 cue settings（如 align:center），只取第一个 token
            val end = parseTimestamp(parts[1].trim().substringBefore(' ')) ?: continue
            if (end <= start) continue
            val text = lines.drop(timeIdx + 1)
                .joinToString("\n") { stripTags(it) }
                .trim()
            if (text.isNotEmpty()) cues += SubtitleCue(start, end, text)
        }
        return cues.sortedBy { it.startMs }
    }

    /** 解析 HH:MM:SS,mmm / HH:MM:SS.mmm / MM:SS.mmm，失败返回 null。 */
    fun parseTimestamp(value: String): Long? {
        val m = Regex("""(?:(\d+):)?(\d{1,2}):(\d{1,2})[,.](\d{1,3})""")
            .matchEntire(value.trim()) ?: return null
        val (h, min, sec, ms) = m.destructured
        val millis = ms.padEnd(3, '0').toLong()
        return ((h.toLongOrNull() ?: 0) * 3600 + min.toLong() * 60 + sec.toLong()) * 1000 + millis
    }

    private fun stripTags(line: String): String =
        line.replace(Regex("<[^>]+>"), "").replace(Regex("\\{\\\\[^}]+}"), "").trim()

    /** 视频同目录同名外挂字幕候选路径（.srt 优先，其次语言后缀与 .vtt）。 */
    fun siblingCandidates(videoPath: String): List<String> {
        val dot = videoPath.lastIndexOf('.')
        val slash = maxOf(videoPath.lastIndexOf('/'), videoPath.lastIndexOf('\\'))
        if (dot <= slash) return emptyList()
        val base = videoPath.substring(0, dot)
        return listOf("$base.srt", "$base.zh.srt", "$base.en.srt", "$base.vtt", "$base.zh.vtt")
    }
}

/** 已加载的字幕轨：按播放位置（含用户延迟）查当前 cue。 */
class SubtitleTrack(val cues: List<SubtitleCue>) {

    val isEmpty: Boolean get() = cues.isEmpty()

    /**
     * [delayMs] 正数表示字幕延后显示（与 [SubtitleSettings.delayMs] 一致），
     * 因此实际匹配时间为 positionMs - delayMs。
     */
    fun cueAt(positionMs: Long, delayMs: Long = 0L): SubtitleCue? {
        val t = positionMs - delayMs
        if (t < 0 || cues.isEmpty()) return null
        var lo = 0
        var hi = cues.size - 1
        var candidate: SubtitleCue? = null
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (cues[mid].startMs <= t) {
                candidate = cues[mid]
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return candidate?.takeIf { t < it.endMs }
    }
}
