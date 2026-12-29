package com.example.multiplayer.transport

/**
 * Pure-JVM helper for classifying and ranking IPv4 addresses for offline LAN /
 * hotspot / Wi-Fi Direct TCP multiplayer connections.
 */
object LanAddressResolver {

    /**
     * Candidate network interface address extracted from `ConnectivityManager`
     * or `NetworkInterface` enumeration.
     */
    data class InterfaceCandidate(
        val interfaceName: String,
        val ipAddress: String,
        val fromActiveWifiLink: Boolean = false,
        val isLoopback: Boolean = false,
        val isUp: Boolean = true,
    )

    /**
     * Returns `true` when [ip] is an RFC 1918 private LAN IPv4 address
     * (`192.168.0.0/16`, `10.0.0.0/8`, or `172.16.0.0/12`).
     */
    fun isPrivateLanIpv4(ip: String): Boolean {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return false
        val octets = IntArray(4)
        for (i in 0..3) {
            val part = parts[i]
            if (part.isEmpty() || !part.all { it.isDigit() }) return false
            val value = part.toIntOrNull() ?: return false
            if (value !in 0..255) return false
            octets[i] = value
        }
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 192 && b == 168 -> true
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            else -> false
        }
    }

    /** Returns `true` for cellular, VPN, tunnel, or loopback interface names. */
    fun isExcludedInterface(interfaceName: String): Boolean {
        val name = interfaceName.lowercase().trim()
        return name.isEmpty() ||
            name == "lo" ||
            name.startsWith("rmnet") ||
            name.startsWith("ccmni") ||
            name.startsWith("wwan") ||
            name.startsWith("pdp") ||
            name.startsWith("tun") ||
            name.startsWith("tap") ||
            name.startsWith("ppp") ||
            name.startsWith("ipsec") ||
            name.startsWith("dummy")
    }

    /**
     * Lower rank = higher preference.
     * - `0`: Wi-Fi Direct group owner (`p2p*`)
     * - `1`: Active Wi-Fi / Hotspot / SoftAP (`wlan*`, `ap*`, `swlan*`, `softap*`)
     * - `2`: Wired Ethernet / USB tethering (`eth*`, `rndis*`)
     * - `3`: Any other valid non-excluded private LAN interface
     */
    fun interfacePriority(interfaceName: String): Int {
        val name = interfaceName.lowercase().trim()
        return when {
            name.contains("p2p") -> 0
            name.startsWith("wlan") ||
                name.startsWith("ap") ||
                name.startsWith("swlan") ||
                name.startsWith("softap") -> 1
            name.startsWith("eth") || name.startsWith("rndis") -> 2
            else -> 3
        }
    }

    /**
     * Picks the best local IPv4 address for advertising a Host room.
     *
     * Prefers active Wi-Fi `LinkProperties` addresses first (when valid and
     * private), then falls back to ranked non-cellular `NetworkInterface`
     * candidates. Never returns cellular, VPN, or loopback addresses.
     */
    fun pickBestHostIpv4(candidates: List<InterfaceCandidate>): String? {
        val valid = candidates.filter { candidate ->
            candidate.isUp &&
                !candidate.isLoopback &&
                !isExcludedInterface(candidate.interfaceName) &&
                isPrivateLanIpv4(candidate.ipAddress)
        }
        if (valid.isEmpty()) return null

        val fromWifiLink = valid
            .filter { it.fromActiveWifiLink }
            .minByOrNull { interfacePriority(it.interfaceName) }
        if (fromWifiLink != null) return fromWifiLink.ipAddress

        return valid
            .sortedWith(
                compareBy<InterfaceCandidate>(
                    { interfacePriority(it.interfaceName) },
                    { it.interfaceName.lowercase() },
                    { it.ipAddress },
                ),
            )
            .firstOrNull()
            ?.ipAddress
    }

    /**
     * Picks the advertised TCP port when valid (`1..65535`), falling back to [defaultPort].
     */
    fun resolveAdvertisedPort(actualPort: Int, defaultPort: Int): Int {
        return if (actualPort in 1..65535) actualPort else defaultPort
    }
}
