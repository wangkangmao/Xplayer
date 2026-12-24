package com.wangkm.xplayer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 边界/异常/状态转换补充测试：覆盖各纯逻辑模块的临界值、非法输入、
 * 序列化往返与协调器时序。与 FeatureLogicTest 等互补，不重复已有用例。
 */
class EdgeCaseLogicTest {

    // ---- PlaybackSpeed ----
    @Test fun speed_nanInfinityAndSnap() {
        assertEquals(PlaybackSpeed.DEFAULT, PlaybackSpeed.clamp(Float.NaN))
        assertEquals(4.0f, PlaybackSpeed.clamp(Float.POSITIVE_INFINITY))
        assertEquals(0.25f, PlaybackSpeed.clamp(Float.NEGATIVE_INFINITY))
        assertEquals("1.0x", PlaybackSpeed.format(Float.NaN))
        assertEquals(1.0f, PlaybackSpeed.next(Float.NaN)) // 非法值吸附到默认档
        assertEquals(0.5f, PlaybackSpeed.previous(0.6f))  // 非法值吸附到最近档
        assertEquals(0.25f, PlaybackSpeed.boosted(0.1f))  // 长按加速也钳制下限
        assertEquals("0.5x", PlaybackSpeed.format(0.5f))
        assertEquals("4.0x", PlaybackSpeed.format(99f))
    }

    // ---- Playlist ----
    @Test fun playlist_emptyAddAndSetItemsClamp() {
        val p = Playlist<String>()
        assertEquals(-1, p.currentIndex)
        assertNull(p.current)
        assertNull(p.next())
        assertNull(p.previous())
        p.add("x")
        assertEquals("x", p.current) // 空列表 add 后自动选中首项
        p.setItems(listOf("a", "b"), startIndex = 99)
        assertEquals("b", p.current) // startIndex 钳制到末项
        p.setItems(listOf("a", "b"), startIndex = -5)
        assertEquals("a", p.current)
        p.setItems(emptyList())
        assertEquals(-1, p.currentIndex)
        assertEquals(0, p.size)
    }

    @Test fun playlist_moveToInvalidAndSingleItemRepeat() {
        val p = Playlist(listOf("only"))
        assertNull(p.moveTo(1))
        assertNull(p.moveTo(-1))
        assertEquals("only", p.current) // 非法 moveTo 不改变当前项
        assertNull(p.next())            // OFF 单曲到尾停止
        p.repeatMode = RepeatMode.ALL
        assertEquals("only", p.next())     // ALL 单曲绕回自身
        assertEquals("only", p.previous())
        p.repeatMode = RepeatMode.ONE
        assertEquals("only", p.next(manual = false)) // 自动重播
        assertNull(p.next(manual = true))            // 手动切歌无下一首
        assertEquals(listOf("only"), p.items)
    }

    // ---- ResumePolicy ----
    @Test fun resume_exactBoundariesAndUnknownDuration() {
        assertTrue(ResumePolicy.shouldResume(5_000, 60_000))   // 恰好 5s 可续播
        assertFalse(ResumePolicy.shouldResume(4_999, 60_000))
        assertFalse(ResumePolicy.shouldResume(50_000, 60_000)) // 恰好距尾 10s 视为看完
        assertTrue(ResumePolicy.shouldResume(49_999, 60_000))
        assertTrue(ResumePolicy.shouldResume(30_000, 0))       // 时长未知只看下限
        assertTrue(ResumePolicy.shouldResume(30_000, -1))
        assertFalse(ResumePolicy.shouldResume(70_000, 60_000)) // 位置超过时长
        assertEquals(0L, ResumePolicy.positionToSave(-100, 60_000))
        assertEquals(0L, ResumePolicy.positionToSave(0, 0))
    }

