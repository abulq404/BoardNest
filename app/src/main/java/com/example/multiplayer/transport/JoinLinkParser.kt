package com.example.multiplayer.transport

/**
 * Pure-JVM builder & parser for offline join deep links:
 * boardnest://join?ip=<ipv4>&port=<port>&room=<4digit>&game=<gameId>
 */
data class JoinLinkData(
    val ip: String,
    val port: Int,
    val roomCode: String,
    val gameId: String
)

object JoinLinkParser {
    const val SCHEME = "boardnest"
    const val HOST = "join"

    fun build(ip: String, port: Int, roomCode: String, gameId: String): String? {
        val cleanIp = ip.trim()
        if (!isValidIpv4(cleanIp)) return null
        if (port !in 1..65535) return null
        val cleanRoom = DiscoveryCodec.sanitizeRoomCode(roomCode)
        val cleanGame = DiscoveryCodec.sanitizeGameId(gameId)
        return "$SCHEME://$HOST?ip=$cleanIp&port=$port&room=$cleanRoom&game=$cleanGame"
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

        val ip = params["ip"]?.trim() ?: return null
        if (!isValidIpv4(ip)) return null

        val port = params["port"]?.trim()?.toIntOrNull() ?: return null
        if (port !in 1..65535) return null

        val roomRaw = params["room"]?.trim() ?: return null
        if (roomRaw.isEmpty() || !roomRaw.all { it.isLetterOrDigit() } || roomRaw.length > 8) return null
        val room = roomRaw.uppercase()

        val game = params["game"]?.trim()?.let { DiscoveryCodec.sanitizeGameId(it) } ?: "LUDO"
        if (game.isEmpty()) return null

        return JoinLinkData(
            ip = ip,
            port = port,
            roomCode = room,
            gameId = game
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
