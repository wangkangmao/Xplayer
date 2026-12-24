package com.wangkm.xplayer.model

/**
 * 倍速档位逻辑：0.25x ~ 4.0x 档位、循环切换、长按加速与显示文案。
 * 纯逻辑，无 Android 依赖，可单元测试。
 * 对标 MX Player / Next Player 的宽倍速范围与长按 2x 加速。
 */
object PlaybackSpeed {
    val STEPS: List<Float> = listOf(
        0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 4.0f
    )
    const val DEFAULT: Float = 1.0f

    /** 长按加速倍率（在当前倍速基础上，封顶 4x）。 */
    const val LONG_PRESS_BOOST: Float = 2.0f

    /** 把任意倍速钳制到支持范围；NaN 回退默认档，避免污染播放器倍速。 */
    fun clamp(speed: Float): Float =
        if (speed.isNaN()) DEFAULT else speed.coerceIn(STEPS.first(), STEPS.last())

    /** 返回当前倍速的下一档，超过最高档回到最低档；非法值先吸附到最近档位。 */
    fun next(current: Float): Float {
        val idx = STEPS.indexOfFirst { kotlin.math.abs(it - current) < 0.001f }
        return if (idx < 0) nearest(current) else STEPS[(idx + 1) % STEPS.size]
    }

    /** 返回当前倍速的上一档，低于最低档回到最高档。 */
    fun previous(current: Float): Float {
        val idx = STEPS.indexOfFirst { kotlin.math.abs(it - current) < 0.001f }
        return if (idx < 0) nearest(current)
               else STEPS[(idx - 1 + STEPS.size) % STEPS.size]
    }

    /** 吸附到最近的档位；NaN 回退默认档。 */
    fun nearest(speed: Float): Float =
        if (speed.isNaN()) DEFAULT
        else STEPS.minByOrNull { kotlin.math.abs(it - speed) } ?: DEFAULT

    /** 长按加速时的实际倍速：当前倍速 * 2，封顶 4x；松开后恢复原倍速由调用方处理。 */
    fun boosted(current: Float): Float = clamp(current * LONG_PRESS_BOOST)

    /** 显示文案，如 1.0x / 1.25x / 0.25x。 */
    fun format(speed: Float): String {
        val v = clamp(speed)
        return if (v == v.toInt().toFloat()) "${v.toInt()}.0x" else "${v}x"
    }
}
