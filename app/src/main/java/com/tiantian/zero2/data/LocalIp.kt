package com.tiantian.zero2.data

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * debug 包左下角 DEBUG 行显示的本机局域网地址。
 *
 * 纯读取网卡枚举，不发任何网络包；选中规则抽成 [pickLanIpv4] 方便单测钉住：
 * Wi-Fi / 以太网优先，蜂窝与隧道垫底，站点本地（192.168 / 10 / 172.16）再加一档。
 * 同一台设备同时有 wlan0 的 192.168.x 和 rmnet 的 10.x 时，选前者 —— 局域网里
 * 连 adb 或调试用的就是它。
 */
internal fun currentLanIpv4(): String? {
    val candidates = try {
        NetworkInterface.getNetworkInterfaces()
            ?.toList()
            ?.flatMap { iface ->
                val up = try {
                    iface.isUp
                } catch (e: Exception) {
                    false
                }
                if (!up) return@flatMap emptyList()
                val name = iface.name.orEmpty()
                val addresses = try {
                    iface.inetAddresses.toList()
                } catch (e: Exception) {
                    emptyList()
                }
                addresses.map { IpCandidate(name, it) }
            }
            .orEmpty()
    } catch (e: Exception) {
        emptyList()
    }
    return pickLanIpv4(candidates)
}

/** 一张网卡上的一个地址。只带选取需要的字段，单测构造起来不用真的开网卡 */
internal data class IpCandidate(val interfaceName: String, val address: InetAddress)

/** 物理/局域侧网卡前缀：Wi-Fi、以太网、热点、USB 共享 */
private val LAN_PREFIXES = listOf("wlan", "wifi", "eth", "en", "wlp", "ap", "br", "rndis", "swlan")

/** 蜂窝、VPN、容器等虚拟网卡：不是局域网调试用的地址，除非只剩它们 */
private val VIRTUAL_PREFIXES = listOf("rmnet", "ccmni", "pdp", "tun", "tap", "ppp", "docker", "v4-")

internal fun pickLanIpv4(candidates: List<IpCandidate>): String? {
    val usable = candidates.mapNotNull { candidate ->
        val address = candidate.address
        if (address !is Inet4Address) return@mapNotNull null
        if (address.isLoopbackAddress || address.isLinkLocalAddress || address.isAnyLocalAddress || address.isMulticastAddress) {
            return@mapNotNull null
        }
        val host = address.hostAddress ?: return@mapNotNull null
        val name = candidate.interfaceName.lowercase()
        val base = when {
            VIRTUAL_PREFIXES.any { name.startsWith(it) } -> -1
            LAN_PREFIXES.any { name.startsWith(it) } -> 3
            else -> 1
        }
        // 站点本地（192.168/10/172.16-31）才是家里/办公室能互通的地址
        val score = base + if (address.isSiteLocalAddress) 2 else 0
        Triple(score, name, host)
    }
    // 同分时按地址、网卡名排，避免枚举顺序不同导致显示跳来跳去
    return usable.maxWithOrNull(
        compareBy<Triple<Int, String, String>> { it.first }.thenBy { it.third }.thenBy { it.second },
    )?.third
}
