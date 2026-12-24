package com.example.multiplayer.transport

/**
 * Pure-JVM mapper from Google Play Services ConnectionsStatusCodes integer values
 * to concise, actionable user-facing error guidance.
 */
enum class ErrorAction {
    NONE,
    RETRY,
    OPEN_APP_SETTINGS,
    OPEN_BLUETOOTH_SETTINGS,
    OPEN_WIFI_SETTINGS,
    OPEN_LOCATION_SETTINGS,
    TRY_LOCAL_WIFI,
    TRY_CLASSIC_BT
}

data class ErrorGuidance(
    val message: String,
    val suggestedAction: ErrorAction = ErrorAction.RETRY
)

object NearbyErrorMapper {
    // Mirrors com.google.android.gms.nearby.connection.ConnectionsStatusCodes constants
    // so this mapper stays 100% pure-JVM testable without Play Services runtime.
    const val STATUS_ERROR = 13
    const val STATUS_NETWORK_IO_ERROR = 15
    const val STATUS_ALREADY_ADVERTISING = 8001
    const val STATUS_ALREADY_DISCOVERING = 8002
    const val STATUS_ALREADY_CONNECTED_TO_ENDPOINT = 8003
    const val STATUS_CONNECTION_REJECTED = 8004
    const val STATUS_OUT_OF_ORDER_API_CALL = 8009
    const val STATUS_BLUETOOTH_ERROR = 8007
    const val STATUS_WIFI_ERROR = 8008
    const val STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON = 8025
    const val STATUS_MISSING_PERMISSION_BLUETOOTH = 8030
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_ADMIN = 8031
    const val STATUS_MISSING_PERMISSION_ACCESS_WIFI_STATE = 8032
    const val STATUS_MISSING_PERMISSION_CHANGE_WIFI_STATE = 8033
    const val STATUS_MISSING_PERMISSION_ACCESS_COARSE_LOCATION = 8034
    const val STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION = 8036
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_SCAN = 8037
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_ADVERTISE = 8038
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_CONNECT = 8039
    const val STATUS_MISSING_PERMISSION_NEARBY_WIFI_DEVICES = 8040
    const val STATUS_API_NOT_CONNECTED = 17
    const val STATUS_DEVELOPER_ERROR = 10

    fun map(statusCode: Int, isHosting: Boolean = false): ErrorGuidance = when (statusCode) {
        STATUS_ALREADY_ADVERTISING -> ErrorGuidance(
            message = "Room broadcast is already active. Retrying cleanly.",
            suggestedAction = ErrorAction.RETRY
        )
        STATUS_ALREADY_DISCOVERING -> ErrorGuidance(
            message = "Scan is already running. Retrying cleanly.",
            suggestedAction = ErrorAction.RETRY
        )
        STATUS_ALREADY_CONNECTED_TO_ENDPOINT -> ErrorGuidance(
            message = "Already connected to that phone.",
            suggestedAction = ErrorAction.NONE
        )
        STATUS_CONNECTION_REJECTED -> ErrorGuidance(
            message = "Connection was declined or timed out.",
            suggestedAction = ErrorAction.RETRY
        )
        STATUS_OUT_OF_ORDER_API_CALL -> ErrorGuidance(
            message = "Nearby radio was busy. Reset and try again.",
            suggestedAction = ErrorAction.RETRY
        )
        STATUS_BLUETOOTH_ERROR -> ErrorGuidance(
            message = "Bluetooth radio hit an error. Check Bluetooth and try again.",
            suggestedAction = ErrorAction.OPEN_BLUETOOTH_SETTINGS
        )
        STATUS_WIFI_ERROR -> ErrorGuidance(
            message = "Wi-Fi Direct hit an error. Try Same Wi-Fi or Bluetooth.",
            suggestedAction = ErrorAction.OPEN_WIFI_SETTINGS
        )
        STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON -> ErrorGuidance(
            message = "Turn on Location services so Android can scan nearby phones.",
            suggestedAction = ErrorAction.OPEN_LOCATION_SETTINGS
        )
        STATUS_MISSING_PERMISSION_BLUETOOTH,
        STATUS_MISSING_PERMISSION_BLUETOOTH_ADMIN,
        STATUS_MISSING_PERMISSION_BLUETOOTH_SCAN,
        STATUS_MISSING_PERMISSION_BLUETOOTH_ADVERTISE,
        STATUS_MISSING_PERMISSION_BLUETOOTH_CONNECT -> ErrorGuidance(
            message = "Bluetooth permission is required for nearby play.",
            suggestedAction = ErrorAction.OPEN_APP_SETTINGS
        )
        STATUS_MISSING_PERMISSION_NEARBY_WIFI_DEVICES,
        STATUS_MISSING_PERMISSION_ACCESS_WIFI_STATE,
        STATUS_MISSING_PERMISSION_CHANGE_WIFI_STATE -> ErrorGuidance(
            message = "Nearby Wi-Fi permission is required to find phones.",
            suggestedAction = ErrorAction.OPEN_APP_SETTINGS
        )
        STATUS_MISSING_PERMISSION_ACCESS_COARSE_LOCATION,
        STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION -> ErrorGuidance(
            message = "Location permission is required by Android for nearby scanning.",
            suggestedAction = ErrorAction.OPEN_APP_SETTINGS
        )
        STATUS_NETWORK_IO_ERROR -> ErrorGuidance(
            message = "Local link failed. Ensure phones are close or on the same Wi-Fi.",
            suggestedAction = ErrorAction.TRY_LOCAL_WIFI
        )
        STATUS_API_NOT_CONNECTED,
        STATUS_DEVELOPER_ERROR -> ErrorGuidance(
            message = "Nearby service unavailable. Use Same Wi-Fi QR or Bluetooth direct link.",
            suggestedAction = ErrorAction.TRY_CLASSIC_BT
        )
        STATUS_ERROR -> ErrorGuidance(
            message = if (isHosting) "Unable to start room broadcast." else "Unable to scan nearby phones.",
            suggestedAction = ErrorAction.RETRY
        )
        else -> ErrorGuidance(
            message = if (isHosting) "Room setup hit an issue (code $statusCode)." else "Nearby scan hit an issue (code $statusCode).",
            suggestedAction = ErrorAction.RETRY
        )
    }

    fun extractStatusCode(error: Throwable?): Int {
        if (error == null) return STATUS_ERROR
        return try {
            val method = error.javaClass.getMethod("getStatusCode")
            (method.invoke(error) as? Int) ?: STATUS_ERROR
        } catch (_: Throwable) {
            STATUS_ERROR
        }
    }
}
