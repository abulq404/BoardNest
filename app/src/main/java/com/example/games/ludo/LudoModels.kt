package com.example.games.ludo

import com.example.core.engine.GameMove
import com.example.core.engine.GameState
import com.example.core.engine.PlayerSeat
import com.example.core.engine.TurnPhase
import kotlinx.serialization.Serializable

/**
 * Classic 15x15 Ludo grid coordinate (row 0..14, col 0..14).
 */
@Serializable
data class GridCoord(val row: Int, val col: Int)

@Serializable
data class LudoRules(
    val exitOnOneOrSix: Boolean = false,       // default: 6 only
    val tripleSixCancelsAllThree: Boolean = false, // default: cancels 3rd six only
    val bonusRollOnCut: Boolean = true,
    val bonusRollOnHome: Boolean = true,
    val mustCutBeforeHomeLane: Boolean = false,
    val blockadeEnabled: Boolean = true,       // Jora / pair blocks opponents
    val ownTokensCanPassOwnBlock: Boolean = true,
) {
    companion object {
        const val FLAG_EXIT_ONE_OR_SIX = "ludo_exit_one_or_six"
        const val FLAG_CANCEL_STREAK = "ludo_cancel_streak"
        const val FLAG_MUST_CUT = "ludo_must_cut"
        const val FLAG_BLOCKADE = "ludo_blockade"

        fun fromFlags(flags: Map<String, Boolean>): LudoRules = LudoRules(
            exitOnOneOrSix = flags[FLAG_EXIT_ONE_OR_SIX] ?: false,
            tripleSixCancelsAllThree = flags[FLAG_CANCEL_STREAK] ?: false,
            mustCutBeforeHomeLane = flags[FLAG_MUST_CUT] ?: false,
            blockadeEnabled = flags[FLAG_BLOCKADE] ?: true,
        )
    }
}

@Serializable
sealed interface LudoMove : GameMove {
    @Serializable
    data object RollDie : LudoMove

    @Serializable
    data class MoveToken(val tokenIndex: Int) : LudoMove

    @Serializable
    data object SkipTurn : LudoMove
}

@Serializable
data class LudoDiceAudit(
    val turnSeq: Long,
    val commitmentHex: String,
    val roll: Int,
    val nonceHex: String,
    val verified: Boolean,
)

@Serializable
data class LudoHistorySnapshot(
    val tokenProgress: List<List<Int>>,
    val hasCutBySeat: List<Boolean>,
    val capturesBySeat: List<Int>,
    val currentSeatIndex: Int,
    val turnNumber: Int,
    val phase: TurnPhase,
    val currentRoll: Int?,
    val consecutiveSixes: Int,
    val streakSnapshotProgress: List<List<Int>>?,
    val streakSnapshotHasCut: List<Boolean>? = null,
    val lastMovedSeat: Int?,
    val lastMovedToken: Int?,
    val statusCode: String?,
)

