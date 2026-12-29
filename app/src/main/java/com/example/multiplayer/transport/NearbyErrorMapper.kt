package com.example.multiplayer.transport

/**
 * Pure-JVM mapper from Google Play Services ConnectionsStatusCodes (verified against
 * play-services-nearby 19.4.0) to clear, actionable user-facing guidance.
 * Never surfaces raw unexplained numeric codes like "code 8029".
 */
enum class ErrorAction {
    NONE,
    RETRY,
    OPEN_APP_SETTINGS,
    OPEN_BLUETOOTH_SETTINGS,
    OPEN_WIFI_SETTINGS,
    OPEN_LOCATION_SETTINGS,
    TRY_LOCAL_WIFI,
    TRY_WIFI_DIRECT,
    TRY_CLASSIC_BT,
    REQUEST_LOCATION_PERMISSION
}

data class ErrorGuidance(
    val message: String,
    val suggestedAction: ErrorAction = ErrorAction.RETRY,
    val statusName: String = ""
)

object NearbyErrorMapper {
    // Exact constants verified from com.google.android.gms:play-services-nearby:19.4.0 ConnectionsStatusCodes
    const val STATUS_API_NOT_CONNECTED = 17
    const val STATUS_DEVELOPER_ERROR = 10
    const val STATUS_ERROR = 13
    const val STATUS_NETWORK_IO_ERROR = 15

    const val STATUS_NETWORK_NOT_CONNECTED = 8000
    const val STATUS_ALREADY_ADVERTISING = 8001
    const val STATUS_ALREADY_DISCOVERING = 8002
    const val STATUS_ALREADY_CONNECTED_TO_ENDPOINT = 8003
    const val STATUS_CONNECTION_REJECTED = 8004
    const val STATUS_NOT_CONNECTED_TO_ENDPOINT = 8005
    const val STATUS_BLUETOOTH_ERROR = 8007
    const val STATUS_RADIO_ERROR = 8007
    const val STATUS_ALREADY_HAVE_ACTIVE_STRATEGY = 8008
    const val STATUS_OUT_OF_ORDER_API_CALL = 8009
    const val STATUS_ENDPOINT_UNKNOWN = 8011
    const val STATUS_ENDPOINT_IO_ERROR = 8012
    const val STATUS_PAYLOAD_IO_ERROR = 8013
    const val STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON = 8025
    const val STATUS_MISSING_PERMISSION_NEARBY_WIFI_DEVICES = 8029
    const val STATUS_MISSING_PERMISSION_BLUETOOTH = 8030
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_ADMIN = 8031
    const val STATUS_MISSING_PERMISSION_ACCESS_WIFI_STATE = 8032
    const val STATUS_MISSING_PERMISSION_CHANGE_WIFI_STATE = 8033
    const val STATUS_MISSING_PERMISSION_ACCESS_COARSE_LOCATION = 8034
    const val STATUS_MISSING_PERMISSION_RECORD_AUDIO = 8035
    const val STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION = 8036
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_SCAN = 8037
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_ADVERTISE = 8038
    const val STATUS_MISSING_PERMISSION_BLUETOOTH_CONNECT = 8039
    const val STATUS_API_CONNECTION_FAILED_ALREADY_IN_USE = 8050

