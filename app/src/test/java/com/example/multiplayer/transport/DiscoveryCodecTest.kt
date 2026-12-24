package com.example.multiplayer.transport

import com.example.multiplayer.protocol.TransportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryCodecTest {

    @Test
    fun encodeEndpointName_isCanonicalAndWithin40AsciiBytes() {
        val encoded = DiscoveryCodec.encodeEndpointName(
            gameId = "SHOLO_GUTI",
            roomCode = "4829",
            hostName = "Ahammed|Ullah🔥NasimLongName",
        )
        assertTrue(encoded.startsWith("BN|SHOLO_GUTI|4829|"))
        val bytes = encoded.toByteArray(Charsets.US_ASCII)
        assertTrue("Expected <= 40 bytes, got ${bytes.size}: $encoded", bytes.size <= 40)
        assertFalse(encoded.drop(3).count { it == '|' } > 2)
    }

    @Test
    fun decodeEndpointName_roundTripsCanonicalFormat() {
        val encoded = DiscoveryCodec.encodeEndpointName("LUDO", "9042", "Player One")
        val room = DiscoveryCodec.decodeEndpointName(
            endpointId = "ep_1",
            rawName = encoded,
            transportType = TransportType.WIFI_STAR,
            expectedGameId = "LUDO",
        )
        assertNotNull(room)
        assertEquals("LUDO", room!!.gameId)
        assertEquals("9042", room.roomCode)
        assertEquals("Player One", room.hostName)
        assertFalse(room.isWrongGame)
        assertEquals(4, room.maxPlayers)
    }

    @Test
    fun decodeEndpointName_flagsWrongGameInsteadOfDropping() {
        val encoded = DiscoveryCodec.encodeEndpointName("CARROM", "7711", "Tariq")
        val room = DiscoveryCodec.decodeEndpointName(
            endpointId = "ep_2",
            rawName = encoded,
            transportType = TransportType.BLUETOOTH_P2P,
            expectedGameId = "LUDO",
        )
        assertNotNull(room)
        assertEquals("CARROM", room!!.gameId)
        assertTrue(room.isWrongGame)
        assertEquals(2, room.maxPlayers)
    }

    @Test
    fun decodeEndpointName_supportsLegacyBN1Format() {
        val legacy = "BN1|5532|DOTS_AND_BOXES|3|2|1|Sadia"
        val room = DiscoveryCodec.decodeEndpointName(
            endpointId = "ep_leg",
            rawName = legacy,
            transportType = TransportType.WIFI_STAR,
            expectedGameId = "DOTS_AND_BOXES",
        )
        assertNotNull(room)
        assertEquals("5532", room!!.roomCode)
        assertEquals("DOTS_AND_BOXES", room.gameId)
        assertEquals(3, room.maxPlayers)
        assertEquals(2, room.hostAvatarStyle)
        assertEquals(1, room.hostColorIndex)
        assertEquals("Sadia", room.hostName)
        assertFalse(room.isWrongGame)
    }

    @Test
    fun decodeEndpointName_rejectsUnrelatedPayloads() {
        assertNull(DiscoveryCodec.decodeEndpointName("ep_x", "JBL Flip 6", TransportType.BLUETOOTH_P2P))
        assertNull(DiscoveryCodec.decodeEndpointName("ep_y", "BN|ONLY_TWO", TransportType.WIFI_STAR))
    }

    @Test
    fun udpBeacon_roundTripsWithSenderIpAndPort() {
        val payload = DiscoveryCodec.encodeUdpBeacon("CHESS", "1234", 49123, "Rafi")
        assertEquals("BN|CHESS|1234|49123|Rafi", payload)

        val decoded = DiscoveryCodec.decodeUdpBeacon(
            endpointId = "lan_192.168.1.42_49123",
            rawPayload = payload,
            senderIp = "192.168.1.42",
            expectedGameId = "CHESS",
        )
        assertNotNull(decoded)
        assertEquals("192.168.1.42", decoded!!.hostIp)
        assertEquals(49123, decoded.hostPort)
        assertEquals("1234", decoded.roomCode)
        assertEquals("CHESS", decoded.gameId)
        assertEquals(2, decoded.maxPlayers)
        assertFalse(decoded.isWrongGame)
    }

    @Test
    fun isMatchingGame_isCaseInsensitiveAndTrimmed() {
        assertTrue(DiscoveryCodec.isMatchingGame("ludo", " LUDO "))
        assertFalse(DiscoveryCodec.isMatchingGame("CARROM", "SHOLO_GUTI"))
    }
}