@Serializable
data class LudoState(
    val seats: List<PlayerSeat>,
    /**
     * Corner assignment on the 15x15 cross board:
     * 0 = top-left (Coral, start track 0)
     * 1 = top-right (Emerald, start track 13)
     * 2 = bottom-right (Gold, start track 26)
     * 3 = bottom-left (Sky, start track 39)
     *
     * Seat 0 (Human / You) always starts at Bottom-Left (3).
     * 2-player seating uses opposite corners [3, 1] (Bottom-Left vs Top-Right).
     * 3-player seating uses [3, 0, 1] clockwise from Bottom-Left.
     * 4-player seating uses [3, 0, 1, 2] clockwise from Bottom-Left.
     */
    val seatCorners: List<Int>,
    /**
     * Relative progress per seat, 4 tokens each:
     * -1 = yard, 0..50 = shared outer track, 51..55 = coloured home lane, 56 = Home center.
     */
    val tokenProgress: List<List<Int>>,
    val hasCutBySeat: List<Boolean>,
    val capturesBySeat: List<Int>,
    val rules: LudoRules,
    override val currentSeatIndex: Int,
    override val turnNumber: Int,
    override val phase: TurnPhase,
    val currentRoll: Int? = null,
    val consecutiveSixes: Int = 0,
    val streakSnapshotProgress: List<List<Int>>? = null,
    val streakSnapshotHasCut: List<Boolean>? = null,
    val lastMovedSeat: Int? = null,
    val lastMovedToken: Int? = null,
    val statusCode: String? = null, // "NO_MOVES", "TRIPLE_SIX", "CAPTURED", "HOME", etc.
    val diceAudits: List<LudoDiceAudit> = emptyList(),
    val history: List<LudoHistorySnapshot> = emptyList(),
    override val turnDeadlineMs: Long = 0L,
    override val timeRemainingSec: Int = 0,
) : GameState {

    fun homeCount(seatIndex: Int): Int =
        tokenProgress.getOrNull(seatIndex)?.count { it == HOME_PROGRESS } ?: 0

    fun outerTrackIndex(seatIndex: Int, relativeProgress: Int): Int {
        val corner = seatCorners[seatIndex]
        val start = START_INDICES[corner]
        return (start + relativeProgress) % TRACK_LENGTH
    }

    fun tokenCoord(seatIndex: Int, tokenIndex: Int): GridCoord {
        val corner = seatCorners[seatIndex]
        val p = tokenProgress[seatIndex][tokenIndex]
        return coordinateForProgress(corner, tokenIndex, p)
    }

    fun verifiedRollCount(): Int = diceAudits.count { it.verified }
    fun totalRollCount(): Int = diceAudits.size

    fun canonicalBoardString(): String = buildString {
        append(seatCorners.joinToString(",")).append('|')
        append(currentSeatIndex).append('|')
        append(turnNumber).append('|')
        append(phase.name).append('|')
        append(currentRoll ?: -1).append('|')
        append(consecutiveSixes).append('|')
        tokenProgress.forEach { list ->
            append(list.joinToString(",")).append(';')
        }
        append('|').append(capturesBySeat.joinToString(","))
    }

    companion object {
        const val TRACK_LENGTH = 52
        const val HOME_PROGRESS = 56
        const val TOKENS_PER_SEAT = 4

        // Clockwise start squares on the 52-square outer track
        // Corner 0 (top-left, Coral): 0 -> (6,1)
        // Corner 1 (top-right, Emerald): 13 -> (1,8)
        // Corner 2 (bottom-right, Gold): 26 -> (8,13)
        // Corner 3 (bottom-left, Sky): 39 -> (13,6)
        val START_INDICES = listOf(0, 13, 26, 39)
        val SAFE_STAR_INDICES = setOf(0, 8, 13, 21, 26, 34, 39, 47)

        /**
         * Exact 52-square clockwise outer track around the 15x15 cross board.
         */
        val OUTER_TRACK: List<GridCoord> = listOf(
            // Arm 0 (top-left horizontal going right, row 6)
            GridCoord(6, 1), GridCoord(6, 2), GridCoord(6, 3), GridCoord(6, 4), GridCoord(6, 5),
            // Top arm left column going up (col 6)
            GridCoord(5, 6), GridCoord(4, 6), GridCoord(3, 6), GridCoord(2, 6), GridCoord(1, 6), GridCoord(0, 6),
            // Top turn
            GridCoord(0, 7),
            // Top arm right column going down (col 8)
            GridCoord(0, 8), GridCoord(1, 8), GridCoord(2, 8), GridCoord(3, 8), GridCoord(4, 8), GridCoord(5, 8),
            // Right arm top row going right (row 6)
            GridCoord(6, 9), GridCoord(6, 10), GridCoord(6, 11), GridCoord(6, 12), GridCoord(6, 13), GridCoord(6, 14),
            // Right turn
            GridCoord(7, 14),
            // Right arm bottom row going left (row 8)
            GridCoord(8, 14), GridCoord(8, 13), GridCoord(8, 12), GridCoord(8, 11), GridCoord(8, 10), GridCoord(8, 9),
            // Bottom arm right column going down (col 8)
            GridCoord(9, 8), GridCoord(10, 8), GridCoord(11, 8), GridCoord(12, 8), GridCoord(13, 8), GridCoord(14, 8),
            // Bottom turn
            GridCoord(14, 7),
            // Bottom arm left column going up (col 6)
            GridCoord(14, 6), GridCoord(13, 6), GridCoord(12, 6), GridCoord(11, 6), GridCoord(10, 6), GridCoord(9, 6),
            // Left arm bottom row going left (row 8)
            GridCoord(8, 5), GridCoord(8, 4), GridCoord(8, 3), GridCoord(8, 2), GridCoord(8, 1), GridCoord(8, 0),
            // Left turn back to start
            GridCoord(7, 0),
            GridCoord(6, 0),
        )

        val HOME_LANES: Map<Int, List<GridCoord>> = mapOf(
            // Corner 0 (left horizontal center row 7 -> right)
            0 to listOf(GridCoord(7, 1), GridCoord(7, 2), GridCoord(7, 3), GridCoord(7, 4), GridCoord(7, 5)),
            // Corner 1 (top vertical center col 7 -> down)
            1 to listOf(GridCoord(1, 7), GridCoord(2, 7), GridCoord(3, 7), GridCoord(4, 7), GridCoord(5, 7)),
            // Corner 2 (right horizontal center row 7 -> left)
            2 to listOf(GridCoord(7, 13), GridCoord(7, 12), GridCoord(7, 11), GridCoord(7, 10), GridCoord(7, 9)),
            // Corner 3 (bottom vertical center col 7 -> up)
            3 to listOf(GridCoord(13, 7), GridCoord(12, 7), GridCoord(11, 7), GridCoord(10, 7), GridCoord(9, 7)),
        )

        // Yard slot coordinates (fractional board coordinates centered cleanly inside each 6x6 yard)
        val YARD_SLOTS: Map<Int, List<Pair<Float, Float>>> = mapOf(
            0 to listOf(1.6f to 1.6f, 1.6f to 3.4f, 3.4f to 1.6f, 3.4f to 3.4f),
            1 to listOf(1.6f to 10.6f, 1.6f to 12.4f, 3.4f to 10.6f, 3.4f to 12.4f),
            2 to listOf(10.6f to 10.6f, 10.6f to 12.4f, 12.4f to 10.6f, 12.4f to 12.4f),
            3 to listOf(10.6f to 1.6f, 10.6f to 3.4f, 12.4f to 1.6f, 12.4f to 3.4f),
        )

        // Final finished home triangle positions near center (7.5, 7.5)
        val HOME_CENTER_SLOTS: Map<Int, List<Pair<Float, Float>>> = mapOf(
            0 to listOf(6.6f to 6.5f, 6.6f to 6.95f, 7.0f to 6.5f, 7.0f to 6.95f),
            1 to listOf(6.5f to 7.95f, 6.5f to 8.4f, 6.95f to 7.95f, 6.95f to 8.4f),
            2 to listOf(8.0f to 7.95f, 8.0f to 8.4f, 8.4f to 7.95f, 8.4f to 8.4f),
            3 to listOf(8.0f to 6.5f, 8.0f to 6.95f, 8.4f to 6.5f, 8.4f to 6.95f),
        )

        /**
         * Corner colors matching BoardNest palette:
         * 0 = Coral (#D96B59), 1 = Emerald (#4FA883), 2 = Gold (#E2BE78), 3 = Sky (#5C9AD2)
         * SeatColors array index mapping: [0]=Coral, [1]=Sky, [2]=Emerald, [3]=Gold
         */
        fun paletteColorIndexForCorner(corner: Int): Int = when (corner) {
            0 -> 0 // Coral
            1 -> 2 // Emerald
            2 -> 3 // Gold
            3 -> 1 // Sky
            else -> 0
        }

        fun cornersForPlayerCount(count: Int): List<Int> = when (count) {
            2 -> listOf(3, 1)          // Bottom-Left (You) vs Top-Right (Opponent)
            3 -> listOf(3, 0, 1)       // Clockwise from Bottom-Left
            else -> listOf(3, 0, 1, 2) // Clockwise from Bottom-Left
        }

        /**
         * Number of 90-degree clockwise rotations needed to place [localCorner]
         * visually at Bottom-Left (corner 3) on the local player's device.
         */
        fun rotationStepsToBottomLeft(localCorner: Int): Int = (3 - localCorner.mod(4) + 4) % 4

        /**
         * Maps a logical board corner (0..3) to its visual screen corner (0..3)
         * after rotating clockwise by [rotationStepsCW] quarter-turns.
         */
        fun visualCorner(logicalCorner: Int, rotationStepsCW: Int): Int =
            (logicalCorner + rotationStepsCW.mod(4)) % 4

        /**
         * Inverse mapping: finds which logical corner occupies [visualCorner].
         */
        fun logicalCornerForVisual(visualCorner: Int, rotationStepsCW: Int): Int =
            (visualCorner - rotationStepsCW.mod(4) + 4) % 4

        /**
         * Rotates a continuous board coordinate (row, col) in [0, 15] around the board center (7.5, 7.5)
         * by [stepsCW] clockwise quarter-turns. Used identically for Canvas drawing and hit-testing.
         */
        fun rotateBoardPointCW(row: Float, col: Float, stepsCW: Int): Pair<Float, Float> = when (stepsCW.mod(4)) {
            1 -> col to (15f - row)
            2 -> (15f - row) to (15f - col)
            3 -> (15f - col) to row
            else -> row to col
        }

        /**
         * Rotates a discrete 15x15 grid cell coordinate (0..14) clockwise by [stepsCW] quarter-turns.
         */
        fun rotateGridCoordCW(coord: GridCoord, stepsCW: Int): GridCoord = when (stepsCW.mod(4)) {
            1 -> GridCoord(coord.col, 14 - coord.row)
            2 -> GridCoord(14 - coord.row, 14 - coord.col)
            3 -> GridCoord(14 - coord.col, coord.row)
            else -> coord
        }

        fun coordinateForProgress(corner: Int, tokenIndex: Int, progress: Int): GridCoord = when {
            progress < 0 -> GridCoord(-1, -1)
            progress in 0..50 -> OUTER_TRACK[(START_INDICES[corner] + progress) % TRACK_LENGTH]
            progress in 51..55 -> HOME_LANES[corner]!![progress - 51]
            else -> GridCoord(7, 7)
        }
    }
}
