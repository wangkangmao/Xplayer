package com.wangkm.xplayer.model

/**
 * 字幕样式与延迟设置模型：字号、颜色、描边/背景、底部边距、字幕延迟。
 * 纯逻辑 + 序列化，无 Android 依赖；UI 层把 ARGB Int 直接用于 TextView/Media3 CaptionStyle。
 * 对标 MX Player / mpv 的字幕样式自定义与字幕延迟调整。
 */
data class SubtitleSettings(
    /** 字号缩放倍率 0.5..2.0，1.0 为默认。 */
    val textScale: Float = 1.0f,
    /** 文字颜色 ARGB。 */
    val textColor: Int = 0xFFFFFFFF.toInt(),
    /** 背景颜色 ARGB，0 表示透明。 */
    val backgroundColor: Int = 0x80000000.toInt(),
    /** 是否启用文字描边（阴影）。 */
    val edgeEnabled: Boolean = true,
    /** 距底部边距占屏高比例 0..0.4。 */
    val bottomMarginFraction: Float = 0.06f,
    /** 字幕延迟 ms，正数=字幕延后显示，范围 ±10s。 */
    val delayMs: Long = 0L,
    /** 双字幕：第二字幕轨语言代码，null 表示关闭。 */
    val secondaryLanguage: String? = null
) {
    fun normalized(): SubtitleSettings = copy(
        textScale = textScale.coerceIn(0.5f, 2.0f),
        bottomMarginFraction = bottomMarginFraction.coerceIn(0f, 0.4f),
        delayMs = delayMs.coerceIn(-MAX_DELAY_MS, MAX_DELAY_MS)
    )

    /** 调整延迟（步进 100ms 吸附），返回新设置。 */
    fun adjustDelay(deltaMs: Long): SubtitleSettings {
        val stepped = ((delayMs + deltaMs) / 100) * 100
        return copy(delayMs = stepped.coerceIn(-MAX_DELAY_MS, MAX_DELAY_MS))
    }

    /** 延迟显示文案，如 +0.5s / -1.2s / 0s。 */
    fun delayLabel(): String = when {
        delayMs == 0L -> "0s"
        delayMs > 0 -> "+${delayMs / 1000.0}s"
        else -> "${delayMs / 1000.0}s"
    }

    /** 简单 key=value 序列化，便于 SharedPreferences 存储。 */
    fun serialize(): String {
        val n = normalized()
        return listOf(
            "scale=${n.textScale}", "color=${n.textColor}", "bg=${n.backgroundColor}",
            "edge=${if (n.edgeEnabled) 1 else 0}", "margin=${n.bottomMarginFraction}",
            "delay=${n.delayMs}", "second=${n.secondaryLanguage ?: ""}"
        ).joinToString(";")
    }

    companion object {
        const val MAX_DELAY_MS: Long = 10_000L

        /** 预设文字颜色（白/黄/绿/青）。 */
        val COLOR_PRESETS: List<Int> = listOf(
            0xFFFFFFFF.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF00.toInt(), 0xFF00FFFF.toInt()
        )

        fun deserialize(text: String): SubtitleSettings {
            if (text.isBlank()) return SubtitleSettings()
            val map = text.split(";").mapNotNull {
                val idx = it.indexOf('=')
                if (idx <= 0) null else it.substring(0, idx) to it.substring(idx + 1)
            }.toMap()
            val d = SubtitleSettings()
            return SubtitleSettings(
                textScale = map["scale"]?.toFloatOrNull() ?: d.textScale,
                textColor = map["color"]?.toIntOrNull() ?: d.textColor,
                backgroundColor = map["bg"]?.toIntOrNull() ?: d.backgroundColor,
                edgeEnabled = map["edge"]?.let { it == "1" } ?: d.edgeEnabled,
                bottomMarginFraction = map["margin"]?.toFloatOrNull() ?: d.bottomMarginFraction,
                delayMs = map["delay"]?.toLongOrNull() ?: d.delayMs,
                secondaryLanguage = map["second"]?.ifBlank { null }
            ).normalized()
        }
    }
}
