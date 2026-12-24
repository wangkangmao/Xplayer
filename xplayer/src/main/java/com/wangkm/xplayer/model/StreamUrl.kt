package com.wangkm.xplayer.model

/**
 * 网络流地址校验与分类：HTTP(S)/RTSP/RTMP/HLS/DASH/SMB/WebDAV/FTP。
 * 纯逻辑，无 Android 依赖；实际拉流由 Media3/IJK 负责。
 * 对标 VLC / mpv 的网络流打开与协议支持。
 */
object StreamUrl {

    enum class Protocol { HTTP, HTTPS, RTSP, RTMP, SMB, WEBDAV, FTP, FILE, UNKNOWN }

    enum class StreamType { HLS, DASH, PROGRESSIVE, LIVE_UNKNOWN, UNKNOWN }

    data class Parsed(
        val raw: String,
        val protocol: Protocol,
        val type: StreamType,
        val host: String?,
        val isValid: Boolean,
        val error: String?
    )

    fun parse(input: String): Parsed {
        val raw = input.trim()
        if (raw.isEmpty()) return Parsed(raw, Protocol.UNKNOWN, StreamType.UNKNOWN, null, false, "地址为空")
        val lower = raw.lowercase()
        val protocol = when {
            lower.startsWith("https://") -> Protocol.HTTPS
            lower.startsWith("http://") -> Protocol.HTTP
            lower.startsWith("rtsp://") -> Protocol.RTSP
            lower.startsWith("rtmp://") || lower.startsWith("rtmps://") -> Protocol.RTMP
            lower.startsWith("smb://") -> Protocol.SMB
            lower.startsWith("dav://") || lower.startsWith("davs://") ||
                lower.startsWith("webdav://") -> Protocol.WEBDAV
            lower.startsWith("ftp://") -> Protocol.FTP
            lower.startsWith("file://") || raw.startsWith("/") -> Protocol.FILE
            else -> Protocol.UNKNOWN
        }
        if (protocol == Protocol.UNKNOWN) {
            return Parsed(raw, protocol, StreamType.UNKNOWN, null, false,
                "不支持的协议，需以 http/https/rtsp/rtmp/smb/ftp 开头")
        }
        val host = extractHost(raw)
        if (protocol != Protocol.FILE && host.isNullOrBlank()) {
            return Parsed(raw, protocol, StreamType.UNKNOWN, host, false, "地址缺少主机名")
        }
        if (raw.contains(' ')) {
            return Parsed(raw, protocol, StreamType.UNKNOWN, host, false, "地址包含空格，请检查")
        }
        // 类型按路径判断（剥掉 query/fragment），避免 ?next=live.m3u8 把 mp4 误判为 HLS
        val path = lower.substringBefore('?').substringBefore('#')
        val type = when {
            path.endsWith(".m3u8") -> StreamType.HLS
            path.endsWith(".mpd") -> StreamType.DASH
            protocol == Protocol.RTSP || protocol == Protocol.RTMP -> StreamType.LIVE_UNKNOWN
            MediaLibrary.isVideo(path) -> StreamType.PROGRESSIVE
            else -> StreamType.UNKNOWN
        }
        return Parsed(raw, protocol, type, host, true, null)
    }

    fun isValid(input: String): Boolean = parse(input).isValid

    /** Media3 原生可播（HTTP/HTTPS 的 HLS/DASH/渐进式、RTSP）；SMB/FTP 需额外数据源。 */
    fun isMedia3Native(parsed: Parsed): Boolean = when (parsed.protocol) {
        Protocol.HTTP, Protocol.HTTPS, Protocol.RTSP, Protocol.FILE -> true
        else -> false
    }

    private fun extractHost(url: String): String? {
        val afterScheme = url.substringAfter("://", "")
        if (afterScheme.isEmpty()) return null
        val authority = afterScheme.substringBefore('/').substringBefore('?')
        val hostPort = authority.substringAfter('@') // 去掉 user:pass@
        val host = if (hostPort.startsWith("[")) hostPort.substringBefore(']') + "]"
                   else hostPort.substringBefore(':')
        return host.ifBlank { null }
    }
}
