package com.wangkm.xplayer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeatureLogic2Test {

    @Test fun bookmarks_addDedupeNavigateSerialize() {
        val b = Bookmarks()
        b.add("a.mp4", 60_000, "精彩", 1000)
        b.add("a.mp4", 60_400, "更新备注", 2000) // 1秒内视为重复
        b.add("a.mp4", 10_000)
        assertEquals(2, b.list("a.mp4").size)
        assertEquals(10_000L, b.list("a.mp4").first().positionMs)
        assertEquals("更新备注", b.list("a.mp4").last().label)
        assertEquals(60_000L, b.next("a.mp4", 30_000)!!.positionMs)
        assertEquals(10_000L, b.previous("a.mp4", 30_000)!!.positionMs)
        assertNull(b.next("a.mp4", 90_000))
        val restored = Bookmarks.deserialize(b.serialize())
        assertEquals(2, restored.list("a.mp4").size)
        b.remove("a.mp4", 10_000)
        assertEquals(1, b.list("a.mp4").size)
    }

    @Test fun decoderPolicy_preferredAndFallback() {
        assertEquals(DecoderPolicy.Decoder.MEDIA3,
            DecoderPolicy.preferredFor("https://x.com/live.m3u8"))
        assertEquals(DecoderPolicy.Decoder.IJK,
            DecoderPolicy.preferredFor("/sdcard/movie.rmvb"))
        assertEquals(DecoderPolicy.Decoder.IJK,
            DecoderPolicy.preferredFor("rtmp://x.com/live"))
        assertEquals(DecoderPolicy.Decoder.MEDIA3,
            DecoderPolicy.preferredFor("/sdcard/movie.mkv"))
        // 格式不支持 -> 降级到 IJK
        assertEquals(DecoderPolicy.Decoder.IJK, DecoderPolicy.nextOnFailure(
            DecoderPolicy.Decoder.MEDIA3,
            DecoderPolicy.FailureKind.UNSUPPORTED_FORMAT,
            setOf(DecoderPolicy.Decoder.MEDIA3)))
        // 网络错误不换解码器
        assertNull(DecoderPolicy.nextOnFailure(
            DecoderPolicy.Decoder.MEDIA3,
            DecoderPolicy.FailureKind.NETWORK,
            setOf(DecoderPolicy.Decoder.MEDIA3)))
        // 全部试过 -> null
        assertNull(DecoderPolicy.nextOnFailure(
            DecoderPolicy.Decoder.SYSTEM,
            DecoderPolicy.FailureKind.UNSUPPORTED_FORMAT,
            DecoderPolicy.Decoder.values().toSet()))
    }

    @Test fun timeJump_parse() {
        assertEquals(5_025_000L, TimeJump.parse("1:23:45"))
        assertEquals(1_425_000L, TimeJump.parse("23:45"))
        assertEquals(90_000L, TimeJump.parse("90"))
        assertEquals(90_000L, TimeJump.parse("90s"))
        assertEquals(5_400_000L, TimeJump.parse("1h30m"))
        assertEquals(1_800_000L, TimeJump.parse("50%", 3_600_000))
        assertNull(TimeJump.parse("abc"))
        assertNull(TimeJump.parse("1:99"))
        assertNull(TimeJump.parse(""))
        assertEquals(60_000L, TimeJump.parseClamped("2:00", 60_000))
    }

    @Test fun speed_boostAndPrevious() {
        assertEquals(2.0f, PlaybackSpeed.boosted(1.0f))
        assertEquals(4.0f, PlaybackSpeed.boosted(3.0f)) // 封顶
        assertEquals(0.75f, PlaybackSpeed.previous(1.0f))
        assertEquals(4.0f, PlaybackSpeed.previous(0.25f))
    }
}
