package com.wangkm.xplayer.model

import org.junit.Assert.*
import org.junit.Test

class SubtitleTrackTest {

    private val srt = """
        1
        00:00:01,000 --> 00:00:03,500
        Hello <i>world</i>

        2
        00:00:04,000 --> 00:00:06,000
        第二行
        多行文本

        bad block without timing
    """.trimIndent()

    @Test fun parseSrt() {
        val cues = SubtitleParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1000, 3500, "Hello world"), cues[0])
        assertEquals("第二行\n多行文本", cues[1].text)
    }

    @Test fun parseVtt() {
        val vtt = """
            WEBVTT

            NOTE a comment

            00:01.500 --> 00:03.000 align:center
            VTT cue

            01:00:00.000 --> 01:00:02.250
            One hour
        """.trimIndent()
        val cues = SubtitleParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1500, 3000, "VTT cue"), cues[0])
        assertEquals(3600000, cues[1].startMs)
        assertEquals(3602250, cues[1].endMs)
    }

    @Test fun parseTimestampsAndRejects() {
        assertEquals(3723456L, SubtitleParser.parseTimestamp("01:02:03,456"))
        assertEquals(62500L, SubtitleParser.parseTimestamp("01:02.5"))
        assertNull(SubtitleParser.parseTimestamp("not-a-time"))
        assertTrue(SubtitleParser.parse("").isEmpty())
        // end <= start 的 cue 被丢弃
        assertTrue(SubtitleParser.parse("1\n00:00:05,000 --> 00:00:05,000\nx").isEmpty())
    }

    @Test fun cueAtWithDelay() {
        val track = SubtitleTrack(SubtitleParser.parse(srt))
        assertNull(track.cueAt(500))
        assertEquals("Hello world", track.cueAt(1000)?.text)
        assertNull(track.cueAt(3500)) // end 不包含
        // 延迟 +1s：字幕延后，5s 时仍显示第一条
        assertEquals("Hello world", track.cueAt(4400, delayMs = 1000)?.text)
        // 延迟 -1s：字幕提前，3s 时已显示第二条
        assertTrue(track.cueAt(3000, delayMs = -1000)?.text?.startsWith("第二行") == true)
        assertNull(SubtitleTrack(emptyList()).cueAt(1000))
    }

    @Test fun siblingCandidates() {
        val c = SubtitleParser.siblingCandidates("/movies/a.b.mkv")
        assertEquals("/movies/a.b.srt", c.first())
        assertTrue(c.contains("/movies/a.b.vtt"))
        assertTrue(SubtitleParser.siblingCandidates("noextension").isEmpty())
        assertTrue(SubtitleParser.siblingCandidates("/dir.with.dots/movie").isEmpty())
    }
}
