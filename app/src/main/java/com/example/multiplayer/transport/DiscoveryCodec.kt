package com.example.multiplayer.transport

import com.example.multiplayer.protocol.TransportType

/**
 * Pure-JVM codec for BoardNest discovery advertisements and LAN UDP beacons.
 * Canonical Nearby endpoint format: "BN|<GAME_ID>|<ROOM_CODE>|<SAFE_HOST_NAME>" (<= 40 ASCII bytes).
 * Canonical UDP beacon format:      "BN|<GAME_ID>|<ROOM_CODE>|<PORT>|<SAFE_HOST_NAME>"
 */
object DiscoveryCodec {
    const val PREFIX_CANONICAL = "BN"
    const val PREFIX_LEGACY = "BN1"
    const val MAX_ENDPOINT_BYTES = 40
    const val MAX_ROOM_CODE_LEN = 8
    const val FIXED_GAME_PORT = 47821
    const val DEFAULT_UDP_BEACON_PORT = 47822

    fun sanitizeAscii(raw: String, maxLen: Int): String {
        val sb = StringBuilder(minOf(raw.length, maxLen))
        for (ch in raw) {
            if (sb.length >= maxLen) break
            when {
                ch == '|' || ch == '\n' || ch == '\r' || ch == '\t' -> if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                ch.code in 0x20..0x7E -> sb.append(ch)
                else -> Unit // strip non-ASCII so BLE/Wi-Fi Direct endpoint names stay safe & compact
            }
        }
        return sb.toString().trim()
    }

    fun sanitizeRoomCode(raw: String): String {
        val digits = raw.filter { it.isLetterOrDigit() }.uppercase().take(MAX_ROOM_CODE_LEN)
        return digits.ifEmpty { "0000" }
    }

    fun sanitizeGameId(raw: String): String {
        return raw.uppercase().filter { it.isLetterOrDigit() || it == '_' }.take(18).ifEmpty { "LUDO" }
    }

    /**
     * Produces canonical ASCII string guaranteed to be <= 40 UTF-8 bytes:
     * "BN|<GAME_ID>|<ROOM_CODE>|<SAFE_HOST_NAME>"
     */
    fun encodeEndpointName(
        gameId: String,
        roomCode: String,
        hostName: String
    ): String {
        val safeGame = sanitizeGameId(gameId)
        val safeRoom = sanitizeRoomCode(roomCode)
        val header = "$PREFIX_CANONICAL|$safeGame|$safeRoom|"
        val remaining = (MAX_ENDPOINT_BYTES - header.length).coerceAtLeast(1)
        val safeHost = sanitizeAscii(hostName, minOf(16, remaining)).ifEmpty { "Host" }
        val result = header + safeHost
        return if (result.toByteArray(Charsets.US_ASCII).size <= MAX_ENDPOINT_BYTES) {
            result
        } else {
            result.take(MAX_ENDPOINT_BYTES)
        }
    }