    // ---- SleepTimer ----
    @Test fun sleepTimer_restartZeroCancelsAndCeilFormat() {
        val t = SleepTimer()
        t.start(nowMs = 0, minutes = 10)
        t.start(nowMs = 5 * 60_000, minutes = 10) // 重启顺延到期点
        assertFalse(t.isExpired(14 * 60_000))
        assertTrue(t.isExpired(15 * 60_000))
        assertEquals(0L, t.remainingMs(99 * 60_000)) // 过期后剩余为 0
        t.start(nowMs = 0, minutes = 0)              // 0 分钟 = 关闭已有定时
        assertFalse(t.isActive)
        t.start(nowMs = 0, minutes = -5)
        assertFalse(t.isActive)
        // 剩余 1ms 向上取整显示 0:01，避免显示 0:00 却未到期
        t.start(nowMs = 0, minutes = 1)
        assertEquals("0:01", t.formatRemaining(59_999))
        assertEquals("1:30:00", SleepTimer().apply { start(0, 90) }.formatRemaining(0))
        assertEquals("关闭", SleepTimer.presetLabel(-10))
        assertEquals("2小时", SleepTimer.presetLabel(120))
        assertEquals("1小时1分钟", SleepTimer.presetLabel(61))
    }

    // ---- AbRepeat ----
    @Test fun abRepeat_exactMinSegmentAndFailedSetBKeepsOld() {
        val ab = AbRepeat()
        ab.setA(-5_000)
        assertEquals(0L, ab.pointAMs)          // 负数 A 点钳制到 0
        assertFalse(ab.setB(499))              // 间隔 < 500ms 拒绝
        assertTrue(ab.setB(500))               // 恰好 500ms 接受
        assertFalse(ab.setB(300))              // 失败的 setB 不覆盖已有 B
        assertEquals(500L, ab.pointBMs)
        assertEquals(0L, ab.onPosition(999_999)) // 远越过 B 仍跳回 A
        ab.setA(100)                           // A 前移但仍 < B，保留 B
        assertTrue(ab.isActive)
        assertEquals(100L, ab.onPosition(500))
        ab.clear()
        assertNull(ab.onPosition(500))
        assertFalse(ab.hasB)
    }

    // ---- PlaybackHistory ----
    @Test fun history_blankUriNegativeAndFinishedBoundary() {
        val h = PlaybackHistory()
        h.record("", "空", 1_000, 60_000, 1000)
        h.record("   ", "空", 1_000, 60_000, 1000)
        assertEquals(0, h.size) // 空 uri 不记录
        h.record("a.mp4", "", -500, 60_000, 1000)
        assertEquals("a.mp4", h.find("a.mp4")!!.title) // 空标题回退 uri
        assertEquals(0L, h.find("a.mp4")!!.positionMs) // 负位置钳制
        h.record("b.mp4", "B", 57_000, 60_000, 2000)  // 恰好 95% 视为看完归零
        assertEquals(0L, h.find("b.mp4")!!.positionMs)
        h.record("c.mp4", "C", 56_999, 60_000, 3000)
        assertEquals(56_999L, h.find("c.mp4")!!.positionMs)
        // progress/isFinished 边界
        assertEquals(0f, HistoryEntry("x", "X", 100, 0, 0).progress)
        assertFalse(HistoryEntry("x", "X", 100, 0, 0).isFinished)
        assertEquals(1f, HistoryEntry("x", "X", 999_999, 60_000, 0).progress)
        assertTrue(HistoryEntry("x", "X", 57_000, 60_000, 0).isFinished)
        h.remove("不存在.mp4") // 删不存在不崩
        assertEquals(3, h.size)
    }

    @Test fun history_deserializeDedupesCapsAndClamps() {
        // 同 uri 重复行保留最新（lastPlayedAt 最大）；超过上限裁剪最旧；负位置钳制
        val text = listOf(
            "a.mp4\tA新\t20000\t60000\t3000",
            "a.mp4\tA旧\t10000\t60000\t1000",
            "b.mp4\tB\t-500\t60000\t2000",
            "c.mp4\tC\t5000\t60000\t500",
            "坏行没有制表符",
            "d.mp4\tD\t不是数字\t60000\t4000"
        ).joinToString("\n")
        val h = PlaybackHistory.deserialize(text, maxEntries = 2)
        assertEquals(2, h.size)
        assertEquals(20_000L, h.find("a.mp4")!!.positionMs)
        assertEquals(0L, h.find("b.mp4")!!.positionMs)
        assertNull(h.find("c.mp4")) // 最旧被裁剪
        assertEquals(0, PlaybackHistory.deserialize("").size)
        assertEquals("", PlaybackHistory().serialize())
    }

