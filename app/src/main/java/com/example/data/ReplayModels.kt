package com.example.data

import com.example.core.engine.GameId
import kotlinx.serialization.Serializable

/**
 * Compact serialized replay snapshot for Chess and Sholo Guti.
 * Stores each step's serialized engine state plus human-readable move notation.
 */
@Serializable
data class ReplayFrame(
    val moveNumber: Int,
    val label: String,
    val stateJson: String,
    val actorSeat: Int = 0
)

@Serializable
data class MatchReplayRecord(
    val replayId: Long,
    val gameId: GameId,
    val player0Name: String,
    val player1Name: String,
    val outcomeSummary: String,
    val winReasonLabel: String,
    val finishedAtEpochMs: Long,
    val frames: List<ReplayFrame>
) {
    val totalMoves: Int get() = (frames.size - 1).coerceAtLeast(0)
}

/**
 * FIFO ring buffer capped at 10 finished replays (Chess & Sholo Guti only).
 */
object ReplayStorePolicy {
    const val MAX_REPLAYS = 10

    fun append(existing: List<MatchReplayRecord>, newRecord: MatchReplayRecord): List<MatchReplayRecord> {
        if (newRecord.frames.size < 2) return existing
        val withoutDup = existing.filterNot { it.replayId == newRecord.replayId }
        return (listOf(newRecord) + withoutDup).take(MAX_REPLAYS)
    }
}

/**
 * Pure-JVM playback controller for the read-only Replay Viewer.
 */
class ReplayController(private val record: MatchReplayRecord) {
    var currentIndex: Int = 0
        private set

    var isPlaying: Boolean = false
        private set

    val maxIndex: Int get() = (record.frames.size - 1).coerceAtLeast(0)

    val currentFrame: ReplayFrame?
        get() = record.frames.getOrNull(currentIndex)

    fun moveLabel(): String = "Move $currentIndex of $maxIndex"

    fun stepForward(): Boolean {
        if (currentIndex >= maxIndex) {
            isPlaying = false
            return false
        }
        currentIndex++
        if (currentIndex >= maxIndex) isPlaying = false
        return true
    }

    fun stepBackward(): Boolean {
        if (currentIndex <= 0) return false
        currentIndex--
        return true
    }

    fun jumpToStart() {
        currentIndex = 0
        isPlaying = false
    }

    fun jumpToEnd() {
        currentIndex = maxIndex
        isPlaying = false
    }

    fun togglePlay(): Boolean {
        isPlaying = if (!isPlaying && currentIndex >= maxIndex) {
            currentIndex = 0
            maxIndex > 0
        } else {
            !isPlaying && maxIndex > 0
        }
        return isPlaying
    }

    fun pause() {
        isPlaying = false
    }
}
