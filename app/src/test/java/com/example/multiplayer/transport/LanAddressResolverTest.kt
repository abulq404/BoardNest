package com.example.multiplayer.transport

import com.example.multiplayer.transport.LanAddressResolver.InterfaceCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanAddressResolverTest {

    @Test
    fun classifiesRfc1918PrivateAddressesOnly() {
        assertTrue(LanAddressResolver.isPrivateLanIpv4("192.168.0.104"))
        assertTrue(LanAddressResolver.isPrivateLanIpv4("192.168.43.1"))
        assertTrue(LanAddressResolver.isPrivateLanIpv4("10.0.0.5"))
        assertTrue(LanAddressResolver.isPrivateLanIpv4("172.16.0.1"))
        assertTrue(LanAddressResolver.isPrivateLanIpv4("172.31.255.254"))

        assertFalse(LanAddressResolver.isPrivateLanIpv4("127.0.0.1"))
        assertFalse(LanAddressResolver.isPrivateLanIpv4("172.15.0.1"))
        assertFalse(LanAddressResolver.isPrivateLanIpv4("172.32.0.1"))
        assertFalse(LanAddressResolver.isPrivateLanIpv4("8.8.8.8"))
        assertFalse(LanAddressResolver.isPrivateLanIpv4("100.64.0.1"))
        assertFalse(LanAddressResolver.isPrivateLanIpv4("not.an.ip"))
    }

    @Test
    fun excludesCellularVpnAndLoopbackInterfaces() {
        assertTrue(LanAddressResolver.isExcludedInterface("rmnet0"))
        assertTrue(LanAddressResolver.isExcludedInterface("rmnet_data1"))
        assertTrue(LanAddressResolver.isExcludedInterface("ccmni0"))
        assertTrue(LanAddressResolver.isExcludedInterface("tun0"))
        assertTrue(LanAddressResolver.isExcludedInterface("lo"))
        assertTrue(LanAddressResolver.isExcludedInterface("ppp0"))
        assertFalse(LanAddressResolver.isExcludedInterface("wlan0"))
        assertFalse(LanAddressResolver.isExcludedInterface("p2p-wlan0-0"))
        assertFalse(LanAddressResolver.isExcludedInterface("swlan0"))
    }

    @Test
    fun prefersActiveWifiLinkPropertiesOverFallbackInterfaces() {
        val chosen = LanAddressResolver.pickBestHostIpv4(
            listOf(
                InterfaceCandidate("eth0", "192.168.10.2", fromActiveWifiLink = false),
                InterfaceCandidate("p2p-wlan0-0", "192.168.49.1", fromActiveWifiLink = false),
                InterfaceCandidate("wlan0", "192.168.0.104", fromActiveWifiLink = true),
                InterfaceCandidate("rmnet_data0", "10.120.5.3", fromActiveWifiLink = false),
                InterfaceCandidate("tun0", "10.8.0.2", fromActiveWifiLink = false),
                InterfaceCandidate("lo", "127.0.0.1", fromActiveWifiLink = false, isLoopback = true),
            ),
        )
        assertEquals("192.168.0.104", chosen)
    }

    @Test
    fun ranksP2pAboveWlanAndApAboveEthernetInFallback() {
        val p2pWins = LanAddressResolver.pickBestHostIpv4(
            listOf(
                InterfaceCandidate("eth0", "192.168.1.9"),
                InterfaceCandidate("wlan0", "192.168.0.104"),
                InterfaceCandidate("p2p-wlan0-0", "192.168.49.1"),
            ),
        )
        assertEquals("192.168.49.1", p2pWins)

        val swlanWins = LanAddressResolver.pickBestHostIpv4(
            listOf(
                InterfaceCandidate("eth0", "192.168.1.9"),
                InterfaceCandidate("swlan0", "192.168.43.1"),
            ),
        )
        assertEquals("192.168.43.1", swlanWins)
    }

    @Test
    fun rejectsPublicCellularVpnAndDownInterfaces() {
        val chosen = LanAddressResolver.pickBestHostIpv4(
            listOf(
                InterfaceCandidate("rmnet0", "10.55.12.4"),
                InterfaceCandidate("tun0", "10.8.0.5"),
                InterfaceCandidate("wlan0", "203.0.113.10"),
                InterfaceCandidate("wlan1", "192.168.0.50", isUp = false),
                InterfaceCandidate("lo", "127.0.0.1", isLoopback = true),
            ),
        )
        assertNull(chosen)
    }

    @Test
    fun resolvesAdvertisedPortWithFallback() {
        assertEquals(47821, LanAddressResolver.resolveAdvertisedPort(47821, 47821))
        assertEquals(51234, LanAddressResolver.resolveAdvertisedPort(51234, 47821))
        assertEquals(47821, LanAddressResolver.resolveAdvertisedPort(0, 47821))
        assertEquals(47821, LanAddressResolver.resolveAdvertisedPort(-1, 47821))
        assertEquals(47821, LanAddressResolver.resolveAdvertisedPort(70000, 47821))
    }
}