    // ---- Bookmarks ----
    @Test fun bookmarks_exactDedupeBoundaryAndNavigateBoundaries() {
        val b = Bookmarks()
        b.add("a.mp4", 10_000, "一", 1000)
        b.add("a.mp4", 11_000, "二", 2000) // 恰好相隔 1000ms 不算重复
        assertEquals(2, b.list("a.mp4").size)
        b.add("a.mp4", 10_999, "", 3000)   // 与 11000 相差 1ms 重复，空备注保留原备注
        assertEquals(2, b.list("a.mp4").size)
        assertEquals("二", b.list("a.mp4").last().label)
        // next/previous 的 500ms 容差边界：恰好 +500 不算下一个
        assertNull(b.next("a.mp4", 10_500))
        assertEquals(11_000L, b.next("a.mp4", 10_499)!!.positionMs)
        assertNull(b.previous("a.mp4", 10_500))
        assertEquals(10_000L, b.previous("a.mp4", 10_501)!!.positionMs)
        assertEquals(2, b.totalCount)
        b.remove("a.mp4", 123_456) // 删不存在位置不崩
        assertEquals(2, b.totalCount)
        assertTrue(b.list("unknown.mp4").isEmpty())
    }

    @Test fun bookmarks_serializeEscapesRoundTripAndCorrupt() {
        val b = Bookmarks()
        b.add("file:///a\tb.mp4", 5_000, "备注\\带\n换行", 777)
        b.add("file:///a\tb.mp4", -100, "负位置钳制到0", 888)
        val restored = Bookmarks.deserialize(b.serialize())
        val list = restored.list("file:///a\tb.mp4")
        assertEquals(2, list.size)
        assertEquals(0L, list.first().positionMs)
        assertEquals("备注\\带\n换行", list.last().label)
        assertEquals(777L, list.last().createdAtMs)
        // 损坏行跳过、负位置钳制
        val corrupt = Bookmarks.deserialize("x.mp4\t-50\t\t100\n坏行\ny.mp4\tabc\t\t100")
        assertEquals(1, corrupt.totalCount)
        assertEquals(0L, corrupt.list("x.mp4").first().positionMs)
        assertEquals(0, Bookmarks.deserialize("").totalCount)
    }

    // ---- SubtitleSettings ----
    @Test fun subtitleSettings_deserializeGarbageAndDelayEdges() {
        assertEquals(SubtitleSettings(), SubtitleSettings.deserialize(""))
        assertEquals(SubtitleSettings(), SubtitleSettings.deserialize("garbage;;=x;scale=abc"))
        val partial = SubtitleSettings.deserialize("delay=999999;second=;edge=0")
        assertEquals(10_000L, partial.delayMs)      // 反序列化也钳制
        assertNull(partial.secondaryLanguage)       // 空第二语言 = 关闭
        assertFalse(partial.edgeEnabled)
        assertEquals(1.0f, partial.textScale)       // 缺失字段用默认
        // 延迟步进与文案边界
        assertEquals(-500L, SubtitleSettings().adjustDelay(-550).delayMs)
        assertEquals(10_000L, SubtitleSettings(delayMs = 9_900).adjustDelay(500).delayMs)
        assertEquals(-10_000L, SubtitleSettings(delayMs = -9_900).adjustDelay(-500).delayMs)
        assertEquals("0s", SubtitleSettings().delayLabel())
        assertEquals("-0.5s", SubtitleSettings(delayMs = -500).delayLabel())
        assertEquals("+10.0s", SubtitleSettings(delayMs = 10_000).delayLabel())
        // 序列化往返保留颜色/描边/边距
        val s = SubtitleSettings(textColor = 0xFFFFFF00.toInt(), edgeEnabled = false,
            bottomMarginFraction = 0.2f, secondaryLanguage = "ja")
        assertEquals(s, SubtitleSettings.deserialize(s.serialize()))
    }

