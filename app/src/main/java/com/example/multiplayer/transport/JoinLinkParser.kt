package com.example.multiplayer.transport

/**
 * Pure-JVM builder & parser for offline join deep links:
 *  - Compact (preferred): boardnest://join?c=<8CharSecretCode>&g=<gameId>&r=<4DigitRoom>
 *  - Legacy (supported):  boardnest://join?ip=<ipv4>&port=<port>&room=<4digit>&game=<gameId>
 *  - IP-only (supported): boardnest://join?ip=<ipv4>&room=<4digit>&game=<gameId> (uses fixed port 47821)
 */
data class JoinLinkData(
    val ip: String,
    val port: Int = DiscoveryCodec.FIXED_GAME_PORT,
    val roomCode: String,
    val gameId: String,
    val secretCode: String? = null
)

object JoinLinkParser {
    const val SCHEME = "boardnest"
    const val HOST = "join"

    /**
     * Builds the compact QR deep link:
     * boardnest://join?c=<8CharCode>&g=<gameId>&r=<4DigitRoom>
     */
    fun buildCompact(ip: String, roomCode: String, gameId: String): String? {
        val secret = JoinCodeCodec.encodeIp(ip) ?: return null
        val cleanRoom = DiscoveryCodec.sanitizeRoomCode(roomCode)
        val cleanGame = DiscoveryCodec.sanitizeGameId(gameId)
        return "$SCHEME://$HOST?c=$secret&g=$cleanGame&r=$cleanRoom"
    }

    /**
     * Legacy builder kept for compatibility; uses compact form when port is FIXED_GAME_PORT.
     */
    fun build(ip: String, port: Int = DiscoveryCodec.FIXED_GAME_PORT, roomCode: String, gameId: String): String? {
        val cleanIp = ip.trim()
        if (!isValidIpv4(cleanIp)) return null
        if (port !in 1..65535) return null
        val cleanRoom = DiscoveryCodec.sanitizeRoomCode(roomCode)
        val cleanGame = DiscoveryCodec.sanitizeGameId(gameId)
        return if (port == DiscoveryCodec.FIXED_GAME_PORT) {
            buildCompact(cleanIp, cleanRoom, cleanGame)
        } else {
            "$SCHEME://$HOST?ip=$cleanIp&port=$port&room=$cleanRoom&game=$cleanGame"
        }
    }

    fun parse(rawUri: String): JoinLinkData? {
        val trimmed = rawUri.trim()
        val prefix = "$SCHEME://$HOST?"
        if (!trimmed.startsWith(prefix, ignoreCase = true)) return null
        val query = trimmed.substring(prefix.length)
        if (query.isEmpty()) return null

        val params = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val k = pair.substring(0, eqIdx).lowercase()
                val v = pair.substring(eqIdx + 1)
                params[k] = decodeSimple(v)
            }
        }

        // 1) Compact format: c=<8CharCode>&g=<gameId>&r=<4DigitRoom>
        val compactCode = params["c"]?.trim()
        if (!compactCode.isNullOrEmpty()) {
            val decodedIp = JoinCodeCodec.decodeIp(compactCode) ?: return null
            val roomRaw = (params["r"] ?: params["room"])?.trim() ?: "0000"
            if (roomRaw.isEmpty() || !roomRaw.all { it.isLetterOrDigit() } || roomRaw.length > 8) return null
            val gameRaw = (params["g"] ?: params["game"])?.trim()
            val game = if (!gameRaw.isNullOrEmpty()) DiscoveryCodec.sanitizeGameId(gameRaw) else "LUDO"
            return JoinLinkData(
                ip = decodedIp,
                port = DiscoveryCodec.FIXED_GAME_PORT,
                roomCode = roomRaw.uppercase(),
                gameId = game,
                secretCode = JoinCodeCodec.formatCode(compactCode)
            )
        }

        // 2) Legacy / IP-only format: ip=<ipv4>[&port=<port>]&room=<4digit>&game=<gameId>
        val ip = params["ip"]?.trim() ?: return null
        if (!isValidIpv4(ip)) return null

        val portParam = params["port"]?.trim()
        val port = if (portParam.isNullOrEmpty()) {
            DiscoveryCodec.FIXED_GAME_PORT
        } else {
            val parsedPort = portParam.toIntOrNull() ?: return null
            if (parsedPort !in 1..65535) return null
            parsedPort
        }

        val roomRaw = (params["room"] ?: params["r"])?.trim() ?: return null
        if (roomRaw.isEmpty() || !roomRaw.all { it.isLetterOrDigit() } || roomRaw.length > 8) return null
        val room = roomRaw.uppercase()

        val game = (params["game"] ?: params["g"])?.trim()?.let { DiscoveryCodec.sanitizeGameId(it) } ?: "LUDO"
        if (game.isEmpty()) return null

        return JoinLinkData(
            ip = ip,
            port = port,
            roomCode = room,
            gameId = game,
            secretCode = JoinCodeCodec.encodeIp(ip)?.let { JoinCodeCodec.formatCode(it) }
        )
    }

    fun isValidIpv4(ip: String): Boolean {
        val trimmed = ip.trim()
        val octets = trimmed.split(".")
        if (octets.size != 4) return false
        for (part in octets) {
            if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return false
            if (part.length > 1 && part.startsWith("0")) return false
            val num = part.toIntOrNull() ?: return false
            if (num !in 0..255) return false
        }
        return true
    }

    private fun decodeSimple(value: String): String {
        return value
            .replace("%2E", ".", ignoreCase = true)
            .replace("%20", " ")
            .replace("%5F", "_", ignoreCase = true)
    }
}
