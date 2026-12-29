package com.example.core.engine

import kotlinx.serialization.Serializable

@Serializable
enum class SeriesFormat(val displayName: String, val targetWins: Int) {
    SINGLE("Single Match", 1),
    BEST_OF_3("Best of 3", 2),
    BEST_OF_5("Best of 5", 3);

    val isSeries: Boolean get() = this != SINGLE
}

@Serializable
data class SeriesState(
    val format: SeriesFormat = SeriesFormat.SINGLE,
    val winsSeat0: Int = 0,
    val winsSeat1: Int = 0,
    val gamesPlayed: Int = 0,
    val draws: Int = 0,
    val swapColorsNext: Boolean = false
) {
    val isSeriesComplete: Boolean
        get() = winsSeat0 >= format.targetWins || winsSeat1 >= format.targetWins

    val championSeat: Int?
        get() = when {
            winsSeat0 >= format.targetWins -> 0
            winsSeat1 >= format.targetWins -> 1
            else -> null
        }

    fun scoreLine(leftName: String = "You", rightName: String = "Opponent"): String =
        "Series: $leftName $winsSeat0 – $winsSeat1 $rightName"

    fun nextGameNumber(): Int = gamesPlayed + 1
}

/**
 * Pure-JVM Best-of-3 / Best-of-5 series tracker.
 * Draws do NOT advance either player's win pip. Colors swap cleanly on Next Game.
 */
object SeriesTracker {
    fun start(format: SeriesFormat): SeriesState = SeriesState(format = format)

    fun recordOutcome(state: SeriesState, winnerSeat: Int?, isDraw: Boolean): SeriesState {
        if (state.isSeriesComplete) return state
        return when {
            isDraw || winnerSeat == null -> state.copy(
                gamesPlayed = state.gamesPlayed + 1,
                draws = state.draws + 1,
                swapColorsNext = !state.swapColorsNext
            )
            winnerSeat == 0 -> state.copy(
                winsSeat0 = state.winsSeat0 + 1,
                gamesPlayed = state.gamesPlayed + 1,
                swapColorsNext = !state.swapColorsNext
            )
            winnerSeat == 1 -> state.copy(
                winsSeat1 = state.winsSeat1 + 1,
                gamesPlayed = state.gamesPlayed + 1,
                swapColorsNext = !state.swapColorsNext
            )
            else -> state
        }
    }

    fun reset(format: SeriesFormat): SeriesState = SeriesState(format = format)
}