    // ---- GestureMapper ----
    @Test fun gesture_classifyBoundaries() {
        // 恰好等于死区不算 NONE；横纵相等走纵向分支；正中心归音量区
        assertEquals(GestureMapper.Zone.SEEK,
            GestureMapper.classify(100f, 1000f, 24f, 0f))
        assertEquals(GestureMapper.Zone.BRIGHTNESS,
            GestureMapper.classify(100f, 1000f, 100f, 100f))
        assertEquals(GestureMapper.Zone.VOLUME,
            GestureMapper.classify(500f, 1000f, 0f, -100f))
        assertEquals(GestureMapper.Zone.NONE,
            GestureMapper.classify(100f, 0f, 500f, 500f)) // 屏宽非法
        // 双击分区边界：恰好 1/3 与 2/3 归中间
        assertEquals(GestureMapper.DoubleTapAction.TOGGLE_PLAY,
            GestureMapper.doubleTapAction(1000f / 3f, 1000f))
        assertEquals(GestureMapper.DoubleTapAction.TOGGLE_PLAY,
            GestureMapper.doubleTapAction(2000f / 3f, 1000f))
        assertEquals(GestureMapper.DoubleTapAction.TOGGLE_PLAY,
            GestureMapper.doubleTapAction(100f, 0f))
    }

    @Test fun gesture_seekUnknownDurationSensitivityAndDeltaLabel() {
        // 时长未知只钳下限；左滑越过开头钳到 0
        assertEquals(0L, GestureMapper.seekPosition(10_000, -1000f, 1000f, 0))
        assertEquals(190_000L, GestureMapper.seekPosition(100_000, 1000f, 1000f, -1))
        assertEquals(30_000L, GestureMapper.seekPosition(30_000, 500f, 0f, 600_000))
        // 灵敏度放大/缩小
        assertEquals(1.0f, GestureMapper.verticalValue(0.5f, -250f, 1000f, sensitivity = 2.0f))
        assertEquals(0.75f, GestureMapper.verticalValue(0.5f, -500f, 1000f, sensitivity = 0.5f))
        assertEquals(0.5f, GestureMapper.verticalValue(0.5f, -500f, 0f)) // 屏高非法原样钳制
        assertEquals("+00:00", GestureMapper.seekDeltaLabel(0))
        assertEquals("-00:00", GestureMapper.seekDeltaLabel(-999))
        assertEquals("+1:30:00", GestureMapper.seekDeltaLabel(5_400_000)) // 超 1 小时带小时位
        assertEquals("-1:00:00", GestureMapper.seekDeltaLabel(-3_600_000))
    }

    // ---- MediaLibrary ----
    @Test fun mediaLibrary_extensionAndDisplayNameEdges() {
        assertEquals("", MediaLibrary.extensionOf("movie"))
        assertEquals("", MediaLibrary.extensionOf("movie."))
        assertEquals("mkv", MediaLibrary.extensionOf("a.b.MKV"))
        assertFalse(MediaLibrary.isVideo("movie"))
        assertFalse(MediaLibrary.isVideo("movie.mp4.bak"))
        assertTrue(MediaLibrary.isAudio("song.FLAC"))
        assertTrue(MediaLibrary.isSubtitle("sub.ass"))
        assertEquals("archive.tar", MediaLibrary.displayName("archive.tar.mkv"))
        assertEquals("movie", MediaLibrary.displayName("movie"))
        assertEquals(".mkv", MediaLibrary.displayName(".mkv"))
    }

    @Test fun mediaLibrary_formatBoundaries() {
        assertEquals("--:--", MediaLibrary.formatDuration(0))
        assertEquals("--:--", MediaLibrary.formatDuration(-5_000))
        assertEquals("0:00", MediaLibrary.formatDuration(999))
        assertEquals("0:59", MediaLibrary.formatDuration(59_999))
        assertEquals("59:59", MediaLibrary.formatDuration(3_599_000))
        assertEquals("1:00:00", MediaLibrary.formatDuration(3_600_000))
        assertEquals("0 B", MediaLibrary.formatSize(-1))
        assertEquals("0 B", MediaLibrary.formatSize(0))
        assertEquals("1023 B", MediaLibrary.formatSize(1023))
        assertEquals("1.0 KB", MediaLibrary.formatSize(1024))
        assertEquals("1.0 MB", MediaLibrary.formatSize(1024L * 1024))
        assertEquals("1.0 TB", MediaLibrary.formatSize(1024L * 1024 * 1024 * 1024))
        assertEquals("1024.0 TB", MediaLibrary.formatSize(1024L * 1024 * 1024 * 1024 * 1024))
    }

