package com.example.multiplayer.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyErrorMapperTest {

    @Test
    fun mapsRadioStateCollisionsToRetry() {
        assertEquals(ErrorAction.RETRY, NearbyErrorMapper.map(NearbyErrorMapper.STATUS_ALREADY_ADVERTISING).suggestedAction)
        assertEquals(ErrorAction.RETRY, NearbyErrorMapper.map(NearbyErrorMapper.STATUS_ALREADY_DISCOVERING).suggestedAction)
        assertEquals(ErrorAction.RETRY, NearbyErrorMapper.map(NearbyErrorMapper.STATUS_OUT_OF_ORDER_API_CALL).suggestedAction)
        assertEquals(ErrorAction.RETRY, NearbyErrorMapper.map(NearbyErrorMapper.STATUS_CONNECTION_REJECTED).suggestedAction)
    }

    @Test
    fun mapsAlreadyConnectedToNone() {
        val guidance = NearbyErrorMapper.map(NearbyErrorMapper.STATUS_ALREADY_CONNECTED_TO_ENDPOINT)
        assertEquals(ErrorAction.NONE, guidance.suggestedAction)
        assertTrue(guidance.message.isNotBlank())
    }

    @Test
    fun mapsRadioAndLocationSettingsErrors() {
        assertEquals(
            ErrorAction.OPEN_BLUETOOTH_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_BLUETOOTH_ERROR).suggestedAction,
        )
        assertEquals(
            ErrorAction.OPEN_WIFI_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_WIFI_ERROR).suggestedAction,
        )
        assertEquals(
            ErrorAction.OPEN_LOCATION_SETTINGS,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON).suggestedAction,
        )
    }

    @Test
    fun mapsMissingPermissionsToOpenAppSettings() {
        val permCodes = listOf(
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_ADMIN,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_SCAN,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_ADVERTISE,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_BLUETOOTH_CONNECT,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_NEARBY_WIFI_DEVICES,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_ACCESS_WIFI_STATE,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_CHANGE_WIFI_STATE,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_ACCESS_COARSE_LOCATION,
            NearbyErrorMapper.STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION,
        )
        for (code in permCodes) {
            assertEquals("Code $code", ErrorAction.OPEN_APP_SETTINGS, NearbyErrorMapper.map(code).suggestedAction)
        }
    }

    @Test
    fun mapsNetworkAndPlayServicesUnavailableFallbacks() {
        assertEquals(
            ErrorAction.TRY_LOCAL_WIFI,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_NETWORK_IO_ERROR).suggestedAction,
        )
        assertEquals(
            ErrorAction.TRY_CLASSIC_BT,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_API_NOT_CONNECTED).suggestedAction,
        )
        assertEquals(
            ErrorAction.TRY_CLASSIC_BT,
            NearbyErrorMapper.map(NearbyErrorMapper.STATUS_DEVELOPER_ERROR).suggestedAction,
        )
    }

    @Test
    fun mapsUnknownCodeWithHostAndJoinContext() {
        val host = NearbyErrorMapper.map(9999, isHosting = true)
        val join = NearbyErrorMapper.map(9999, isHosting = false)
        assertTrue(host.message.contains("9999"))
        assertTrue(join.message.contains("9999"))
        assertEquals(ErrorAction.RETRY, host.suggestedAction)
    }
}
