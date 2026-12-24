package com.wangkm.xplayer.model

/**
 * 解码器选择与降级策略：三解码（Media3/Exo、IJK、系统）按格式与失败历史选型。
 * 纯逻辑，无 Android 依赖。对标 MX Player 的 HW/HW+/SW 解码切换与自动降级，
 * 这是 Xplayer 三解码架构的结构性优势，需要策略层把它用起来。
 */
object DecoderPolicy {

    enum class Decoder { MEDIA3, IJK, SYSTEM }

    enum class FailureKind {
        /** 容器/编码不支持（如 RMVB、特殊 MKV 编码）-> 换解码器。 */
        UNSUPPORTED_FORMAT,
        /** 硬解初始化失败 -> 先同解码器软解，再换解码器。 */
        DECODER_INIT,
        /** 网络错误 -> 不换解码器，应重试/提示网络。 */
        NETWORK,
        /** 源文件损坏/不存在 -> 不换解码器。 */
        SOURCE_ERROR,
        UNKNOWN
    }

    /** 按文件扩展名推荐首选解码器。 */
    fun preferredFor(uri: String): Decoder {
        val lower = uri.lowercase().substringBefore('?').substringBefore('#')
        return when {
            // 协议优先于扩展名：rtmp 拉流走 IJK、rtsp 走 Media3，不受路径后缀影响
            lower.startsWith("rtsp://") -> Decoder.MEDIA3
            lower.startsWith("rtmp://") || lower.startsWith("rtmps://") -> Decoder.IJK
            lower.endsWith(".m3u8") || lower.endsWith(".mpd") -> Decoder.MEDIA3
            lower.endsWith(".rmvb") || lower.endsWith(".rm") ||
                lower.endsWith(".flv") || lower.endsWith(".avi") ||
                lower.endsWith(".wmv") || lower.endsWith(".asf") -> Decoder.IJK
            else -> Decoder.MEDIA3
        }
    }

    /** 降级顺序：首选失败后依次尝试其余解码器（系统解码器兜底）。 */
    fun fallbackChain(preferred: Decoder): List<Decoder> =
        listOf(preferred) + Decoder.values().filter { it != preferred }
            .sortedBy { if (it == Decoder.SYSTEM) 1 else 0 }

    /**
     * 失败时决定下一步：返回下一个应尝试的解码器，null 表示不应再换（报错给用户）。
     * [tried] 为已尝试过的解码器集合。
     */
    fun nextOnFailure(current: Decoder, kind: FailureKind, tried: Set<Decoder>): Decoder? {
        when (kind) {
            FailureKind.NETWORK, FailureKind.SOURCE_ERROR -> return null
            else -> Unit
        }
        return fallbackChain(current).firstOrNull { it !in tried && it != current }
    }

    fun label(decoder: Decoder): String = when (decoder) {
        Decoder.MEDIA3 -> "Media3 硬解"
        Decoder.IJK -> "IJK 软解"
        Decoder.SYSTEM -> "系统解码"
    }
}