    @Test fun mediaLibrary_subtitleMatchNoFalsePrefix() {
        // movie2.srt 不是 movie.mkv 的字幕，不能前缀误匹配
        assertNull(MediaLibrary.findMatchingSubtitle("movie.mkv", listOf("movie2.srt")))
        assertNull(MediaLibrary.findMatchingSubtitle("movie.mkv", listOf("movie.txt")))
        assertNull(MediaLibrary.findMatchingSubtitle("movie.mkv", emptyList()))
        assertEquals("MOVIE.SRT",
            MediaLibrary.findMatchingSubtitle("movie.mkv", listOf("MOVIE.SRT")))
        assertEquals("movie.eng.ass",
            MediaLibrary.findMatchingSubtitle("movie.mkv", listOf("movie2.srt", "movie.eng.ass")))
    }

    @Test fun mediaLibrary_sortAllOrdersSearchTrimAndGroup() {
        val items = listOf(
            MediaItem("1", "b.mkv", 100, 3000, 1000, "Zeta"),
            MediaItem("2", "A.mkv", 300, 1000, 3000, "alpha"),
            MediaItem("3", "c.mkv", 200, 2000, 2000, "alpha")
        )
        assertEquals(listOf("c.mkv", "b.mkv", "A.mkv"),
            MediaLibrary.sort(items, MediaLibrary.SortOrder.NAME_DESC).map { it.name })
        assertEquals(listOf("b.mkv", "c.mkv", "A.mkv"),
            MediaLibrary.sort(items, MediaLibrary.SortOrder.DATE_ASC).map { it.name })
        assertEquals(listOf("A.mkv", "c.mkv", "b.mkv"),
            MediaLibrary.sort(items, MediaLibrary.SortOrder.SIZE_DESC).map { it.name })
        assertEquals(listOf("b.mkv", "c.mkv", "A.mkv"),
            MediaLibrary.sort(items, MediaLibrary.SortOrder.DURATION_DESC).map { it.name })
        assertEquals(3, MediaLibrary.search(items, "  ").size)      // 纯空格 = 空查询
        assertEquals(1, MediaLibrary.search(items, " zeta ").size)  // 查询去空格匹配文件夹
        assertEquals(0, MediaLibrary.search(items, "不存在").size)
        val groups = MediaLibrary.groupByFolder(items)
        assertEquals(listOf("Zeta", "alpha"), groups.keys.toList()) // 文件夹名排序（大写在前）
        assertEquals(listOf("A.mkv", "c.mkv"), groups["alpha"]!!.map { it.name })
        assertTrue(MediaLibrary.groupByFolder(emptyList()).isEmpty())
    }

    // ---- StreamUrl ----
    @Test fun streamUrl_protocolsHostsAndNative() {
        val dav = StreamUrl.parse("davs://nas.local:5006/movie.mkv")
        assertEquals(StreamUrl.Protocol.WEBDAV, dav.protocol)
        assertEquals("nas.local", dav.host)
        assertFalse(StreamUrl.isMedia3Native(dav))
        assertEquals(StreamUrl.Protocol.FTP, StreamUrl.parse("ftp://ftp.example.com/a.mp4").protocol)
        val file = StreamUrl.parse("/sdcard/Movies/a.mkv")
        assertTrue(file.isValid)
        assertEquals(StreamUrl.Protocol.FILE, file.protocol)
        assertNull(file.host)
        assertEquals(StreamUrl.StreamType.PROGRESSIVE, file.type)
        assertTrue(StreamUrl.isMedia3Native(file))
        val v6 = StreamUrl.parse("http://[::1]:8080/live.m3u8")
        assertEquals("[::1]", v6.host)
        val upper = StreamUrl.parse("HTTPS://EXAMPLE.COM/MOVIE.MP4")
        assertTrue(upper.isValid)
        assertEquals(StreamUrl.StreamType.PROGRESSIVE, upper.type)
        assertEquals(StreamUrl.StreamType.LIVE_UNKNOWN,
            StreamUrl.parse("rtmp://live.example.com/app/stream").type)
        assertFalse(StreamUrl.isMedia3Native(StreamUrl.parse("rtmp://live.example.com/app")))
        assertFalse(StreamUrl.parse("http://:8080/a.mp4").isValid) // 缺主机名
        assertFalse(StreamUrl.parse("magnet:?xt=urn:btih:abc").isValid)
    }

