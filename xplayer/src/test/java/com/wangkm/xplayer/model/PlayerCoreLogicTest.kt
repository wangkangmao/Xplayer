package com.wangkm.xplayer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerCoreLogicTest {

    @Test fun speed_nextCyclesThroughSteps() {
        assertEquals(1.25f, PlaybackSpeed.next(1.0f))
        assertEquals(2.5f, PlaybackSpeed.next(2.0f))
        assertEquals(0.25f, PlaybackSpeed.next(4.0f))
        assertEquals(1.0f, PlaybackSpeed.next(0.9f)) // 非法值吸附到最近档
    }

    @Test fun speed_clampAndFormat() {
        assertEquals(4.0f, PlaybackSpeed.clamp(9f))
        assertEquals(0.25f, PlaybackSpeed.clamp(0.1f))
        assertEquals("1.0x", PlaybackSpeed.format(1f))
        assertEquals("1.25x", PlaybackSpeed.format(1.25f))
    }

    @Test fun playlist_nextPreviousAndRepeat() {
        val p = Playlist(listOf("a", "b", "c"))
        assertEquals("a", p.current)
        assertEquals("b", p.next())
        assertEquals("c", p.next())
        assertNull(p.next()) // OFF 模式到尾停止
        p.repeatMode = RepeatMode.ALL
        assertEquals("a", p.next())
        assertEquals("c", p.previous())
    }

    @Test fun playlist_repeatOneOnlyForAutoAdvance() {
        val p = Playlist(listOf("a", "b"))
        p.repeatMode = RepeatMode.ONE
        assertEquals("a", p.next(manual = false)) // 播完自动重播
        assertEquals("b", p.next(manual = true))  // 手动切歌正常前进
    }

    @Test fun resumePolicy_guards() {
        assertFalse(ResumePolicy.shouldResume(3_000, 60_000))   // 太靠前
        assertTrue(ResumePolicy.shouldResume(30_000, 60_000))
        assertFalse(ResumePolicy.shouldResume(55_000, 60_000))  // 接近结尾视为看完
        assertEquals(0L, ResumePolicy.positionToSave(59_000, 60_000))
        assertEquals(30_000L, ResumePolicy.positionToSave(30_000, 60_000))
    }
}
