package com.wangkm.xplayer.model

/**
 * 睡眠定时器逻辑：预设档位、到期判断、剩余时间文案。
 * 纯逻辑（时间由调用方传入），无 Android 依赖，可单元测试。
 * 对标 MX Player / VLC 的睡眠定时器。
 */
class SleepTimer {
    /** 到期时间戳（ms），0 表示未开启。 */
    var deadlineMs: Long = 0L
        private set

    val isActive: Boolean get() = deadlineMs > 0L

    /** 以 [nowMs] 为起点开启 [minutes] 分钟定时；minutes<=0 视为关闭。 */
    fun start(nowMs: Long, minutes: Int) {
        deadlineMs = if (minutes <= 0) 0L else nowMs + minutes.toLong() * 60_000L
    }

    fun cancel() { deadlineMs = 0L }

    /** 是否已到期（到期后调用方应暂停播放并 cancel）。 */
    fun isExpired(nowMs: Long): Boolean = isActive && nowMs >= deadlineMs

    /** 剩余毫秒，未开启返回 0，已过期返回 0。 */
    fun remainingMs(nowMs: Long): Long =
        if (!isActive) 0L else (deadlineMs - nowMs).coerceAtLeast(0L)

    /** 剩余时间文案，如 29:59 / 1:05:00；未开启返回空串。 */
    fun formatRemaining(nowMs: Long): String {
        if (!isActive) return ""
        val totalSec = (remainingMs(nowMs) + 999) / 1000 // 向上取整，避免显示 0:00 却未到期
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    companion object {
        /** 预设档位（分钟），0 = 关闭。 */
        val PRESETS: List<Int> = listOf(0, 10, 15, 30, 45, 60, 90, 120)

        fun presetLabel(minutes: Int): String = when {
            minutes <= 0 -> "关闭"
            minutes < 60 -> "${minutes}分钟"
            minutes % 60 == 0 -> "${minutes / 60}小时"
            else -> "${minutes / 60}小时${minutes % 60}分钟"
        }
    }
}
