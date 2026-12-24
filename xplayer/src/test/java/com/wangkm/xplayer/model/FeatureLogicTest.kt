package com.wangkm.xplayer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureLogicTest {

    // ---- SleepTimer ----
    @Test fun sleepTimer_lifecycle() {
        val t = SleepTimer()
        assertFalse(t.isActive)
        t.start(nowMs = 1_000_000, minutes = 30)
        assertTrue(t.isActive)
        assertFalse(t.isExpired(1_000_000 + 29 * 60_000))
        assertTrue(t.isExpired(1_000_000 + 30 * 60_000))
        assertEquals("30:00", t.formatRemaining(1_000_000))
        t.cancel()
        assertFalse(t.isActive)
        assertEquals("", t.formatRemaining(1_000_000))
    }

    @Test fun sleepTimer_labels() {
        assertEquals("关闭", SleepTimer.presetLabel(0))
        assertEquals("30分钟", SleepTimer.presetLabel(30))
        assertEquals("1小时", SleepTimer.presetLabel(60))
        assertEquals("1小时30分钟", SleepTimer.presetLabel(90))
    }

    // ---- AbRepeat ----
    @Test fun abRepeat_flow() {
        val ab = AbRepeat()
        assertFalse(ab.setB(10_000)) // 未设 A 不能设 B
        ab.setA(5_000)
        assertFalse(ab.setB(5_200))  // 间隔太短
        assertTrue(ab.setB(15_000))
        assertTrue(ab.isActive)
        assertNull(ab.onPosition(14_999))
        assertEquals(5_000L, ab.onPosition(15_000))
        ab.setA(20_000) // A 越过 B 时清除 B
        assertFalse(ab.isActive)
        ab.clear()
        assertFalse(ab.hasA)
    }

    // ---- PlaybackHistory ----
    @Test fun history_dedupeCapAndResume() {
        val h = PlaybackHistory(maxEntries = 3)
        h.record("a.mp4", "A", 30_000, 60_000, 1000)
        h.record("b.mp4", "B", 10_000, 60_000, 2000)
        h.record("a.mp4", "A", 40_000, 60_000, 3000) // 覆盖并置顶
        assertEquals(2, h.size)
        assertEquals("a.mp4", h.list().first().uri)
        assertEquals(40_000L, h.find("a.mp4")!!.positionMs)
        h.record("c.mp4", "C", 59_000, 60_000, 4000) // 看完 -> 续播归零
        assertEquals(0L, h.find("c.mp4")!!.positionMs)
        h.record("d.mp4", "D", 0, 60_000, 5000) // 超上限裁掉最旧 b
        assertEquals(3, h.size)
        assertNull(h.find("b.mp4"))
    }

    @Test fun history_serializeRoundTrip() {
        val h = PlaybackHistory()
        h.record("file:///a b.mp4", "标题\t带制表", 1234, 5678, 9999)
        val restored = PlaybackHistory.deserialize(h.serialize())
        assertEquals(1, restored.size)
        val e = restored.list().first()
        assertEquals("file:///a b.mp4", e.uri)
        assertEquals("标题\t带制表", e.title)
        assertEquals(1234L, e.positionMs)
        // 损坏行跳过不崩
        assertEquals(0, PlaybackHistory.deserialize("garbage line").size)
    }

    // ---- SubtitleSettings ----
    @Test fun subtitleSettings_normalizeDelaySerialize() {
        val s = SubtitleSettings(textScale = 5f, delayMs = 99_000).normalized()
        assertEquals(2.0f, s.textScale)
        assertEquals(10_000L, s.delayMs)
        val d = SubtitleSettings().adjustDelay(550)
        assertEquals(500L, d.delayMs) // 吸附到 100ms 步进
        assertEquals("+0.5s", d.delayLabel())
        assertEquals("-1.2s", SubtitleSettings(delayMs = -1200).delayLabel())
        val restored = SubtitleSettings.deserialize(
            SubtitleSettings(textScale = 1.5f, delayMs = -300, secondaryLanguage = "en").serialize())
        assertEquals(1.5f, restored.textScale)
        assertEquals(-300L, restored.delayMs)
        assertEquals("en", restored.secondaryLanguage)
    }

    // ---- GestureMapper ----
    @Test fun gesture_classifyAndValues() {
        assertEquals(GestureMapper.Zone.NONE,
            GestureMapper.classify(100f, 1000f, 5f, 5f)) // 死区内
        assertEquals(GestureMapper.Zone.SEEK,
            GestureMapper.classify(100f, 1000f, 200f, 10f))
        assertEquals(GestureMapper.Zone.BRIGHTNESS,
            GestureMapper.classify(100f, 1000f, 10f, -200f))
        assertEquals(GestureMapper.Zone.VOLUME,
            GestureMapper.classify(900f, 1000f, 10f, -200f))
        // 上滑半屏：0.5 -> 1.0
        assertEquals(1.0f, GestureMapper.verticalValue(0.5f, -500f, 1000f))
        assertEquals(0.0f, GestureMapper.verticalValue(0.5f, 900f, 1000f))
        // 横滑半屏宽：+45秒，钳制到时长
        assertEquals(75_000L, GestureMapper.seekPosition(30_000, 500f, 1000f, 600_000))
        assertEquals(600_000L, GestureMapper.seekPosition(590_000, 500f, 1000f, 600_000))
        assertEquals("+00:15", GestureMapper.seekDeltaLabel(15_000))
        assertEquals("-01:30", GestureMapper.seekDeltaLabel(-90_000))
        assertEquals(GestureMapper.DoubleTapAction.REWIND,
            GestureMapper.doubleTapAction(100f, 1000f))
        assertEquals(GestureMapper.DoubleTapAction.FORWARD,
            GestureMapper.doubleTapAction(900f, 1000f))
        assertEquals(GestureMapper.DoubleTapAction.TOGGLE_PLAY,
            GestureMapper.doubleTapAction(500f, 1000f))
    }

    // ---- MediaLibrary ----
    @Test fun mediaLibrary_sortSearchFormat() {
        val items = listOf(
            MediaItem("1", "b.mkv", 2048, 3_723_000, 2000, "Movies"),
            MediaItem("2", "a.mp4", 1024, 754_000, 3000, "Movies"),
            MediaItem("3", "c.avi", 4096, 60_000, 1000, "Downloads")
        )
        assertEquals("a.mp4", MediaLibrary.sort(items, MediaLibrary.SortOrder.NAME_ASC).first().name)
        assertEquals("a.mp4", MediaLibrary.sort(items, MediaLibrary.SortOrder.DATE_DESC).first().name)
        assertEquals(1, MediaLibrary.search(items, "MKV").size)
        assertEquals(2, MediaLibrary.search(items, "movies").size)
        assertEquals(3, MediaLibrary.search(items, "").size)
        assertTrue(MediaLibrary.isVideo("x.MKV"))
        assertFalse(MediaLibrary.isVideo("x.txt"))
        assertEquals("1:02:03", MediaLibrary.formatDuration(3_723_000))
        assertEquals("12:34", MediaLibrary.formatDuration(754_000))
        assertEquals("1.5 GB", MediaLibrary.formatSize(1_610_612_736))
        assertEquals("movie.zh.srt",
            MediaLibrary.findMatchingSubtitle("movie.mkv", listOf("other.srt", "movie.zh.srt")))
        assertEquals("movie.srt",
            MediaLibrary.findMatchingSubtitle("movie.mkv", listOf("movie.zh.srt", "movie.srt")))
    }

    // ---- StreamUrl ----
    @Test fun streamUrl_parse() {
        val hls = StreamUrl.parse("https://example.com/live/stream.m3u8?token=1")
        assertTrue(hls.isValid)
        assertEquals(StreamUrl.StreamType.HLS, hls.type)
        assertEquals("example.com", hls.host)
        assertTrue(StreamUrl.isMedia3Native(hls))

        val rtsp = StreamUrl.parse("rtsp://admin:pass@192.168.1.10:554/ch1")
        assertTrue(rtsp.isValid)
        assertEquals("192.168.1.10", rtsp.host)

        val smb = StreamUrl.parse("smb://nas.local/share/movie.mkv")
        assertTrue(smb.isValid)
        assertFalse(StreamUrl.isMedia3Native(smb)) // 需额外数据源，如实区分

        assertFalse(StreamUrl.parse("").isValid)
        assertFalse(StreamUrl.parse("not a url").isValid)
        assertFalse(StreamUrl.parse("http://").isValid)
        assertEquals(StreamUrl.StreamType.DASH,
            StreamUrl.parse("https://cdn.example.com/manifest.mpd").type)
    }
}
