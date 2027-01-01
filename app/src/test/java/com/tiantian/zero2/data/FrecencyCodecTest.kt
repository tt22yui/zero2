package com.tiantian.zero2.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** frecency 记录的编解码：落盘再读回必须逐字段一致，坏行与旧版本头不能污染计数。 */
class FrecencyCodecTest {

    @Test
    fun round_trip_keeps_fields() {
        val records = listOf(
            FrecencyRecord("com.a", 3.5, 1_700_000_000_000L, 4),
            FrecencyRecord("zilizili.tv", 1.0, 0L, 1),
        )
        val decoded = FrecencyCodec.decode(FrecencyCodec.encode(records))
        assertEquals(2, decoded.size)
        assertEquals(FrecencyRecord("com.a", 3.5, 1_700_000_000_000L, 4), decoded[0])
        assertEquals(FrecencyRecord("zilizili.tv", 1.0, 0L, 1), decoded[1])
    }

    @Test
    fun empty_list_encodes_to_header_only() {
        val text = FrecencyCodec.encode(emptyList())
        assertEquals("v1\n", text)
        assertEquals(0, FrecencyCodec.decode(text).size)
    }

    @Test
    fun header_and_bad_lines_are_rejected() {
        assertEquals(0, FrecencyCodec.decode("").size)
        assertEquals(0, FrecencyCodec.decode("garbage\ncom.a|1.0|1|1").size)
        // 旧版本头不认
        assertEquals(0, FrecencyCodec.decode("v0\ncom.a|1.0|1|1").size)
        val ok = FrecencyCodec.decode(
            "v1\n" +
                "badline\n" +
                "com.x|2.0|100|3\n" +
                "com.nan|NaN|100|1\n" +
                "com.neg|-1.0|100|1\n" +
                "com.time|1.0|-5|1\n" +
                "com.zero|1.0|100|0\n" +
                "|1.0|100|1\n" +
                "com.few|1.0|100\n",
        )
        assertEquals(1, ok.size)
        assertEquals("com.x", ok[0].packageName)
        assertEquals(2.0, ok[0].score, 0.0)
        assertEquals(100L, ok[0].lastUsedMs)
        assertEquals(3, ok[0].launches)
    }
}
