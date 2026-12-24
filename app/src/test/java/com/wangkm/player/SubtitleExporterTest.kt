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
}
