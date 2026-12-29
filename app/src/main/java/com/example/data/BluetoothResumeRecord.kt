package com.example.data

import com.example.core.engine.GameId
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import kotlinx.serialization.Serializable

/**
 * Persisted when a Bluetooth match drops unexpectedly past the 30s reconnect grace window
 * (or process kill) after at least 1 move has been played.
 * Deleted immediately on intentional Leave or normal match completion.
 */
@Serializable
data class BluetoothResumeRecord(
    val matchId: String,
    val roomId: String,
    val gameId: GameId,
    val opponentPeerId: String,
    val opponentName: String,
    val localSeatIndex: Int,
    val lastSeq: Long,
    val turnNumber: Int,
    val seats: List<PlayerSeat>,
    val rules: RuleConfig,
    val serializedState: String,
    val checksum: String,
    val savedAtEpochMs: Long
) {
    fun shouldPersist(): Boolean = turnNumber >= 1 && serializedState.isNotBlank()
}

object BluetoothResumePolicy {
    fun shouldSaveOnDisconnect(
        turnNumber: Int,
        isMatchFinished: Boolean,
        wasIntentionalLeave: Boolean
    ): Boolean {
        return !wasIntentionalLeave && !isMatchFinished && turnNumber >= 1
    }

    fun homeCardTitle(record: BluetoothResumeRecord): String =
        "Paused with ${record.opponentName.ifBlank { "Opponent" }}"
}
