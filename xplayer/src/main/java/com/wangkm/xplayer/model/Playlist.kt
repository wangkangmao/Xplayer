package com.wangkm.xplayer.model

/** 播放列表循环模式。 */
enum class RepeatMode { OFF, ALL, ONE }

/**
 * 播放列表纯逻辑：顺序播放、上一首/下一首、循环模式。
 * 不持有播放器引用，宿主根据 [nextIndex]/[previousIndex] 切换数据源。
 */
class Playlist<T>(items: List<T> = emptyList()) {
    private val _items = items.toMutableList()
    val items: List<T> get() = _items.toList()
    var currentIndex: Int = if (_items.isEmpty()) -1 else 0
        private set
    var repeatMode: RepeatMode = RepeatMode.OFF

    val size: Int get() = _items.size
    val current: T? get() = _items.getOrNull(currentIndex)

    fun setItems(newItems: List<T>, startIndex: Int = 0) {
        _items.clear(); _items.addAll(newItems)
        currentIndex = if (_items.isEmpty()) -1 else startIndex.coerceIn(0, _items.lastIndex)
    }

    fun add(item: T) {
        _items.add(item)
        if (currentIndex < 0) currentIndex = 0
    }

    /** 移动到指定下标，成功返回该项。 */
    fun moveTo(index: Int): T? {
        if (index !in _items.indices) return null
        currentIndex = index
        return current
    }

    /**
     * 计算下一项下标。手动切歌（[manual]=true）时单曲循环不生效；
     * 自动播完时 [RepeatMode.ONE] 返回当前下标。无下一项返回 -1。
     */
    fun nextIndex(manual: Boolean = true): Int {
        if (_items.isEmpty()) return -1
        if (!manual && repeatMode == RepeatMode.ONE) return currentIndex
        val next = currentIndex + 1
        return when {
            next <= _items.lastIndex -> next
            repeatMode == RepeatMode.ALL -> 0
            else -> -1
        }
    }

    fun previousIndex(): Int {
        if (_items.isEmpty()) return -1
        val prev = currentIndex - 1
        return when {
            prev >= 0 -> prev
            repeatMode == RepeatMode.ALL -> _items.lastIndex
            else -> -1
        }
    }

    /** 切到下一项并返回，无下一项返回 null 且不改变当前下标。 */
    fun next(manual: Boolean = true): T? {
        val idx = nextIndex(manual)
        return if (idx < 0) null else moveTo(idx)
    }

    fun previous(): T? {
        val idx = previousIndex()
        return if (idx < 0) null else moveTo(idx)
    }
}
