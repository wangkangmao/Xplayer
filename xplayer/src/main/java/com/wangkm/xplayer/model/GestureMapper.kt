package com.wangkm.xplayer.model

/**
 * 手势映射纯逻辑：把滑动距离换算为亮度/音量/进度变化，含死区与灵敏度。
 * UI 层（GestureController）负责采集触摸事件并应用结果。
 * 对标 MX Player / mpv-android：左半屏调亮度、右半屏调音量、横滑调进度。
 */
object GestureMapper {

    enum class Zone { BRIGHTNESS, VOLUME, SEEK, NONE }

    /** 触摸死区（px），小于此位移不判定为滑动手势。 */
    const val TOUCH_SLOP_PX: Float = 24f

    /**
     * 根据起始点与位移判定手势类型：
     * 横向位移占优 -> SEEK；纵向占优 -> 按起始点左右半屏分亮度/音量。
     */
    fun classify(startX: Float, screenWidth: Float, dx: Float, dy: Float): Zone {
        if (screenWidth <= 0) return Zone.NONE
        val adx = kotlin.math.abs(dx); val ady = kotlin.math.abs(dy)
        if (adx < TOUCH_SLOP_PX && ady < TOUCH_SLOP_PX) return Zone.NONE
        return if (adx > ady) Zone.SEEK
               else if (startX < screenWidth / 2f) Zone.BRIGHTNESS else Zone.VOLUME
    }

    /**
     * 纵向滑动换算 0f..1f 的目标值（亮度/音量通用）：
     * 上滑增大、下滑减小，滑满屏高变化 [sensitivity]（默认 1.0 即全程）。
     */
    fun verticalValue(startValue: Float, dy: Float, screenHeight: Float,
                      sensitivity: Float = 1.0f): Float {
        if (screenHeight <= 0) return startValue.coerceIn(0f, 1f)
        val delta = -dy / screenHeight * sensitivity
        return (startValue + delta).coerceIn(0f, 1f)
    }

    /**
     * 横向滑动换算目标进度（ms）：滑满屏宽对应 [fullSwipeMs]（默认 90 秒），
     * 结果钳制在 [0, durationMs]；时长未知（<=0）时只钳制下限。
     */
    fun seekPosition(startPositionMs: Long, dx: Float, screenWidth: Float,
                     durationMs: Long, fullSwipeMs: Long = 90_000L): Long {
        if (screenWidth <= 0) return startPositionMs.coerceAtLeast(0)
        val delta = (dx / screenWidth * fullSwipeMs).toLong()
        val target = startPositionMs + delta
        return if (durationMs > 0) target.coerceIn(0, durationMs) else target.coerceAtLeast(0)
    }

    /** 进度变化文案，如 +00:15 / -01:30 / +1:30:00（超 1 小时带小时位）。 */
    fun seekDeltaLabel(deltaMs: Long): String {
        val sign = if (deltaMs >= 0) "+" else "-"
        val totalSec = kotlin.math.abs(deltaMs) / 1000
        val h = totalSec / 3600; val m = (totalSec % 3600) / 60; val s = totalSec % 60
        return if (h > 0) "%s%d:%02d:%02d".format(sign, h, m, s)
               else "%s%02d:%02d".format(sign, m, s)
    }

    /** 双击区域判定：左 1/3 快退、右 1/3 快进、中间播放/暂停。 */
    enum class DoubleTapAction { REWIND, TOGGLE_PLAY, FORWARD }

    fun doubleTapAction(x: Float, screenWidth: Float): DoubleTapAction {
        if (screenWidth <= 0) return DoubleTapAction.TOGGLE_PLAY
        return when {
            x < screenWidth / 3f -> DoubleTapAction.REWIND
            x > screenWidth * 2f / 3f -> DoubleTapAction.FORWARD
            else -> DoubleTapAction.TOGGLE_PLAY
        }
    }

    const val DOUBLE_TAP_SEEK_MS: Long = 10_000L
}
