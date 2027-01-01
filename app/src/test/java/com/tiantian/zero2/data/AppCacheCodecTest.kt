package com.tiantian.zero2.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** 应用缓存索引的纯文本编解码：落盘再读回来必须逐字段一致，脏行不能拖垮整份索引。 */
class AppCacheCodecTest {

    private fun entry(
        pkg: String,
        label: String,
        accent: Int,
        updatedAt: Long,
        activity: String,
    ) = AppEntry(
        packageName = pkg,
        label = label,
        icon = null,
        accent = accent,
        launchIntent = null,
        activityName = activity,
        updatedAt = updatedAt,
    )

    @Test
    fun round_trip_keeps_fields_and_order() {
        val apps = listOf(
            entry("com.a", "计算器", 0xFF123456.toInt(), 123456789L, "com.a.Main"),
            entry("com.b", "B", 0xFF000000.toInt(), 0L, ""),
        )
        val decoded = AppCacheCodec.decode(AppCacheCodec.encode(apps))
        assertEquals(2, decoded.size)
        assertEquals("com.a", decoded[0].packageName)
        assertEquals("计算器", decoded[0].label)
        assertEquals(0xFF123456.toInt(), decoded[0].accent)
        assertEquals(123456789L, decoded[0].updatedAt)
        assertEquals("com.a.Main", decoded[0].activityName)
        assertEquals("com.b", decoded[1].packageName)
        assertEquals("", decoded[1].activityName)
    }

    @Test
    fun special_characters_in_label_survive() {
        val weird = "a\\b\tc\nd\re"
        val decoded = AppCacheCodec.decode(
            AppCacheCodec.encode(listOf(entry("com.w", weird, 7, 1L, "A"))),
        )
        assertEquals(1, decoded.size)
        assertEquals(weird, decoded[0].label)
    }

    @Test
    fun header_and_bad_lines_are_rejected() {
        assertEquals(0, AppCacheCodec.decode("").size)
        assertEquals(0, AppCacheCodec.decode("garbage\nfoo\t1\t2\t3\t4").size)
        val ok = AppCacheCodec.decode(
            "v2\n" +
                "badline\n" +
                "com.x\t5\t6\tAct\tX\n" +
                "\t1\t2\t3\t4\n" +
                "com.y\tNaN\t6\tAct\tY\n",
        )
        assertEquals(1, ok.size)
        assertEquals("com.x", ok[0].packageName)
        // 旧版 v1 缓存必须失效，好让 192px 图标按新分辨率重扫
        assertEquals(0, AppCacheCodec.decode("v1\ncom.x\t5\t6\tAct\tX\n").size)
    }

    @Test
    fun empty_list_encodes_to_header_only() {
        val text = AppCacheCodec.encode(emptyList())
        assertEquals("v2\n", text)
        assertEquals(0, AppCacheCodec.decode(text).size)
    }
}
