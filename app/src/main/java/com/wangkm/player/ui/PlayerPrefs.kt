package com.wangkm.player.ui

import android.content.Context
import com.wangkm.xplayer.model.Bookmarks
import com.wangkm.xplayer.model.PlaybackHistory
import com.wangkm.xplayer.model.SubtitleSettings

/** 播放器 UI 持久化：历史、书签、字幕设置存 SharedPreferences（模型自带序列化）。 */
class PlayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("xplayer_ui", Context.MODE_PRIVATE)

    fun loadHistory(): PlaybackHistory =
        PlaybackHistory.deserialize(prefs.getString(KEY_HISTORY, "") ?: "")

    fun saveHistory(history: PlaybackHistory) {
        prefs.edit().putString(KEY_HISTORY, history.serialize()).apply()
    }

    fun loadBookmarks(): Bookmarks =
        Bookmarks.deserialize(prefs.getString(KEY_BOOKMARKS, "") ?: "")

    fun saveBookmarks(bookmarks: Bookmarks) {
        prefs.edit().putString(KEY_BOOKMARKS, bookmarks.serialize()).apply()
    }

    fun loadSubtitleSettings(): SubtitleSettings =
        SubtitleSettings.deserialize(prefs.getString(KEY_SUBTITLE, "") ?: "")

    fun saveSubtitleSettings(settings: SubtitleSettings) {
        prefs.edit().putString(KEY_SUBTITLE, settings.serialize()).apply()
    }

    fun loadSpeed(): Float = prefs.getFloat(KEY_SPEED, 1.0f)
    fun saveSpeed(speed: Float) { prefs.edit().putFloat(KEY_SPEED, speed).apply() }

    companion object {
        private const val KEY_HISTORY = "history"
        private const val KEY_BOOKMARKS = "bookmarks"
        private const val KEY_SUBTITLE = "subtitle_settings"
        private const val KEY_SPEED = "speed"
    }
}
