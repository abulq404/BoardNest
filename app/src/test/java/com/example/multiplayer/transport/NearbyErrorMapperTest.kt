package com.example.multiplayer.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyErrorMapperTest {

    @Test
    fun mapsCode8029ToNearbyWifiDevicesPermissionWithoutRawCode() {
        val guidance = NearbyErrorMapper.map(8029, isHosting = false)
        assertEquals("MISSING_PERMISSION_NEARBY_WIFI_DEVICES", guidance.statusName)
        assertEquals(ErrorAction.OPEN_APP_SETTINGS, guidance.suggestedAction)
        assertFalse("Should not show raw 'code 8029': ${guidance.message}", guidance.message.contains("8029"))
        assertTrue("Should mention pairing/Wi-Fi hint", guidance.message.contains("Wi-Fi", ignoreCase = true))
    }

    @Test
    fun mapsAllPlayServicesNearby1940StatusCodesCleanly() {
        val allCodes = listOf(
            NearbyErrorMapper.STATUS_API_NOT_CONNECTED,
            NearbyErrorMapper.STATUS_DEVELOPER_ERROR,
            NearbyErrorMapper.STATUS_ERROR,
            NearbyErrorMapper.STATUS_NETWORK_IO_ERROR,
            NearbyErrorMapper.STATUS_NETWORK_NOT_CONNECTED,
            NearbyErrorMapper.STATUS_ALREADY_ADVERTISING,
            NearbyErrorMapper.STATUS_ALREADY_DISCOVERING,
            NearbyErrorMapper.STATUS_ALREADY_CONNECTED_TO_ENDPOINT,
            NearbyErrorMapper.STATUS_CONNECTION_REJECTED,
            NearbyErrorMapper.STATUS_NOT_CONNECTED_TO_ENDPOINT,
            NearbyErrorMapper.STATUS_BLUETOOTH_ERROR,
            NearbyErrorMapper.STATUS_ALREADY_HAVE_ACTIVE_STRATEGY,
            NearbyErrorMapper.STATUS_OUT_OF_ORDER_API_CALL,
            NearbyErrorMapper.STATUS_ENDPOINT_UNKNOWN,
            NearbyErrorMapper.STATUS_ENDPOINT_IO_ERROR,
            NearbyErrorMapper.STATUS_PAYLOAD_IO_ERROR,
            NearbyErrorMapper.STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_NEARBY_WIFI_DEVICES,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_ADMIN,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_ACCESS_WIFI_STATE,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_CHANGE_WIFI_STATE,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_ACCESS_COARSE_LOCATION,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_RECORD_AUDIO,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_SCAN,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_ADVERTISE,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_CONNECT,
            NearbyErrorMapper.STATUS_API_CONNECTION_FAILED_ALREADY_IN_USE,
        )
        for (code in allCodes) {
            val g = NearbyErrorMapper.map(code, isHosting = false)
            assertTrue("Message blank for $code", g.message.isNotBlank())
            assertTrue("StatusName blank for $code", g.statusName.isNotBlank())
            assertFalse("Raw numeric code leaked for $code: ${g.message}", g.message.contains("code $code"))
        }
    }

    @Test
    fun mapsRadioAndLocationErrorsToActionableButtons() {
        assertEquals(
            ErrorAction.OPEN_LOCATION_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON).suggestedAction,
        )
        assertEquals(
            ErrorAction.REQUEST_LOCATION_PERMISSION,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION).suggestedAction,
        )
        assertEquals(
            ErrorAction.TRY_CLASSIC_BT,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_BLUETOOTH_ERROR).suggestedAction,
        )
        assertEquals(
            ErrorAction.OPEN_WIFI_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_NETWORK_NOT_CONNECTED).suggestedAction,
        )
    }

    @Test
    fun unknownCodeUsesProvidedStatusCodeStringInsteadOfBareNumber() {
        val g = NearbyErrorMapper.map(8999, isHosting = false, statusCodeName = "STATUS_CUSTOM_RADIO_TIMEOUT")
        assertTrue(g.message.contains("Custom radio timeout", ignoreCase = true))
        assertFalse(g.message.contains("8999"))
        assertEquals(ErrorAction.TRY_CLASSIC_BT, g.suggestedAction)
    }
}
