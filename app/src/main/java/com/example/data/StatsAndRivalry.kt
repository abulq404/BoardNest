package com.example.data

import com.example.core.engine.GameId
import kotlinx.serialization.Serializable

@Serializable
data class AggregateStats(
    val played: Int = 0,
    val won: Int = 0,
    val lost: Int = 0,
    val draw: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0
)

@Serializable
data class RivalryRecord(
    val opponentKey: String,
    val opponentName: String,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val lastPlayedEpochMs: Long = 0L
) {
    fun formatScore(selfLabel: String = "You"): String = "$selfLabel $wins – $losses $opponentName"
}

/**
 * Pure-JVM calculator for overall/per-game stats and head-to-head rivalries.
 * Automatically ignores 0-move exited matches so accidental backs never pollute streaks.
 */
object StatsAndRivalry {
    fun normalizeOpponentKey(peerId: String?, displayName: String): String {
        val cleanPeer = peerId?.trim()?.takeIf { it.isNotBlank() }
        if (cleanPeer != null) return "peer:$cleanPeer"
        return "name:${displayName.trim().lowercase().ifBlank { "player" }}"
    }

    fun computeAggregate(records: List<MatchRecord>, gameFilter: GameId? = null): AggregateStats {
        val filtered = records
            .filter { it.turns > 0 }
            .filter { gameFilter == null || it.gameId == gameFilter }
            .sortedBy { it.finishedAtEpochMs }

        var won = 0
        var lost = 0
        var draw = 0
        var currentStreak = 0
        var bestStreak = 0

        for (rec in filtered) {
            when {
                rec.isDraw -> {
                    draw++
                    currentStreak = 0
                }
                rec.wonByHuman -> {
                    won++
                    currentStreak++
                    if (currentStreak > bestStreak) bestStreak = currentStreak
                }
                else -> {
                    lost++
                    currentStreak = 0
                }
            }
        }
        return AggregateStats(
            played = filtered.size,
            won = won,
            lost = lost,
            draw = draw,
            currentStreak = currentStreak,
            bestStreak = bestStreak
        )
    }

    fun applyRivalryOutcome(
        existing: Map<String, RivalryRecord>,
        opponentKey: String,
        opponentName: String,
        won: Boolean,
        isDraw: Boolean,
        turns: Int,
        nowEpochMs: Long
    ): Map<String, RivalryRecord> {
        if (turns <= 0) return existing
        val prev = existing[opponentKey] ?: RivalryRecord(
            opponentKey = opponentKey,
            opponentName = opponentName.ifBlank { "Player" }
        )
        val updated = when {
            isDraw -> prev.copy(
                opponentName = opponentName.ifBlank { prev.opponentName },
                draws = prev.draws + 1,
                lastPlayedEpochMs = nowEpochMs
            )
            won -> prev.copy(
                opponentName = opponentName.ifBlank { prev.opponentName },
                wins = prev.wins + 1,
                lastPlayedEpochMs = nowEpochMs
            )
            else -> prev.copy(
                opponentName = opponentName.ifBlank { prev.opponentName },
                losses = prev.losses + 1,
                lastPlayedEpochMs = nowEpochMs
            )
        }
        return existing + (opponentKey to updated)
    }
}
