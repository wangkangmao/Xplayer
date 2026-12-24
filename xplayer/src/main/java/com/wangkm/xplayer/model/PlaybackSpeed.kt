package com.wangkm.xplayer.model

/**
 * 倍速档位逻辑：统一 0.5x ~ 2.0x 档位、循环切换与显示文案。
 * 纯逻辑，无 Android 依赖，可单元测试。
 */
object PlaybackSpeed {
    val STEPS: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    const val DEFAULT: Float = 1.0f

    /** 把任意倍速钳制到支持范围。 */
    fun clamp(speed: Float): Float = speed.coerceIn(STEPS.first(), STEPS.last())

    /** 返回当前倍速的下一档，超过最高档回到最低档；非法值先吸附到最近档位。 */
    fun next(current: Float): Float {
        val idx = STEPS.indexOfFirst { kotlin.math.abs(it - current) < 0.001f }
        return if (idx < 0) nearest(current) else STEPS[(idx + 1) % STEPS.size]
    }

    /** 吸附到最近的档位。 */
    fun nearest(speed: Float): Float = STEPS.minByOrNull { kotlin.math.abs(it - speed) } ?: DEFAULT

    /** 显示文案，如 1.0x / 1.25x / 0.5x。 */
    fun format(speed: Float): String {
        val v = clamp(speed)
        return if (v == v.toInt().toFloat()) "${v.toInt()}.0x" else "${v}x"
    }
}
