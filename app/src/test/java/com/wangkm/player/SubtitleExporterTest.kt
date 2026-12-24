package com.wangkm.player

import com.wangkm.player.ai.SubtitleAIProcessor
import com.wangkm.player.ai.SubtitleExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleExporterTest {
    private val items = listOf(
        SubtitleAIProcessor.SubtitleItem(0L, 3000L, "你好"),
        SubtitleAIProcessor.SubtitleItem(3661500L, 3664000L, "世界")
    )

    @Test fun srt_format() {
        val out = SubtitleExporter.srt(items)
        assertTrue(out.contains("1\n00:00:00,000 --> 00:00:03,000\n你好"))
        assertTrue(out.contains("01:01:01,500 --> 01:01:04,000"))
    }

    @Test fun vtt_headerAndDotMillis() {
        val out = SubtitleExporter.vtt(items)
        assertTrue(out.startsWith("WEBVTT"))
        assertTrue(out.contains("00:00:00.000 --> 00:00:03.000"))
    }

    @Test fun ass_dialogueLines() {
        val out = SubtitleExporter.ass(items)
        assertTrue(out.contains("Dialogue: 0,0:00:00.00,0:00:03.00,Default,,0,0,0,,你好"))
        assertEquals("1:01:01.50", SubtitleExporter.assTime(3661500L))
    }

    @Test fun export_emptyList() {
        assertEquals("", SubtitleExporter.srt(emptyList()))
        assertEquals("WEBVTT\n\n", SubtitleExporter.vtt(emptyList()))
        val ass = SubtitleExporter.ass(emptyList())
        assertTrue(ass.contains("[Events]"))
        assertTrue(!ass.contains("Dialogue:"))
        assertEquals(SubtitleExporter.srt(items),
            SubtitleExporter.export(items, SubtitleExporter.Format.SRT))
    }

    @Test fun ass_escapesNewlinesInText() {
        // ASS 每条字幕一行，文本内换行必须转义为 \N，否则导出文件损坏
        val multi = listOf(SubtitleAIProcessor.SubtitleItem(0L, 2000L, "第一行\n第二行"))
        val out = SubtitleExporter.ass(multi)
        assertTrue(out.contains("第一行\\N第二行"))
        assertEquals(1, out.lines().count { it.startsWith("Dialogue:") })
        // SRT/VTT 保留多行文本
        assertTrue(SubtitleExporter.srt(multi).contains("第一行\n第二行"))
        assertTrue(SubtitleExporter.vtt(multi).contains("第一行\n第二行"))
    }

    @Test fun time_negativeClampedAndLongDuration() {
        assertEquals("00:00:00,000", SubtitleExporter.srtTime(-5_000))
        assertEquals("0:00:00.00", SubtitleExporter.assTime(-1))
        assertEquals("25:00:00,000", SubtitleExporter.srtTime(90_000_000)) // 超 24 小时
        assertEquals("00:00:00,999", SubtitleExporter.srtTime(999))
        assertEquals("0:00:00.99", SubtitleExporter.assTime(999)) // 厘秒截断不进位
        assertEquals("0:00:01.00", SubtitleExporter.assTime(1009))
    }

    @Test fun srt_numberingAndBlankLineSeparation() {
        val out = SubtitleExporter.srt(items)
        assertTrue(out.startsWith("1\n"))
        assertTrue(out.contains("\n\n2\n01:01:01,500"))
    }
}
