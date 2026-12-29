package com.example.multiplayer.transport

/**
 * Actionable error guidance for Classic Bluetooth direct multiplayer.
 * Zero Google Play Services Nearby / Wi-Fi / LAN error codes.
 */
enum class ErrorAction {
    NONE,
    RETRY,
    OPEN_APP_SETTINGS,
    OPEN_BLUETOOTH_SETTINGS,
    OPEN_LOCATION_SETTINGS,
    REQUEST_LOCATION_PERMISSION
}

data class ErrorGuidance(
    val message: String,
    val suggestedAction: ErrorAction = ErrorAction.RETRY,
    val statusName: String = ""
)

object NearbyErrorMapper {
    const val STATUS_BLUETOOTH_OFF = 1
    const val STATUS_PERMISSION_DENIED = 2
    const val STATUS_LOCATION_OFF = 3
    const val STATUS_CONNECT_FAILED = 4
    const val STATUS_DISCONNECTED = 5
    const val STATUS_LISTENER_FAILED = 6

    fun map(statusCode: Int, isHosting: Boolean = false): ErrorGuidance = when (statusCode) {
        STATUS_BLUETOOTH_OFF -> ErrorGuidance(
            message = "Turn on Bluetooth to play directly with a nearby phone.",
            suggestedAction = ErrorAction.OPEN_BLUETOOTH_SETTINGS,
            statusName = "BLUETOOTH_OFF"
        )
        STATUS_PERMISSION_DENIED -> ErrorGuidance(
            message = "Allow Bluetooth permissions to find and connect to nearby phones.",
            suggestedAction = ErrorAction.OPEN_APP_SETTINGS,
            statusName = "PERMISSION_DENIED"
        )
        STATUS_LOCATION_OFF -> ErrorGuidance(
            message = "Turn on Location services so Android can discover nearby phones.",
            suggestedAction = ErrorAction.OPEN_LOCATION_SETTINGS,
            statusName = "LOCATION_OFF"
        )
        STATUS_CONNECT_FAILED -> ErrorGuidance(
            message = "Ask them to tap Create Room on their phone first.",
            suggestedAction = ErrorAction.RETRY,
            statusName = "CONNECT_FAILED"
        )
        STATUS_DISCONNECTED -> ErrorGuidance(
            message = "Bluetooth link was interrupted. Keep both phones close and retry.",
            suggestedAction = ErrorAction.RETRY,
            statusName = "DISCONNECTED"
        )
        STATUS_LISTENER_FAILED -> ErrorGuidance(
            message = if (isHosting) "Could not open Bluetooth room. Check Bluetooth and retry."
            else "Could not scan nearby phones. Check Bluetooth and retry.",
            suggestedAction = ErrorAction.OPEN_BLUETOOTH_SETTINGS,
            statusName = "LISTENER_FAILED"
        )
        else -> ErrorGuidance(
            message = "Bluetooth link paused. Keep phones close and retry.",
            suggestedAction = ErrorAction.RETRY,
            statusName = "BLUETOOTH_ERROR"
        )
    }
}
