package com.example.core.engine

import kotlinx.serialization.Serializable

/**
 * Custom turn timer presets across games.
 * NO_TIMER is strictly offline-only (disabled/hidden in Bluetooth multiplayer).
 */
@Serializable
enum class TurnTimerPreset(val displayName: String, val defaultSeconds: Int, val offlineOnly: Boolean = false) {
    RELAXED("Relaxed", 45, false),
    NORMAL("Normal", 30, false),
    BLITZ("Blitz", 15, false),
    NO_TIMER("No Timer", 0, true);

    fun secondsFor(gameId: GameId, mode: MatchMode): Int {
        if (this == NO_TIMER) {
            return if (mode == MatchMode.BLUETOOTH) NORMAL.secondsFor(gameId, mode) else 0
        }
        return when (gameId) {
            GameId.TIC_TAC_TOE -> when (this) {
                RELAXED -> 30
                NORMAL -> 15
                BLITZ -> 10
                NO_TIMER -> 0
            }
            GameId.DOTS_AND_BOXES -> when (this) {
                RELAXED -> 35
                NORMAL -> 20
                BLITZ -> 12
                NO_TIMER -> 0
            }
            GameId.CHESS -> when (this) {
                RELAXED -> 900 // 15:00
                NORMAL -> 600  // 10:00
                BLITZ -> 300   // 5:00
                NO_TIMER -> 0
            }
            else -> defaultSeconds
        }
    }

    fun chipLabel(gameId: GameId): String = when {
        this == NO_TIMER -> "No Timer"
        gameId == GameId.CHESS -> when (this) {
            RELAXED -> "15:00"
            NORMAL -> "10:00"
            BLITZ -> "5:00"
            NO_TIMER -> "Untimed"
        }
        else -> "${displayName} ${secondsFor(gameId, MatchMode.PASS_AND_PLAY)}s"
    }

    companion object {
        fun availableFor(mode: MatchMode): List<TurnTimerPreset> =
            if (mode == MatchMode.BLUETOOTH) entries.filter { !it.offlineOnly } else entries
    }
}
