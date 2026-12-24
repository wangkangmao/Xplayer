package com.wangkm.xplayer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackFeaturesTest {

    @Test fun coordinator_sleepTimerPausesAndSavesHistory() {
        var paused = false
        val f = PlaybackFeatures(onPauseRequested = { paused = true }, onSeekRequested = {})
        f.onPlayStarted("a.mp4", "A")
        f.sleepTimer.start(nowMs = 0, minutes = 10)
        f.onProgress(30_000, 3_600_000, nowMs = 5 * 60_000)
        assertTrue(!paused)
        f.onProgress(330_000, 3_600_000, nowMs = 10 * 60_000) // 到期
        assertTrue(paused)
        assertEquals(330_000L, f.history.find("a.mp4")!!.positionMs)
    }

    @Test fun coordinator_abRepeatSeeksBack() {
        var seekTo = -1L
        val f = PlaybackFeatures(onPauseRequested = {}, onSeekRequested = { seekTo = it })
        f.onPlayStarted("a.mp4", "A")
        f.abRepeat.setA(10_000)
        f.abRepeat.setB(20_000)
        f.onProgress(19_000, 60_000, nowMs = 0)
        assertEquals(-1L, seekTo)
        f.onProgress(20_500, 60_000, nowMs = 0)
        assertEquals(10_000L, seekTo)
    }

    @Test fun coordinator_resumeFromHistory() {
        val f = PlaybackFeatures(onPauseRequested = {}, onSeekRequested = {})
        f.history.record("a.mp4", "A", 600_000, 3_600_000, 1000)
        assertEquals(600_000L, f.onPlayStarted("a.mp4", "A"))
        assertEquals(0L, f.onPlayStarted("unknown.mp4", "U"))
    }
}
