package com.wangkm.xplayer.model

/**
 * UI 接线层纯逻辑：手势浮层文案、A-B 按钮状态、历史进度文案、截图文件名。
 * 无 Android 依赖，可单元测试；Compose UI 只负责渲染与调用。
 */
object PlayerUiLogic {

    /** 手势浮层文案：亮度/音量百分比、进度变化。 */
    fun gestureLabel(zone: GestureMapper.Zone, value: Float, seekDeltaMs: Long): String =
        when (zone) {
            GestureMapper.Zone.BRIGHTNESS -> "亮度 ${(value.coerceIn(0f, 1f) * 100).toInt()}%"
            GestureMapper.Zone.VOLUME -> "音量 ${(value.coerceIn(0f, 1f) * 100).toInt()}%"
            GestureMapper.Zone.SEEK -> GestureMapper.seekDeltaLabel(seekDeltaMs)
            GestureMapper.Zone.NONE -> ""
        }

    enum class AbButtonState { SET_A, SET_B, CLEAR }

    /** A-B 循环按钮下一步动作：未设 A->设 A，已设 A 未设 B->设 B，已生效->清除。 */
    fun abButtonState(ab: AbRepeat): AbButtonState = when {
        !ab.hasA -> AbButtonState.SET_A
        !ab.hasB -> AbButtonState.SET_B
        else -> AbButtonState.CLEAR
    }

    fun abButtonLabel(ab: AbRepeat): String = when (abButtonState(ab)) {
        AbButtonState.SET_A -> "A-B 循环：设 A 点"
        AbButtonState.SET_B -> "A-B 循环：设 B 点"
        AbButtonState.CLEAR -> "A-B 循环中（点击清除）"
    }

    /** 历史条目副标题：进度百分比 + 剩余/总时长；已看完显示「已看完」。 */
    fun historySubtitle(entry: HistoryEntry): String = when {
        entry.isFinished -> "已看完 · ${MediaLibrary.formatDuration(entry.durationMs)}"
        entry.durationMs <= 0 -> "时长未知"
        entry.positionMs <= 0 -> "未开始 · ${MediaLibrary.formatDuration(entry.durationMs)}"
        else -> "看到 ${(entry.progress * 100).toInt()}% · " +
            "${MediaLibrary.formatDuration(entry.positionMs)} / ${MediaLibrary.formatDuration(entry.durationMs)}"
    }

    /** 截图文件名：xplayer_yyyyMMdd_HHmmss_位置秒.png，非法字符清洗。 */
    fun screenshotFileName(epochMs: Long, positionMs: Long): String {
        val fmt = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.ROOT)
        fmt.timeZone = java.util.TimeZone.getDefault()
        val sec = (positionMs.coerceAtLeast(0) / 1000)
        return "xplayer_${fmt.format(java.util.Date(epochMs))}_${sec}s.png"
    }

    /** 睡眠定时当前档位文案（剩余时间优先）。 */
    fun sleepTimerLabel(timer: SleepTimer, nowMs: Long): String =
        if (timer.isActive) "睡眠定时 ${timer.formatRemaining(nowMs)} 后暂停" else "睡眠定时：关闭"

    /** 倍速菜单项是否选中（容差比较）。 */
    fun isSpeedSelected(current: Float, step: Float): Boolean =
        kotlin.math.abs(PlaybackSpeed.clamp(current) - step) < 0.001f
}
