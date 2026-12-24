package com.wangkm.player.ai

/**
 * 字幕文件导出（SRT/VTT/ASS）纯逻辑实现，无 Android 依赖，可单元测试。
 * 这是 AI 字幕链路中已真实交付的部分。
 */
object SubtitleExporter {

    enum class Format { SRT, VTT, ASS }

    fun export(subtitles: List<SubtitleAIProcessor.SubtitleItem>, format: Format): String =
        when (format) {
            Format.SRT -> srt(subtitles)
            Format.VTT -> vtt(subtitles)
            Format.ASS -> ass(subtitles)
        }

    fun srt(subtitles: List<SubtitleAIProcessor.SubtitleItem>): String =
        subtitles.mapIndexed { index, s ->
            "${index + 1}\n${srtTime(s.startTime)} --> ${srtTime(s.endTime)}\n${s.text}\n"
        }.joinToString("\n")

    fun vtt(subtitles: List<SubtitleAIProcessor.SubtitleItem>): String =
        "WEBVTT\n\n" + subtitles.joinToString("\n") { s ->
            "${srtTime(s.startTime).replace(',', '.')} --> ${srtTime(s.endTime).replace(',', '.')}\n${s.text}\n"
        }

    fun ass(subtitles: List<SubtitleAIProcessor.SubtitleItem>): String {
        val header = """
            [Script Info]
            Title: AI Generated Subtitles
            ScriptType: v4.00+

            [V4+ Styles]
            Format: Name, Fontname, Fontsize, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
            Style: Default,Arial,20,0,0,0,0,100,100,0,0,1,2,0,2,10,10,10,1

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text

        """.trimIndent()
        return header + subtitles.joinToString("\n") { s ->
            "Dialogue: 0,${assTime(s.startTime)},${assTime(s.endTime)},Default,,0,0,0,,${s.text}"
        }
    }

    fun srtTime(milliseconds: Long): String {
        val totalSeconds = milliseconds / 1000
        return "%02d:%02d:%02d,%03d".format(
            totalSeconds / 3600, (totalSeconds % 3600) / 60, totalSeconds % 60, milliseconds % 1000
        )
    }

    fun assTime(milliseconds: Long): String {
        val totalSeconds = milliseconds / 1000
        return "%d:%02d:%02d.%02d".format(
            totalSeconds / 3600, (totalSeconds % 3600) / 60, totalSeconds % 60, (milliseconds % 1000) / 10
        )
    }
}