    @Test fun streamUrl_queryDoesNotFakeTypeAndSpaces() {
        // query 里带 .m3u8 不能把 mp4 误判为 HLS；反之真 HLS 带 token 仍识别
        assertEquals(StreamUrl.StreamType.PROGRESSIVE,
            StreamUrl.parse("https://cdn.example.com/movie.mp4?next=live.m3u8").type)
        assertEquals(StreamUrl.StreamType.HLS,
            StreamUrl.parse("https://cdn.example.com/live.m3u8?token=abc").type)
        assertEquals(StreamUrl.StreamType.UNKNOWN,
            StreamUrl.parse("https://example.com/watch?v=123").type)
        assertFalse(StreamUrl.parse("https://example.com/my movie.mp4").isValid)
        assertTrue(StreamUrl.parse("  https://example.com/a.mp4  ").isValid) // 首尾空格修剪
    }

    // ---- DecoderPolicy ----
    @Test fun decoderPolicy_fallbackChainOrderAll() {
        assertEquals(
            listOf(DecoderPolicy.Decoder.MEDIA3, DecoderPolicy.Decoder.IJK, DecoderPolicy.Decoder.SYSTEM),
            DecoderPolicy.fallbackChain(DecoderPolicy.Decoder.MEDIA3))
        assertEquals(
            listOf(DecoderPolicy.Decoder.IJK, DecoderPolicy.Decoder.MEDIA3, DecoderPolicy.Decoder.SYSTEM),
            DecoderPolicy.fallbackChain(DecoderPolicy.Decoder.IJK))
        assertEquals(
            listOf(DecoderPolicy.Decoder.SYSTEM, DecoderPolicy.Decoder.MEDIA3, DecoderPolicy.Decoder.IJK),
            DecoderPolicy.fallbackChain(DecoderPolicy.Decoder.SYSTEM))
        assertEquals("Media3 硬解", DecoderPolicy.label(DecoderPolicy.Decoder.MEDIA3))
    }

    @Test fun decoderPolicy_failureKindsAndSchemePriority() {
        // 协议优先于扩展名：rtmp 拉流走 IJK，哪怕路径带 .m3u8
        assertEquals(DecoderPolicy.Decoder.IJK,
            DecoderPolicy.preferredFor("rtmp://live.example.com/app/stream.m3u8"))
        assertEquals(DecoderPolicy.Decoder.MEDIA3,
            DecoderPolicy.preferredFor("rtsp://cam.local/movie.rmvb"))
        assertEquals(DecoderPolicy.Decoder.IJK,
            DecoderPolicy.preferredFor("https://x.com/MOVIE.RMVB?token=1"))
        assertEquals(DecoderPolicy.Decoder.MEDIA3,
            DecoderPolicy.preferredFor("https://x.com/movie.mp4?file=a.rmvb"))
        // 各失败类型：源错误不换、初始化失败/未知换下一个、已试集合跳过
        assertNull(DecoderPolicy.nextOnFailure(DecoderPolicy.Decoder.MEDIA3,
            DecoderPolicy.FailureKind.SOURCE_ERROR, setOf(DecoderPolicy.Decoder.MEDIA3)))
        assertEquals(DecoderPolicy.Decoder.IJK, DecoderPolicy.nextOnFailure(
            DecoderPolicy.Decoder.MEDIA3, DecoderPolicy.FailureKind.DECODER_INIT,
            setOf(DecoderPolicy.Decoder.MEDIA3)))
        assertEquals(DecoderPolicy.Decoder.SYSTEM, DecoderPolicy.nextOnFailure(
            DecoderPolicy.Decoder.MEDIA3, DecoderPolicy.FailureKind.UNKNOWN,
            setOf(DecoderPolicy.Decoder.MEDIA3, DecoderPolicy.Decoder.IJK)))
        // tried 为空也不回退到当前解码器自身
        assertEquals(DecoderPolicy.Decoder.IJK, DecoderPolicy.nextOnFailure(
            DecoderPolicy.Decoder.MEDIA3, DecoderPolicy.FailureKind.UNKNOWN, emptySet()))
    }

