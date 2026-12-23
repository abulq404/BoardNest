package com.example.multiplayer

import com.example.multiplayer.protocol.IdempotencyCache
import com.example.multiplayer.protocol.MAX_AVATAR_BYTES
import com.example.multiplayer.protocol.MAX_PAYLOAD_BYTES
import com.example.multiplayer.protocol.MessageType
import com.example.multiplayer.protocol.MultiplayerEnvelope
import com.example.multiplayer.protocol.PROTOCOL_VERSION
import com.example.multiplayer.protocol.PeerProfileDto
import com.example.multiplayer.protocol.ProfileValidator
import com.example.multiplayer.protocol.ProtocolCodec
import com.example.multiplayer.protocol.TransportType
import com.example.multiplayer.transport.TransportLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {

    @Test
    fun roundTripEnvelopeEncodingAndDecoding() {
        val env = MultiplayerEnvelope(
            version = PROTOCOL_VERSION,
            roomId = "room_4821",
            seq = 7L,
            senderId = "peer_a",
            actionId = "act_1",
            timestampMs = 123456L,
            type = MessageType.PING,
            payloadJson = """{"nonce":"abc","sentAtMs":123456}"""
        )
        val encoded = ProtocolCodec.encode(env)
        assertNotNull(encoded)
        val decoded = ProtocolCodec.decode(encoded!!)
        assertTrue(decoded is ProtocolCodec.DecodeResult.Ok)
        val ok = decoded as ProtocolCodec.DecodeResult.Ok
        assertEquals(env.roomId, ok.envelope.roomId)
        assertEquals(env.seq, ok.envelope.seq)
        assertEquals(MessageType.PING, ok.envelope.type)
    }

    @Test
    fun rejectsOversizedMalformedUnknownTypeAndVersionMismatch() {
        val oversized = ByteArray(MAX_PAYLOAD_BYTES + 10) { 'a'.code.toByte() }
        assertTrue(ProtocolCodec.decode(oversized) is ProtocolCodec.DecodeResult.Oversized)

        val malformed = ProtocolCodec.decodeString("{not valid json")
        assertTrue(malformed is ProtocolCodec.DecodeResult.Malformed)

        val unknownType = ProtocolCodec.decodeString(
            """{"version":1,"roomId":"r","seq":1,"senderId":"s","actionId":"a","timestampMs":0,"type":"FUTURE_TYPE","payloadJson":"{}"}"""
        )
        assertTrue(unknownType is ProtocolCodec.DecodeResult.UnknownType)

        val versionMismatch = ProtocolCodec.decodeString(
            """{"version":99,"roomId":"r","seq":1,"senderId":"s","actionId":"a","timestampMs":0,"type":"PING","payloadJson":"{}"}"""
        )
        assertTrue(versionMismatch is ProtocolCodec.DecodeResult.VersionMismatch)
    }

    @Test
    fun idempotencyCacheDeduplicatesAndBounds() {
        val cache = IdempotencyCache(maxEntries = 3)
        assertTrue(cache.recordIfNew("p1", "a1"))
        assertFalse(cache.recordIfNew("p1", "a1"))
        assertTrue(cache.recordIfNew("p2", "a1"))
        assertTrue(cache.recordIfNew("p1", "a2"))
        // Adding 4th entry evicts oldest (p1, a1)
        assertTrue(cache.recordIfNew("p3", "a3"))
        assertFalse(cache.contains("p1", "a1"))
    }

    @Test
    fun profileValidatorSanitizesNameAndChecksJpegAvatar() {
        assertEquals("Guest", ProfileValidator.sanitizeDisplayName("   \n\t  "))
        assertEquals("Rafi", ProfileValidator.sanitizeDisplayName("Rafi\u0000\n"))
        assertEquals(16, ProfileValidator.sanitizeDisplayName("ABCDEFGHIJKLMNOPQRSTUVWXYZ").length)

        val validJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
        val validB64 = ProfileValidator.encodeBase64(validJpeg)
        assertNotNull(ProfileValidator.validateAvatarBytes(validB64))

        val badHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2) // PNG magic, not JPEG
        assertNull(ProfileValidator.validateAvatarBytes(ProfileValidator.encodeBase64(badHeader)))

        val oversizedJpeg = ByteArray(MAX_AVATAR_BYTES + 1).also {
            it[0] = 0xFF.toByte()
            it[1] = 0xD8.toByte()
        }
        assertNull(ProfileValidator.validateAvatarBytes(ProfileValidator.encodeBase64(oversizedJpeg)))

        val sanitized = ProfileValidator.sanitizeProfile(
            PeerProfileDto("p1", "\tArafat\u0007", 99, -2, ProfileValidator.encodeBase64(badHeader))
        )
        assertEquals("Arafat", sanitized.displayName)
        assertNull(sanitized.avatarBytesBase64)
        assertEquals(7, sanitized.avatarStyleIndex)
        assertEquals(0, sanitized.preferredColorIndex)
    }

    @Test
    fun advertisedNameRoundTripsSafely() {
        val raw = TransportLayer.encodeAdvertisedName(
            roomCode = "4821",
            gameId = "LUDO",
            hostName = "Rafi|Phone",
            maxPlayers = 4,
            avatarStyle = 2,
            colorIndex = 1
        )
        val room = TransportLayer.decodeAdvertisedName("ep_1", raw, TransportType.WIFI_STAR)
        assertNotNull(room)
        assertEquals("4821", room!!.roomCode)
        assertEquals("LUDO", room.gameId)
        assertEquals(4, room.maxPlayers)
        assertEquals("Rafi Phone", room.hostName)
    }
}
