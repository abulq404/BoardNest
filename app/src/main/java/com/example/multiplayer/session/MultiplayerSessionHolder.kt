package com.example.multiplayer.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * App-scoped singleton retaining the active [MultiplayerSessionManager] and its
 * attached Bluetooth RFCOMM / Local LAN TCP / Wi-Fi Direct transports across
 * screen transitions, Pause overlays, Settings visits, and ViewModel recreations.
 */
object MultiplayerSessionHolder {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val session: MultiplayerSessionManager by lazy {
        MultiplayerSessionManager(appScope)
    }
}
