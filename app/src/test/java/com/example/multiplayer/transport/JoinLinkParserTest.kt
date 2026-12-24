package com.example.multiplayer.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinLinkParserTest {

    @Test
    fun buildAndParse_roundTripValidJoinLink() {
        val uri = JoinLinkParser.build("192.168.43.1", 49500, "4829", "SHOLO_GUTI")
        assertEquals("boardnest://join?ip=192.168.43.1&port=49500&room=4829&game=SHOLO_GUTI", uri)

        val parsed = JoinLinkParser.parse(uri!!)
        assertNotNull(parsed)
        assertEquals("192.168.43.1", parsed!!.ip)
        assertEquals(49500, parsed.port)
        assertEquals("4829", parsed.roomCode)
        assertEquals("SHOLO_GUTI", parsed.gameId)
    }

    @Test
    fun build_rejectsInvalidIpAndPort() {
        assertNull(JoinLinkParser.build("999.168.1.1", 49500, "1234", "LUDO"))
        assertNull(JoinLinkParser.build("192.168.1", 49500, "1234", "LUDO"))
        assertNull(JoinLinkParser.build("192.168.01.1", 49500, "1234", "LUDO"))
        assertNull(JoinLinkParser.build("192.168.1.10", 0, "1234", "LUDO"))
        assertNull(JoinLinkParser.build("192.168.1.10", 70000, "1234", "LUDO"))
    }

    @Test
    fun parse_rejectsWrongSchemeMissingOrInvalidFields() {
        assertNull(JoinLinkParser.parse("https://join?ip=192.168.1.2&port=49500&room=1234&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://other?ip=192.168.1.2&port=49500&room=1234"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=256.0.0.1&port=49500&room=1234&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=192.168.1.2&port=abc&room=1234&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=192.168.1.2&port=49500&room=&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=192.168.1.2&port=49500&room=12-34&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?"))
    }

    @Test
    fun isValidIpv4_checksAllOctetConstraints() {
        assertTrue(JoinLinkParser.isValidIpv4("10.0.0.1"))
        assertTrue(JoinLinkParser.isValidIpv4("192.168.0.255"))
        assertFalse(JoinLinkParser.isValidIpv4("192.168.0.256"))
        assertFalse(JoinLinkParser.isValidIpv4("01.02.03.04"))
        assertFalse(JoinLinkParser.isValidIpv4("localhost"))
    }
}