    // ---- TimeJump ----
    @Test fun timeJump_invalidAndOverflow() {
        assertNull(TimeJump.parse("1:2:3:4"))
        assertNull(TimeJump.parse("-90"))
        assertNull(TimeJump.parse("1:-30"))
        assertNull(TimeJump.parse("90:00"))      // MM:SS 的分钟位 >=60 拒绝
        assertNull(TimeJump.parse("30m1h"))      // 单位顺序错误
        assertNull(TimeJump.parse("1.5m"))       // 不支持小数单位
        assertNull(TimeJump.parse("999999999999999999h")) // 溢出拒绝而非回绕成负数
        assertNull(TimeJump.parse("999999999999999999:00:00"))
        assertNull(TimeJump.parse("9999999999999999999"))
        assertEquals(0L, TimeJump.parse("0"))
        assertEquals(0L, TimeJump.parse("0:00"))
        assertEquals(3_615_000L, TimeJump.parse("1H0M15S")) // 大写单位
        assertEquals(90_000L, TimeJump.parse(" 90s "))      // 首尾空格
    }

    @Test fun timeJump_percentBoundariesAndClamp() {
        assertEquals(0L, TimeJump.parse("0%", 60_000))
        assertEquals(60_000L, TimeJump.parse("100%", 60_000))
        assertEquals(15_000L, TimeJump.parse("25%", 60_000))
        assertNull(TimeJump.parse("100.1%", 60_000))
        assertNull(TimeJump.parse("-10%", 60_000))
        assertNull(TimeJump.parse("50%"))        // 无时长不能算百分比
        assertNull(TimeJump.parse("abc%"))
        assertEquals(7_200_000L, TimeJump.parseClamped("2:00:00", 0)) // 时长未知只钳下限
        assertNull(TimeJump.parseClamped("150%", 60_000)) // 百分比越界直接拒绝
    }

    // ---- PlaybackFeatures 协调器时序 ----
    @Test fun coordinator_switchFlushesPreviousAndClearsAb() {
        val f = PlaybackFeatures(onPauseRequested = {}, onSeekRequested = {})
        f.onPlayStarted("a.mp4", "A")
        f.onProgress(120_000, 600_000, nowMs = 1000)
        f.abRepeat.setA(10_000); f.abRepeat.setB(20_000)
        assertEquals(0L, f.onPlayStarted("b.mp4", "B")) // 切片：上一条进度落盘
        assertEquals(120_000L, f.history.find("a.mp4")!!.positionMs)
        assertFalse(f.abRepeat.isActive)                // 切片清除 A-B 段
        // 切回 A 应从落盘位置续播
        f.onProgress(30_000, 600_000, nowMs = 2000)
        assertEquals(120_000L, f.onPlayStarted("a.mp4", "A"))
    }

    @Test fun coordinator_sleepExpiryOnceAndAbSameTick() {
        var pauses = 0
        var seekTo = -1L
        val f = PlaybackFeatures(onPauseRequested = { pauses++ },
            onSeekRequested = { seekTo = it })
        f.onPlayStarted("a.mp4", "A")
        f.abRepeat.setA(10_000); f.abRepeat.setB(20_000)
        f.sleepTimer.start(nowMs = 0, minutes = 1)
        // 同一 tick 内 A-B 到点 + 睡眠到期：先跳回 A 再暂停，且暂停只触发一次
        f.onProgress(20_000, 600_000, nowMs = 60_000)
        assertEquals(10_000L, seekTo)
        assertEquals(1, pauses)
        f.onProgress(20_000, 600_000, nowMs = 61_000)
        assertEquals(1, pauses)
        assertFalse(f.sleepTimer.isActive)
        // 时长未知时停止不写历史
        val g = PlaybackFeatures(onPauseRequested = {}, onSeekRequested = {})
        g.onPlayStarted("live", "直播")
        g.onProgress(50_000, 0, nowMs = 1000)
        g.onPlaybackStopped(nowMs = 2000)
        assertEquals(0, g.history.size)
    }
}