    /**
     * Parses canonical "BN|<GAME_ID>|<ROOM_CODE>|<SAFE_HOST_NAME>" OR legacy
     * "BN1|<ROOM_CODE>|<GAME_ID>|<MAX>|<AVATAR>|<COLOR>|<HOST>".
     */
    fun decodeEndpointName(
        endpointId: String,
        rawName: String,
        transportType: TransportType,
        expectedGameId: String? = null
    ): DiscoveredRoom? {
        val trimmed = rawName.trim()
        val parts = trimmed.split("|")
        if (parts.isEmpty()) return null

        return when (parts[0]) {
            PREFIX_CANONICAL -> {
                if (parts.size < 4) return null
                // Distinguish UDP beacon (5 parts with numeric port) vs Nearby endpoint (4 parts)
                if (parts.size >= 5 && parts[3].toIntOrNull() in 1..65535) {
                    decodeUdpBeacon(endpointId, trimmed, null, transportType, expectedGameId)
                } else {
                    val gameId = sanitizeGameId(parts[1])
                    val roomCode = sanitizeRoomCode(parts[2])
                    val hostName = sanitizeAscii(parts.drop(3).joinToString(" "), 16).ifEmpty { "Host" }
                    val wrongGame = expectedGameId != null && !isMatchingGame(gameId, expectedGameId)
                    DiscoveredRoom(
                        endpointId = endpointId,
                        roomId = "room_$roomCode",
                        roomCode = roomCode,
                        hostName = hostName,
                        gameId = gameId,
                        transportType = transportType,
                        currentPlayers = 1,
                        maxPlayers = defaultMaxPlayers(gameId, transportType),
                        isWrongGame = wrongGame
                    )
                }
            }
            PREFIX_LEGACY -> {
                if (parts.size < 7) return null
                val roomCode = sanitizeRoomCode(parts[1])
                val gameId = sanitizeGameId(parts[2])
                val maxPlayers = parts[3].toIntOrNull()?.coerceIn(2, 4) ?: defaultMaxPlayers(gameId, transportType)
                val avatarStyle = parts[4].toIntOrNull()?.coerceIn(0, 7) ?: 0
                val colorIndex = parts[5].toIntOrNull()?.coerceIn(0, 3) ?: 0
                val hostName = sanitizeAscii(parts.drop(6).joinToString(" "), 16).ifEmpty { "Host" }
                val wrongGame = expectedGameId != null && !isMatchingGame(gameId, expectedGameId)
                DiscoveredRoom(
                    endpointId = endpointId,
                    roomId = "room_$roomCode",
                    roomCode = roomCode,
                    hostName = hostName,
                    gameId = gameId,
                    transportType = transportType,
                    currentPlayers = 1,
                    maxPlayers = maxPlayers,
                    hostAvatarStyle = avatarStyle,
                    hostColorIndex = colorIndex,
                    isWrongGame = wrongGame
                )
            }
            else -> null
        }
    }

    /**
     * Produces UDP discovery beacon payload:
     * "BN|<GAME_ID>|<ROOM_CODE>|<PORT>|<SAFE_HOST_NAME>"
     */
    fun encodeUdpBeacon(
        gameId: String,
        roomCode: String,
        port: Int,
        hostName: String
    ): String {
        val safeGame = sanitizeGameId(gameId)
        val safeRoom = sanitizeRoomCode(roomCode)
        val safePort = port.coerceIn(1, 65535)
        val safeHost = sanitizeAscii(hostName, 16).ifEmpty { "Host" }
        return "$PREFIX_CANONICAL|$safeGame|$safeRoom|$safePort|$safeHost"
    }

    fun decodeUdpBeacon(
        endpointId: String,
        rawPayload: String,
        senderIp: String?,
        transportType: TransportType = TransportType.LOCAL_LAN,
        expectedGameId: String? = null
    ): DiscoveredRoom? {
        val parts = rawPayload.trim().split("|")
        if (parts.size < 5 || parts[0] != PREFIX_CANONICAL) return null
        val gameId = sanitizeGameId(parts[1])
        val roomCode = sanitizeRoomCode(parts[2])
        val port = parts[3].toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        val hostName = sanitizeAscii(parts.drop(4).joinToString(" "), 16).ifEmpty { "Host" }
        val wrongGame = expectedGameId != null && !isMatchingGame(gameId, expectedGameId)
        return DiscoveredRoom(
            endpointId = endpointId,
            roomId = "room_$roomCode",
            roomCode = roomCode,
            hostName = hostName,
            gameId = gameId,
            transportType = transportType,
            currentPlayers = 1,
            maxPlayers = defaultMaxPlayers(gameId, transportType),
            isWrongGame = wrongGame,
            hostIp = senderIp,
            hostPort = port
        )
    }

    fun isMatchingGame(roomGameId: String, selectedGameId: String): Boolean {
        return roomGameId.trim().equals(selectedGameId.trim(), ignoreCase = true)
    }

    private fun defaultMaxPlayers(gameId: String, transportType: TransportType): Int = when {
        transportType == TransportType.BLUETOOTH_P2P -> 2
        gameId == "SHOLO_GUTI" || gameId == "CHESS" -> 2
        else -> 4
    }
}
