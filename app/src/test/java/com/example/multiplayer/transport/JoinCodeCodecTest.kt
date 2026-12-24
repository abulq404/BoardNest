package com.example.multiplayer.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinCodeCodecTest {

    @Test
    fun roundTripsPrivateAndHotspotIpv4Addresses() {
        val ips = listOf(
            "192.168.1.5",
            "192.168.43.1",
            "192.168.49.1",
            "10.0.0.2",
            "172.16.0.4",
        )
        for (ip in ips) {
            val encoded = JoinCodeCodec.encodeIp(ip)
            assertNotNull("Expected encoded code for $ip", encoded)
            assertEquals("Code length must be strictly 8", 8, encoded!!.length)
            val formatted = JoinCodeCodec.formatCode(encoded)
            assertTrue("Expected XXXX-XXXX format, got $formatted", formatted.matches(Regex("^[0-9A-Z]{4}-[0-9A-Z]{4}$")))
            assertEquals(ip, JoinCodeCodec.decodeIp(encoded))
            assertEquals(ip, JoinCodeCodec.decodeIp(formatted.lowercase()))
        }
    }

    @Test
    fun supportsCrockfordSubstitutionsCaseInsensitively() {
        val code = JoinCodeCodec.encodeIp("192.168.1.10")!!
        val mutated = code
            .replace('0', 'O')
            .replace('1', 'I')
            .lowercase()
        assertEquals("192.168.1.10", JoinCodeCodec.decodeIp(mutated))

        val mutatedL = code
            .replace('0', 'o')
            .replace('1', 'L')
        assertEquals("192.168.1.10", JoinCodeCodec.decodeIp(mutatedL))
    }

    @Test
    fun rejectsSingleCharacterTyposViaCrc8Checksum() {
        val raw = JoinCodeCodec.encodeIp("192.168.43.1")!!
        val replacementAlphabet = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        var detectedErrors = 0
        for (i in raw.indices) {
            val alt = replacementAlphabet.first { it != raw[i] }
            val typo = raw.substring(0, i) + alt + raw.substring(i + 1)
            if (JoinCodeCodec.decodeIp(typo) == null) detectedErrors++
        }
        assertEquals("CRC8 must catch every 1-character typo", 8, detectedErrors)
    }

    @Test
    fun smartJoinInputParserDistinguishesRoomCodeSecretCodeIpAndInvalid() {
        val room = JoinCodeCodec.parseJoinInput("4821")
        assertTrue(room is JoinCodeCodec.JoinInputResult.RoomCode)
        assertEquals("4821", (room as JoinCodeCodec.JoinInputResult.RoomCode).code)

        val secretRaw = JoinCodeCodec.encodeIp("192.168.49.1")!!
        val secretFormatted = JoinCodeCodec.formatCode(secretRaw)
        val secret = JoinCodeCodec.parseJoinInput(secretFormatted)
        assertTrue(secret is JoinCodeCodec.JoinInputResult.SecretCode)
        assertEquals("192.168.49.1", (secret as JoinCodeCodec.JoinInputResult.SecretCode).ip)
        assertEquals(secretFormatted, secret.formattedCode)

        val ip = JoinCodeCodec.parseJoinInput("192.168.43.1")
        assertTrue(ip is JoinCodeCodec.JoinInputResult.DirectIp)
        assertEquals("192.168.43.1", (ip as JoinCodeCodec.JoinInputResult.DirectIp).ip)

        assertTrue(JoinCodeCodec.parseJoinInput("") is JoinCodeCodec.JoinInputResult.Invalid)
        assertTrue(JoinCodeCodec.parseJoinInput("999.1.1.1") is JoinCodeCodec.JoinInputResult.Invalid)
        assertTrue(JoinCodeCodec.parseJoinInput("12345") is JoinCodeCodec.JoinInputResult.Invalid)
        assertTrue(JoinCodeCodec.parseJoinInput("ABC") is JoinCodeCodec.JoinInputResult.Invalid)
        val badSecret = secretRaw.dropLast(1) + if (secretRaw.last() == '0') '1' else '0'
        assertTrue(JoinCodeCodec.parseJoinInput(badSecret) is JoinCodeCodec.JoinInputResult.Invalid)
    }
}
