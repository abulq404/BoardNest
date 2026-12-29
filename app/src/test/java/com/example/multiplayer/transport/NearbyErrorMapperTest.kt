package com.example.multiplayer.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyErrorMapperTest {
    @Test
    fun mapsAllBluetoothErrorsWithoutNumericCodes() {
        val codes = listOf(
            NearbyErrorMapper.STATUS_BLUETOOTH_OFF,
            NearbyErrorMapper.STATUS_PERMISSION_DENIED,
            NearbyErrorMapper.STATUS_LOCATION_OFF,
            NearbyErrorMapper.STATUS_CONNECT_FAILED,
            NearbyErrorMapper.STATUS_DISCONNECTED,
            NearbyErrorMapper.STATUS_LISTENER_FAILED,
            999
        )
        for (code in codes) {
            val g = NearbyErrorMapper.map(code, isHosting = false)
            assertTrue(g.message.isNotBlank())
            assertFalse("Must not leak numeric code in: ${g.message}", g.message.contains("8029"))
        }
    }

    @Test
    fun suggestsCorrectActionPerBluetoothError() {
        assertEquals(
            ErrorAction.OPEN_BLUETOOTH_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_BLUETOOTH_OFF).suggestedAction
        )
        assertEquals(
            ErrorAction.OPEN_APP_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_PERMISSION_DENIED).suggestedAction
        )
        assertEquals(
            ErrorAction.OPEN_LOCATION_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_LOCATION_OFF).suggestedAction
        )
        assertEquals(
            ErrorAction.RETRY,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_CONNECT_FAILED).suggestedAction
        )
    }
}
