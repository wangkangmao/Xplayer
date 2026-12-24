package com.wangkm.xplayer.model

import org.junit.Assert.*
import org.junit.Test

class PlayerUiLogicTest {

    @Test fun gestureLabels() {
        assertEquals("亮度 50%", PlayerUiLogic.gestureLabel(GestureMapper.Zone.BRIGHTNESS, 0.5f, 0))
        assertEquals("音量 100%", PlayerUiLogic.gestureLabel(GestureMapper.Zone.VOLUME, 1.5f, 0))
        assertEquals("+00:15", PlayerUiLogic.gestureLabel(GestureMapper.Zone.SEEK, 0f, 15_000))
        assertEquals("", PlayerUiLogic.gestureLabel(GestureMapper.Zone.NONE, 0f, 0))
    }

    @Test fun abButtonStateMachine() {
        val ab = AbRepeat()
        assertEquals(PlayerUiLogic.AbButtonState.SET_A, PlayerUiLogic.abButtonState(ab))
        ab.setA(1_000)
        assertEquals(PlayerUiLogic.AbButtonState.SET_B, PlayerUiLogic.abButtonState(ab))
        assertTrue(ab.setB(5_000))
        assertEquals(PlayerUiLogic.AbButtonState.CLEAR, PlayerUiLogic.abButtonState(ab))
        assertTrue(PlayerUiLogic.abButtonLabel(ab).contains("循环中"))
        ab.clear()
        assertEquals(PlayerUiLogic.AbButtonState.SET_A, PlayerUiLogic.abButtonState(ab))
    }

    @Test fun historySubtitles() {
        assertTrue(PlayerUiLogic.historySubtitle(
            HistoryEntry("u", "t", 0, 60_000, 1)).startsWith("未开始"))
        assertTrue(PlayerUiLogic.historySubtitle(
            HistoryEntry("u", "t", 30_000, 60_000, 1)).contains("50%"))
        assertTrue(PlayerUiLogic.historySubtitle(
            HistoryEntry("u", "t", 59_000, 60_000, 1)).startsWith("已看完"))
        assertEquals("时长未知", PlayerUiLogic.historySubtitle(
            HistoryEntry("u", "t", 0, 0, 1)))
    }

    @Test fun screenshotFileName() {
        val name = PlayerUiLogic.screenshotFileName(1_700_000_000_000L, 65_000)
        assertTrue(name.startsWith("xplayer_"))
        assertTrue(name.endsWith("_65s.png"))
        assertTrue(PlayerUiLogic.screenshotFileName(0, -5).endsWith("_0s.png"))
    }

    @Test fun sleepAndSpeedLabels() {
        val timer = SleepTimer()
        assertEquals("睡眠定时：关闭", PlayerUiLogic.sleepTimerLabel(timer, 0))
        timer.start(0, 30)
        assertTrue(PlayerUiLogic.sleepTimerLabel(timer, 60_000).contains("29:00"))
        assertTrue(PlayerUiLogic.isSpeedSelected(1.5f, 1.5f))
        assertFalse(PlayerUiLogic.isSpeedSelected(1.5f, 2.0f))
        assertTrue(PlayerUiLogic.isSpeedSelected(Float.NaN, 1.0f))
    }
}