    fun knownStatusCodeName(statusCode: Int): String = when (statusCode) {
        STATUS_DEVELOPER_ERROR -> "DEVELOPER_ERROR"
        STATUS_ERROR -> "STATUS_ERROR"
        STATUS_NETWORK_IO_ERROR -> "NETWORK_IO_ERROR"
        STATUS_API_NOT_CONNECTED -> "API_NOT_CONNECTED"
        STATUS_NETWORK_NOT_CONNECTED -> "STATUS_NETWORK_NOT_CONNECTED"
        STATUS_ALREADY_ADVERTISING -> "STATUS_ALREADY_ADVERTISING"
        STATUS_ALREADY_DISCOVERING -> "STATUS_ALREADY_DISCOVERING"
        STATUS_ALREADY_CONNECTED_TO_ENDPOINT -> "STATUS_ALREADY_CONNECTED_TO_ENDPOINT"
        STATUS_CONNECTION_REJECTED -> "STATUS_CONNECTION_REJECTED"
        STATUS_NOT_CONNECTED_TO_ENDPOINT -> "STATUS_NOT_CONNECTED_TO_ENDPOINT"
        STATUS_BLUETOOTH_ERROR -> "STATUS_RADIO_ERROR"
        STATUS_ALREADY_HAVE_ACTIVE_STRATEGY -> "STATUS_ALREADY_HAVE_ACTIVE_STRATEGY"
        STATUS_OUT_OF_ORDER_API_CALL -> "STATUS_OUT_OF_ORDER_API_CALL"
        STATUS_ENDPOINT_UNKNOWN -> "STATUS_ENDPOINT_UNKNOWN"
        STATUS_ENDPOINT_IO_ERROR -> "STATUS_ENDPOINT_IO_ERROR"
        STATUS_PAYLOAD_IO_ERROR -> "STATUS_PAYLOAD_IO_ERROR"
        STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON -> "MISSING_SETTING_LOCATION_MUST_BE_ON"
        STATUS_MISSING_PERMISSION_NEARBY_WIFI_DEVICES -> "MISSING_PERMISSION_NEARBY_WIFI_DEVICES"
        STATUS_MISSING_PERMISSION_BLUETOOTH -> "MISSING_PERMISSION_BLUETOOTH"
        STATUS_MISSING_PERMISSION_BLUETOOTH_ADMIN -> "MISSING_PERMISSION_BLUETOOTH_ADMIN"
        STATUS_MISSING_PERMISSION_ACCESS_WIFI_STATE -> "MISSING_PERMISSION_ACCESS_WIFI_STATE"
        STATUS_MISSING_PERMISSION_CHANGE_WIFI_STATE -> "MISSING_PERMISSION_CHANGE_WIFI_STATE"
        STATUS_MISSING_PERMISSION_ACCESS_COARSE_LOCATION -> "MISSING_PERMISSION_ACCESS_COARSE_LOCATION"
        STATUS_MISSING_PERMISSION_RECORD_AUDIO -> "MISSING_PERMISSION_RECORD_AUDIO"
        STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION -> "MISSING_PERMISSION_ACCESS_FINE_LOCATION"
        STATUS_MISSING_PERMISSION_BLUETOOTH_SCAN -> "MISSING_PERMISSION_BLUETOOTH_SCAN"
        STATUS_MISSING_PERMISSION_BLUETOOTH_ADVERTISE -> "MISSING_PERMISSION_BLUETOOTH_ADVERTISE"
        STATUS_MISSING_PERMISSION_BLUETOOTH_CONNECT -> "MISSING_PERMISSION_BLUETOOTH_CONNECT"
        STATUS_API_CONNECTION_FAILED_ALREADY_IN_USE -> "API_CONNECTION_FAILED_ALREADY_IN_USE"
        else -> "STATUS_$statusCode"
    }

