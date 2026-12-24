package com.wangkm.xplayer.model

/**
 * 跳转到时间：解析用户输入（"1:23:45" / "23:45" / "90s" / "5m" / 纯秒数 / 百分比），
 * 换算为目标位置并钳制。纯逻辑，无 Android 依赖。对标 VLC / mpv 的跳转到时间。
 */
object TimeJump {

    /**
     * 解析输入为毫秒，无法解析返回 null。
     * 支持：H:MM:SS、MM:SS、"90"（秒）、"90s"、"5m"、"1h30m"、"50%"（需 durationMs）。
     */
    fun parse(input: String, durationMs: Long = 0): Long? {
        val text = input.trim().lowercase()
        if (text.isEmpty()) return null

        if (text.endsWith("%")) {
            val pct = text.dropLast(1).toDoubleOrNull() ?: return null
            if (durationMs <= 0 || pct < 0 || pct > 100) return null
            return (durationMs * pct / 100).toLong()
        }

        if (text.contains(':')) {
            val parts = text.split(":")
            if (parts.size !in 2..3) return null
            val nums = parts.map { it.toLongOrNull() ?: return null }
            if (nums.any { it < 0 }) return null
            val (h, m, s) = if (nums.size == 3) Triple(nums[0], nums[1], nums[2])
                            else Triple(0L, nums[0], nums[1])
            if (m >= 60 || s >= 60) return null
            return secondsToMs(h, m, s)
        }

        // 组合单位 1h30m / 5m / 90s
        val unitRegex = Regex("""^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?$""")
        unitRegex.matchEntire(text)?.let { match ->
            val (h, m, s) = match.destructured
            if (h.isEmpty() && m.isEmpty() && s.isEmpty()) return null
            return secondsToMs(h.toLongOrNull() ?: 0, m.toLongOrNull() ?: 0,
                s.toLongOrNull() ?: 0)
        }

        // 纯数字按秒
        val seconds = text.toLongOrNull() ?: return null
        if (seconds < 0) return null
        return secondsToMs(0, 0, seconds)
    }

    /** 解析并钳制到 [0, durationMs]（时长未知只钳下限），无法解析返回 null。 */
    fun parseClamped(input: String, durationMs: Long): Long? {
        val ms = parse(input, durationMs) ?: return null
        return if (durationMs > 0) ms.coerceIn(0, durationMs) else ms.coerceAtLeast(0)
    }

    /** h/m/s 换算毫秒，溢出（超大输入）返回 null 而非回绕成负数/乱值。 */
    private fun secondsToMs(h: Long, m: Long, s: Long): Long? = try {
        Math.multiplyExact(
            Math.addExact(Math.addExact(Math.multiplyExact(h, 3600L),
                Math.multiplyExact(m, 60L)), s), 1000L)
    } catch (e: ArithmeticException) {
        null
    }
}
