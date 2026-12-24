package com.wangkm.xplayer.model

/**
 * 播放功能协调器：把睡眠定时、A-B 循环、播放历史接到播放器的进度回调上。
 * 纯逻辑：播放器每秒（或进度变化时）调用 [onProgress]，协调器通过回调发出动作，
 * UI/播放器层负责真正执行 pause/seek。无 Android 依赖，可单元测试。
 */
class PlaybackFeatures(
    private val onPauseRequested: () -> Unit,
    private val onSeekRequested: (positionMs: Long) -> Unit
) {
    val sleepTimer = SleepTimer()
    val abRepeat = AbRepeat()
    val history = PlaybackHistory()

    private var currentUri: String? = null
    private var currentTitle: String = ""
    private var lastPositionMs: Long = 0
    private var lastDurationMs: Long = 0

    /** 开始播放新内容时调用；返回应续播的位置（无记录/已看完返回 0）。 */
    fun onPlayStarted(uri: String, title: String): Long {
        // 先把上一条的进度落盘
        flushHistory(nowMs = System.currentTimeMillis())
        currentUri = uri
        currentTitle = title
        lastPositionMs = 0
        lastDurationMs = 0
        abRepeat.clear() // 换片清除 A-B 段
        val entry = history.find(uri) ?: return 0L
        return if (ResumePolicy.shouldResume(entry.positionMs, entry.durationMs))
            entry.positionMs else 0L
    }

    /**
     * 进度回调（建议每 500ms~1s 调用一次）。
     * 处理顺序：A-B 循环跳回 -> 睡眠定时到期暂停。
     */
    fun onProgress(positionMs: Long, durationMs: Long, nowMs: Long) {
        lastPositionMs = positionMs
        lastDurationMs = durationMs
        abRepeat.onPosition(positionMs)?.let { onSeekRequested(it) }
        if (sleepTimer.isExpired(nowMs)) {
            sleepTimer.cancel()
            flushHistory(nowMs)
            onPauseRequested()
        }
    }

    /** 暂停/退出/切后台时调用，把当前进度写入历史。 */
    fun onPlaybackStopped(nowMs: Long) = flushHistory(nowMs)

    private fun flushHistory(nowMs: Long) {
        val uri = currentUri ?: return
        if (lastDurationMs <= 0) return
        history.record(uri, currentTitle, lastPositionMs, lastDurationMs, nowMs)
    }
}
