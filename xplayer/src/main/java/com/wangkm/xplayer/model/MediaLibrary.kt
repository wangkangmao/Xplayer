package com.wangkm.xplayer.model

/**
 * 媒体库纯逻辑：视频文件识别、排序、搜索过滤、时长/大小文案。
 * 文件扫描（MediaStore）由 UI/数据层负责，这里只做可测的变换。
 * 对标 VLC / Nova 的文件浏览排序与搜索。
 */
data class MediaItem(
    val uri: String,
    val name: String,
    val sizeBytes: Long = 0,
    val durationMs: Long = 0,
    val modifiedAtMs: Long = 0,
    val folder: String = ""
)

object MediaLibrary {

    enum class SortOrder { NAME_ASC, NAME_DESC, DATE_DESC, DATE_ASC, SIZE_DESC, DURATION_DESC }

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "3gp", "ts",
        "m2ts", "mpg", "mpeg", "rmvb", "rm", "vob", "ogv", "f4v", "asf", "divx"
    )

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "aac", "flac", "wav", "ogg", "m4a", "opus", "wma", "ape", "dts", "ac3"
    )

    private val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub", "sbv")

    fun extensionOf(name: String): String =
        name.substringAfterLast('.', "").lowercase()

    fun isVideo(name: String): Boolean = extensionOf(name) in VIDEO_EXTENSIONS
    fun isAudio(name: String): Boolean = extensionOf(name) in AUDIO_EXTENSIONS
    fun isSubtitle(name: String): Boolean = extensionOf(name) in SUBTITLE_EXTENSIONS

    /** 去掉扩展名的显示名。 */
    fun displayName(name: String): String = name.substringBeforeLast('.').ifBlank { name }

    fun sort(items: List<MediaItem>, order: SortOrder): List<MediaItem> = when (order) {
        SortOrder.NAME_ASC -> items.sortedBy { it.name.lowercase() }
        SortOrder.NAME_DESC -> items.sortedByDescending { it.name.lowercase() }
        SortOrder.DATE_DESC -> items.sortedByDescending { it.modifiedAtMs }
        SortOrder.DATE_ASC -> items.sortedBy { it.modifiedAtMs }
        SortOrder.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
        SortOrder.DURATION_DESC -> items.sortedByDescending { it.durationMs }
    }

    /** 关键词搜索：匹配文件名或文件夹，不区分大小写；空关键词返回全部。 */
    fun search(items: List<MediaItem>, query: String): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return items
        return items.filter { it.name.lowercase().contains(q) || it.folder.lowercase().contains(q) }
    }

    /** 按文件夹分组，组内按名称排序，组按文件夹名排序。 */
    fun groupByFolder(items: List<MediaItem>): Map<String, List<MediaItem>> =
        items.groupBy { it.folder }
            .toSortedMap()
            .mapValues { (_, v) -> sort(v, SortOrder.NAME_ASC) }

    /** 时长文案：1:02:03 / 12:34，未知返回 --:--。 */
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0) return "--:--"
        val totalSec = durationMs / 1000
        val h = totalSec / 3600; val m = (totalSec % 3600) / 60; val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** 文件大小文案：1.2 GB / 345 MB / 12 KB。 */
    fun formatSize(bytes: Long): String {
        if (bytes < 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble(); var idx = 0
        while (value >= 1024 && idx < units.lastIndex) { value /= 1024; idx++ }
        return if (idx == 0) "$bytes B"
               else "%.1f %s".format(java.util.Locale.ROOT, value, units[idx])
    }

    /**
     * 为视频文件在同目录字幕列表中找匹配外挂字幕：
     * 同名优先（movie.srt），其次同名前缀（movie.zh.srt / movie.eng.ass）。
     */
    fun findMatchingSubtitle(videoName: String, subtitleNames: List<String>): String? {
        val base = displayName(videoName).lowercase()
        val subs = subtitleNames.filter { isSubtitle(it) }
        // 只接受同名或「同名.语言」形式，避免 movie2.srt 被误配给 movie.mkv
        return subs.firstOrNull { displayName(it).lowercase() == base }
            ?: subs.firstOrNull { displayName(it).lowercase().startsWith("$base.") }
    }
}
