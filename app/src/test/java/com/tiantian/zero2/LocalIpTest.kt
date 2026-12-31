package com.tiantian.zero2

import com.tiantian.zero2.data.IpCandidate
import com.tiantian.zero2.data.pickLanIpv4
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * DEBUG 行 IP 的选取规则：Wi-Fi / 以太网优先于蜂窝与隧道，站点本地地址再加一档。
 */
class LocalIpTest {

    private fun c(name: String, addr: String) = IpCandidate(name, InetAddress.getByName(addr))

    @Test
    fun prefers_wifi_private_address_over_cellular() {
        val picked = pickLanIpv4(
            listOf(
                c("rmnet_data0", "10.12.34.56"),
                c("wlan0", "192.168.31.129"),
            ),
        )
        assertEquals("192.168.31.129", picked)
    }

    @Test
    fun skips_loopback_and_link_local() {
        val picked = pickLanIpv4(
            listOf(
                c("lo", "127.0.0.1"),
                c("wlan0", "169.254.10.20"),
            ),
        )
        assertNull(picked)
    }

    @Test
    fun empty_list_returns_null() {
        assertNull(pickLanIpv4(emptyList()))
    }

    @Test
    fun prefers_ethernet_private_over_public_other_nic() {
        val picked = pickLanIpv4(
            listOf(
                c("zt0", "203.0.113.7"),
                c("eth0", "192.168.1.20"),
            ),
        )
        assertEquals("192.168.1.20", picked)
    }

    @Test
    fun tunnel_does_not_beat_wifi() {
        val picked = pickLanIpv4(
            listOf(
                c("tun0", "10.8.0.6"),
                c("wlan0", "192.168.31.129"),
            ),
        )
        assertEquals("192.168.31.129", picked)
    }
}