    fun map(
        statusCode: Int,
        isHosting: Boolean = false,
        statusCodeName: String? = null
    ): ErrorGuidance {
        val resolvedName = statusCodeName?.takeIf { it.isNotBlank() } ?: knownStatusCodeName(statusCode)
        return when (statusCode) {
            STATUS_NETWORK_NOT_CONNECTED -> ErrorGuidance(
                message = "Turn on Wi-Fi or Bluetooth to find nearby phones.",
                suggestedAction = ErrorAction.OPEN_WIFI_SETTINGS,
                statusName = resolvedName
            )
            STATUS_ALREADY_ADVERTISING -> ErrorGuidance(
                message = "Room broadcast is already active. Retrying cleanly.",
                suggestedAction = ErrorAction.RETRY,
                statusName = resolvedName
            )
            STATUS_ALREADY_DISCOVERING -> ErrorGuidance(
                message = "Scan is already running. Retrying cleanly.",
                suggestedAction = ErrorAction.RETRY,
                statusName = resolvedName
            )
            STATUS_ALREADY_CONNECTED_TO_ENDPOINT -> ErrorGuidance(
                message = "Already connected to that phone.",
                suggestedAction = ErrorAction.NONE,
                statusName = resolvedName
            )
            STATUS_CONNECTION_REJECTED -> ErrorGuidance(
                message = "Connection was declined or timed out.",
                suggestedAction = ErrorAction.RETRY,
                statusName = resolvedName
            )
            STATUS_NOT_CONNECTED_TO_ENDPOINT,
            STATUS_ENDPOINT_UNKNOWN -> ErrorGuidance(
                message = "That room is no longer available. Scan again.",
                suggestedAction = ErrorAction.RETRY,
                statusName = resolvedName
            )
            STATUS_ENDPOINT_IO_ERROR,
            STATUS_PAYLOAD_IO_ERROR -> ErrorGuidance(
                message = "Connection interrupted. Keep phones close and try again.",
                suggestedAction = ErrorAction.RETRY,
                statusName = resolvedName
            )
            STATUS_OUT_OF_ORDER_API_CALL,
            STATUS_ALREADY_HAVE_ACTIVE_STRATEGY,
            STATUS_API_CONNECTION_FAILED_ALREADY_IN_USE -> ErrorGuidance(
                message = "Nearby radio was busy. Use Direct Bluetooth or retry.",
                suggestedAction = ErrorAction.TRY_CLASSIC_BT,
                statusName = resolvedName
            )
            STATUS_BLUETOOTH_ERROR -> ErrorGuidance(
                message = "Radio issue hit. Check Bluetooth & Wi-Fi, or use Direct Bluetooth.",
                suggestedAction = ErrorAction.TRY_CLASSIC_BT,
                statusName = resolvedName
            )
            STATUS_MISSING_SETTING_LOCATION_MUST_BE_ON -> ErrorGuidance(
                message = "Turn on Location services so Android can scan nearby phones.",
                suggestedAction = ErrorAction.OPEN_LOCATION_SETTINGS,
                statusName = resolvedName
            )
            STATUS_MISSING_PERMISSION_NEARBY_WIFI_DEVICES -> ErrorGuidance(
                message = "Allow Nearby Devices permission so phones can pair faster (Wi-Fi helps faster pairing).",
                suggestedAction = ErrorAction.OPEN_APP_SETTINGS,
                statusName = resolvedName
            )
            STATUS_MISSING_PERMISSION_BLUETOOTH,
            STATUS_MISSING_PERMISSION_BLUETOOTH_ADMIN,
            STATUS_MISSING_PERMISSION_BLUETOOTH_SCAN,
            STATUS_MISSING_PERMISSION_BLUETOOTH_ADVERTISE,
            STATUS_MISSING_PERMISSION_BLUETOOTH_CONNECT -> ErrorGuidance(
                message = "Allow Bluetooth permission for nearby play.",
                suggestedAction = ErrorAction.OPEN_APP_SETTINGS,
                statusName = resolvedName
            )
            STATUS_MISSING_PERMISSION_ACCESS_WIFI_STATE,
            STATUS_MISSING_PERMISSION_CHANGE_WIFI_STATE -> ErrorGuidance(
                message = "Allow Wi-Fi permission to find nearby phones.",
                suggestedAction = ErrorAction.OPEN_APP_SETTINGS,
                statusName = resolvedName
            )
            STATUS_MISSING_PERMISSION_ACCESS_COARSE_LOCATION,
            STATUS_MISSING_PERMISSION_ACCESS_FINE_LOCATION -> ErrorGuidance(
                message = "Allow Location permission so Android can discover nearby phones.",
                suggestedAction = ErrorAction.REQUEST_LOCATION_PERMISSION,
                statusName = resolvedName
            )
            STATUS_MISSING_PERMISSION_RECORD_AUDIO -> ErrorGuidance(
                message = "Nearby discovery hit a system permission check. Use Direct Bluetooth.",
                suggestedAction = ErrorAction.TRY_CLASSIC_BT,
                statusName = resolvedName
            )
            STATUS_NETWORK_IO_ERROR -> ErrorGuidance(
                message = "Local link failed. Ensure phones are close or share Wi-Fi.",
                suggestedAction = ErrorAction.TRY_LOCAL_WIFI,
                statusName = resolvedName
            )
            STATUS_API_NOT_CONNECTED,
            STATUS_DEVELOPER_ERROR -> ErrorGuidance(
                message = "Nearby service unavailable. Use Direct Bluetooth or Same Wi-Fi code.",
                suggestedAction = ErrorAction.TRY_CLASSIC_BT,
                statusName = resolvedName
            )
            STATUS_ERROR -> ErrorGuidance(
                message = if (isHosting) "Unable to start room broadcast. Use Direct Bluetooth or Wi-Fi code."
                else "Unable to scan nearby phones. Use Direct Bluetooth or Wi-Fi code.",
                suggestedAction = ErrorAction.TRY_CLASSIC_BT,
                statusName = resolvedName
            )
            else -> {
                val friendly = resolvedName
                    .removePrefix("STATUS_")
                    .removePrefix("MISSING_")
                    .replace('_', ' ')
                    .lowercase()
                    .replaceFirstChar { it.uppercase() }
                ErrorGuidance(
                    message = if (isHosting) "Room setup paused ($friendly). Use Direct Bluetooth or retry."
                    else "Nearby scan paused ($friendly). Use Direct Bluetooth or retry.",
                    suggestedAction = ErrorAction.TRY_CLASSIC_BT,
                    statusName = resolvedName
                )
            }
        }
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
