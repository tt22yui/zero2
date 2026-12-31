package com.tiantian.zero2

import androidx.compose.ui.graphics.Color
import com.tiantian.zero2.ui.Tokens
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 底部落款文案：
 * - 右下版本行正式 / 测试包一致，不再挂 debug 后缀，测试包只靠左下 DEBUG 行区分；
 * - 左下 DEBUG 行固定 `DEBUG 模式 IP：x.x.x.x`，两段颜色分开。
 */
class VersionLineTest {

    @Test
    fun version_line_has_no_debug_suffix() {
        assertEquals(
            "零桌面·zero2 by tiantian v0.1.9",
            versionLine("0.1.9"),
        )
    }

    @Test
    fun empty_version_falls_back_to_bare_prefix() {
        assertEquals(
            "零桌面·zero2 by tiantian v",
            versionLine(""),
        )
    }

    @Test
    fun debug_ip_line_shows_full_address() {
        assertEquals(
            "DEBUG 模式 IP：192.168.31.129",
            debugIpText("192.168.31.129").text,
        )
    }

    @Test
    fun debug_ip_line_falls_back_when_offline() {
        assertEquals("DEBUG 模式 IP：未连接", debugIpText(null).text)
    }

    @Test
    fun debug_ip_line_colors_accent_and_ip_separately() {
        val text = debugIpText("192.168.31.129")
        val spans = text.spanStyles
        assertEquals(2, spans.size)
        assertEquals(0, spans[0].start)
        assertEquals("DEBUG 模式".length, spans[0].end)
        assertEquals(Tokens.FOCUS_CYAN, spans[0].item.color)
        assertEquals("DEBUG 模式".length, spans[1].start)
        assertEquals(text.text.length, spans[1].end)
        assertEquals(Color.White.copy(alpha = Tokens.DEBUG_IP_ALPHA), spans[1].item.color)
        // 两段之间只有一个半角空格
        assertEquals(' ', text.text["DEBUG 模式".length])
    }
}
