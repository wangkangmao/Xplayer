package com.wangkm.xplayer.model

/**
 * 记忆播放策略：决定是否从上次位置续播。
 * 纯逻辑，宿主负责把位置存入 SharedPreferences/DataStore。
 */
object ResumePolicy {
    /** 小于该位置不续播（刚开头）。 */
    const val MIN_RESUME_MS: Long = 5_000L
    /** 距结尾小于该时长视为已看完，不续播。 */
    const val END_GUARD_MS: Long = 10_000L

    fun shouldResume(savedPositionMs: Long, durationMs: Long): Boolean {
        if (savedPositionMs < MIN_RESUME_MS) return false
        if (durationMs > 0 && savedPositionMs >= durationMs - END_GUARD_MS) return false
        return true
    }

    /** 应保存的位置；播完/接近结尾时返回 0 表示清除记录。 */
    fun positionToSave(currentPositionMs: Long, durationMs: Long): Long =
        if (shouldResume(currentPositionMs, durationMs)) currentPositionMs else 0L
}
