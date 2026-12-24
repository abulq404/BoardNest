package com.example.multiplayer.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinLinkParserTest {

    @Test
    fun buildCompactAndParse_roundTripCompactSecretCodeDeepLink() {
        val uri = JoinLinkParser.buildCompact("192.168.43.1", "4829", "SHOLO_GUTI")
        assertNotNull(uri)
        assertTrue(uri!!.startsWith("boardnest://join?c="))
        assertTrue(uri.contains("&g=SHOLO_GUTI&r=4829"))

        val parsed = JoinLinkParser.parse(uri)
        assertNotNull(parsed)
        assertEquals("192.168.43.1", parsed!!.ip)
        assertEquals(DiscoveryCodec.FIXED_GAME_PORT, parsed.port)
        assertEquals("4829", parsed.roomCode)
        assertEquals("SHOLO_GUTI", parsed.gameId)
        assertNotNull(parsed.secretCode)
    }

    @Test
    fun parse_supportsLegacyIpAndPortAndIpOnlyWithFixedPort() {
        val legacy = "boardnest://join?ip=192.168.1.42&port=49500&room=7310&game=LUDO"
        val p1 = JoinLinkParser.parse(legacy)
        assertNotNull(p1)
        assertEquals("192.168.1.42", p1!!.ip)
        assertEquals(49500, p1.port)
        assertEquals("7310", p1.roomCode)
        assertEquals("LUDO", p1.gameId)

        val ipOnly = "boardnest://join?ip=192.168.49.1&room=2211&game=CARROM"
        val p2 = JoinLinkParser.parse(ipOnly)
        assertNotNull(p2)
        assertEquals("192.168.49.1", p2!!.ip)
        assertEquals(DiscoveryCodec.FIXED_GAME_PORT, p2.port)
        assertEquals("2211", p2.roomCode)
        assertEquals("CARROM", p2.gameId)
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
    fun parse_rejectsWrongSchemeInvalidCodeOrBadFields() {
        assertNull(JoinLinkParser.parse("https://join?ip=192.168.1.2&port=49500&room=1234&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://other?ip=192.168.1.2&port=49500&room=1234"))
        assertNull(JoinLinkParser.parse("boardnest://join?c=INVALID!&g=LUDO&r=1234"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=256.0.0.1&port=49500&room=1234&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=192.168.1.2&port=abc&room=1234&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=192.168.1.2&port=49500&room=&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?ip=192.168.1.2&port=49500&room=12-34&game=LUDO"))
        assertNull(JoinLinkParser.parse("boardnest://join?"))
    }
}
