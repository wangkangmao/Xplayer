package com.wangkm.xplayer.model

/**
 * A-B 循环逻辑：设置 A/B 点、判断是否需要跳回 A 点。
 * 纯逻辑，无 Android 依赖，可单元测试。对标 MX Player / mpv 的 A-B loop。
 */
class AbRepeat {
    var pointAMs: Long = -1L
        private set
    var pointBMs: Long = -1L
        private set

    val hasA: Boolean get() = pointAMs >= 0
    val hasB: Boolean get() = pointBMs >= 0
    /** A、B 都已设置且 B>A 时循环生效。 */
    val isActive: Boolean get() = hasA && hasB && pointBMs > pointAMs

    /** 在当前位置打 A 点；若已有 B 且 B<=A 则清除 B（重新选段）。 */
    fun setA(positionMs: Long) {
        pointAMs = positionMs.coerceAtLeast(0)
        if (hasB && pointBMs <= pointAMs) pointBMs = -1L
    }

    /**
     * 在当前位置打 B 点。要求已设 A 且 B>A（至少间隔 [MIN_SEGMENT_MS]），
     * 否则返回 false 且不修改状态。
     */
    fun setB(positionMs: Long): Boolean {
        if (!hasA) return false
        if (positionMs - pointAMs < MIN_SEGMENT_MS) return false
        pointBMs = positionMs
        return true
    }

    fun clear() { pointAMs = -1L; pointBMs = -1L }

    /**
     * 播放位置更新时调用：若循环生效且位置到达/越过 B 点，
     * 返回应跳回的位置（A 点）；否则返回 null。
     */
    fun onPosition(positionMs: Long): Long? =
        if (isActive && positionMs >= pointBMs) pointAMs else null

    companion object {
        const val MIN_SEGMENT_MS: Long = 500L
    }
}
