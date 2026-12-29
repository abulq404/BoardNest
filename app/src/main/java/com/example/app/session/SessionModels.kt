package com.example.app.session

import com.example.core.engine.Difficulty
import com.example.core.engine.GameId
import com.example.core.engine.GameOutcome
import com.example.core.engine.MatchMode
import com.example.core.engine.RuleConfig
import com.example.games.carrom.CarromShotPlayback
import com.example.games.carrom.CarromState
import com.example.games.chess.ChessState
import com.example.games.dots.DotsState
import com.example.games.ludo.GridCoord
import com.example.games.ludo.LudoState
import com.example.games.shologuti.SholoGutiState
import com.example.games.tictactoe.TicTacToeEngine
import com.example.games.tictactoe.TicTacToeState

data class DotsSessionUiState(
    val state: DotsState? = null,
    val mode: MatchMode = MatchMode.COMPUTER,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val rules: RuleConfig = RuleConfig(),
    val outcome: GameOutcome? = null,
    val canUndo: Boolean = false,
    val isAiThinking: Boolean = false,
    val bonusBannerVisible: Boolean = false,
    val turnTimeRemainingSec: Int = 0,
    val turnTimeTotalSec: Int = 0,
    val turnDeadlineMs: Long = 0L,
    val timeoutCountBySeat: Map<Int, Int> = emptyMap(),
    val toastMessageKey: String? = null,
    val seq: Long = 0L,
) {
    val movesMade: Int
        get() = state?.claimedEdgeCount() ?: 0
}

data class CapturedTokenAnim(
    val seatIndex: Int,
    val corner: Int,
    val tokenIndex: Int,
    val fromCoord: GridCoord,
)

data class LudoMoveAnimation(
    val id: Long,
    val seatIndex: Int,
    val corner: Int,
    val tokenIndex: Int,
    val fromYard: Boolean,
    val toHome: Boolean,
    val path: List<GridCoord>,
    val capturedVictims: List<CapturedTokenAnim> = emptyList(),
)

data class LudoSessionUiState(
    val state: LudoState? = null,
    val mode: MatchMode = MatchMode.COMPUTER,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val rules: RuleConfig = RuleConfig(),
    val outcome: GameOutcome? = null,
    val canUndo: Boolean = false,
    val isAiThinking: Boolean = false,
    val isRolling: Boolean = false,
    val isAnimatingToken: Boolean = false,
    val rollTriggerKey: Int = 0,
    val dieDisplayValue: Int = 6,
    val activeMoveAnim: LudoMoveAnimation? = null,
    val bannerCode: String? = null, // "NO_MOVES", "TRIPLE_SIX", "CAPTURED", "HOME", "BONUS_TURN"
    val turnTimeRemainingSec: Int = 0,
    val turnTimeTotalSec: Int = 0,
    val turnDeadlineMs: Long = 0L,
    val timeoutCountBySeat: Map<Int, Int> = emptyMap(),
    val toastMessageKey: String? = null,
    val seq: Long = 0L,
) {
    val movesMade: Int
        get() = state?.totalRollCount() ?: 0
}

data class SholoSessionUiState(
    val state: SholoGutiState? = null,
    val mode: MatchMode = MatchMode.COMPUTER,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val rules: RuleConfig = RuleConfig(),
    val outcome: GameOutcome? = null,
    val canUndo: Boolean = false,
    val isAiThinking: Boolean = false,
    val isAnimatingJump: Boolean = false,
    val selectedNodeId: Int? = null,
    val turnTimeRemainingSec: Int = 0,
    val turnTimeTotalSec: Int = 0,
    val turnDeadlineMs: Long = 0L,
    val timeoutCountBySeat: Map<Int, Int> = emptyMap(),
    val toastMessageKey: String? = null,
    val seq: Long = 0L,
) {
    val movesMade: Int
        get() = state?.history?.size ?: 0

    val canEndChain: Boolean
        get() = state != null && !state.rules.forcedCapture && state.activeChainNodeId != null && outcome == null
}

data class CarromAiAimPreview(
    val seatIndex: Int,
    val baselinePos: Double,
    val dirX: Double,
    val dirY: Double,
    val power: Double,
)

data class CarromSessionUiState(
    val state: CarromState? = null,
    val mode: MatchMode = MatchMode.COMPUTER,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val rules: RuleConfig = RuleConfig(),
    val outcome: GameOutcome? = null,
    val isAiThinking: Boolean = false,
    val isAnimatingShot: Boolean = false,
    val activePlayback: CarromShotPlayback? = null,
    val lockedShooterSeat: Int? = null,
    val aiAimPreview: CarromAiAimPreview? = null,
    val turnTimeRemainingSec: Int = 30,
    val turnTimeTotalSec: Int = 30,
    val turnDeadlineMs: Long = 0L,
    val timeoutCountBySeat: Map<Int, Int> = emptyMap(),
    val toastMessageKey: String? = null,
    val seq: Long = 0L,
) {
    val movesMade: Int
        get() = state?.lastShotSeq ?: 0
}

data class ChessSessionUiState(
    val state: ChessState? = null,
    val mode: MatchMode = MatchMode.COMPUTER,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val rules: RuleConfig = RuleConfig(),
    val outcome: GameOutcome? = null,
    val isAiThinking: Boolean = false,
    val selectedSquare: Int? = null,
    val pendingPromotionFrom: Int? = null,
    val pendingPromotionTo: Int? = null,
    val turnTimeRemainingSec: Int = 0,
    val toastMessageKey: String? = null,
    val seq: Long = 0L,
) {
    val movesMade: Int
        get() = state?.let { it.turnNumber - 1 } ?: 0
}

data class TicTacToeSessionUiState(
    val state: TicTacToeState? = null,
    val mode: MatchMode = MatchMode.COMPUTER,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val rules: RuleConfig = RuleConfig(),
    val outcome: GameOutcome? = null,
    val isAiThinking: Boolean = false,
    val turnTimeRemainingSec: Int = TicTacToeEngine.TURN_DURATION_SECONDS,
    val turnTimeTotalSec: Int = TicTacToeEngine.TURN_DURATION_SECONDS,
    val turnDeadlineMs: Long = 0L,
    val toastMessageKey: String? = null,
    val seq: Long = 0L,
) {
    val movesMade: Int
        get() = state?.let { it.turnNumber - 1 } ?: 0
}

data class ActiveResultSummary(
    val gameId: GameId,
    val outcome: GameOutcome,
    val turns: Int,
    val winnerName: String,
    val winnerColorIndex: Int,
    val winnerSeatIndex: Int,
    val humanWon: Boolean,
    val primaryStatLabelKey: String,
    val primaryStatValue: String,
    val secondaryStatLabelKey: String,
    val secondaryStatValue: String,
    val boardLabel: String? = null,
    val verifiedRolls: Int? = null,
    val totalRolls: Int? = null,
)
