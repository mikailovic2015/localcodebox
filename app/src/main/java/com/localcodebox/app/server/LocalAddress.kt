package com.localcodebox.app.server

import java.net.Inet4Address
import java.net.NetworkInterface

object LocalAddress {
    private val preferred = listOf("wlan", "ap", "rndis", "eth")
    private val blocked = listOf("lo", "tun", "ppp", "rmnet", "ccmni", "wg", "tailscale", "zt", "utun", "docker", "veth", "virbr")
    fun choose(interfaces: List<Pair<String, List<String>>>): String? {
        val allowed = interfaces.filter { (name, _) -> preferred.any { prefix -> name.startsWith(prefix) } && blocked.none { prefix -> name.startsWith(prefix) } }
        return allowed.sortedBy { pair -> preferred.indexOfFirst { prefix -> pair.first.startsWith(prefix) } }.flatMap { it.second }.firstOrNull { ip ->
            runCatching { val address = java.net.InetAddress.getByName(ip); address is Inet4Address && !address.isLoopbackAddress && !address.isLinkLocalAddress && address.isSiteLocalAddress }.getOrDefault(false)
        }
    }
    fun current(): String? = runCatching {
        val all = NetworkInterface.getNetworkInterfaces().toList().map { n -> n.name to n.inetAddresses.toList().mapNotNull { (it as? Inet4Address)?.hostAddress } }
        choose(all)
    }.getOrNull()
}
