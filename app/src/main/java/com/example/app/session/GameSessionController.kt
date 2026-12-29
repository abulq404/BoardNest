package com.example.app.session

import com.example.ai.CarromAi
import com.example.ai.ChessAi
import com.example.ai.DotsAndBoxesAi
import com.example.ai.LudoAi
import com.example.ai.SholoGutiAi
import com.example.ai.TicTacToeAi
import com.example.core.engine.Difficulty
import com.example.core.engine.GameId
import com.example.core.engine.GameOutcome
import com.example.core.engine.GameSnapshot
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import com.example.data.BoardNestRepository
import com.example.data.MatchRecord
import com.example.feedback.FeedbackManager
import com.example.games.carrom.CarromEngine
import com.example.games.carrom.CarromMove
import com.example.games.carrom.CarromPreset
import com.example.games.carrom.CarromState
import com.example.games.chess.ChessColor
import com.example.games.chess.ChessEngine
import com.example.games.chess.ChessHitTester
import com.example.games.chess.ChessMove
import com.example.games.chess.ChessPieceType
import com.example.games.chess.ChessState
import com.example.games.dots.DotsAndBoxesEngine
import com.example.games.dots.DotsEdgeMove
import com.example.games.dots.DotsState
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoMove
import com.example.games.ludo.LudoState
import com.example.games.shologuti.SholoGutiEngine
import com.example.games.shologuti.SholoGutiHitTester
import com.example.games.shologuti.SholoGutiMove
import com.example.games.shologuti.SholoGutiState
import com.example.games.tictactoe.TicTacToeEngine
import com.example.games.tictactoe.TicTacToeMove
import com.example.games.tictactoe.TicTacToeState
import com.example.games.tictactoe.TicTacToeVariant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameSessionController(
    private val repository: BoardNestRepository,
    private val feedback: FeedbackManager,
    private val scope: CoroutineScope,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val dotsEngine = DotsAndBoxesEngine()
    private val dotsAi = DotsAndBoxesAi(dotsEngine)

    val ludoEngine = LudoEngine()
    private val ludoAi = LudoAi(ludoEngine)

    val sholoEngine = SholoGutiEngine()
    private val sholoAi = SholoGutiAi(sholoEngine)

    val carromEngine = CarromEngine()
    private val carromAi = CarromAi(carromEngine)

    val chessEngine = ChessEngine()
    private val chessAi = ChessAi(chessEngine)

    val ticTacToeEngine = TicTacToeEngine()
    private val ticTacToeAi = TicTacToeAi(ticTacToeEngine)

    private val _activeGameId = MutableStateFlow<GameId?>(null)
    val activeGameId: StateFlow<GameId?> = _activeGameId.asStateFlow()

    private val _session = MutableStateFlow(DotsSessionUiState())
    val session: StateFlow<DotsSessionUiState> = _session.asStateFlow()

    private val _ludoSession = MutableStateFlow(LudoSessionUiState())
    val ludoSession: StateFlow<LudoSessionUiState> = _ludoSession.asStateFlow()

    private val _sholoSession = MutableStateFlow(SholoSessionUiState())
    val sholoSession: StateFlow<SholoSessionUiState> = _sholoSession.asStateFlow()

    private val _carromSession = MutableStateFlow(CarromSessionUiState())
    val carromSession: StateFlow<CarromSessionUiState> = _carromSession.asStateFlow()

    private val _chessSession = MutableStateFlow(ChessSessionUiState())
    val chessSession: StateFlow<ChessSessionUiState> = _chessSession.asStateFlow()

    private val _ticTacToeSession = MutableStateFlow(TicTacToeSessionUiState())
    val ticTacToeSession: StateFlow<TicTacToeSessionUiState> = _ticTacToeSession.asStateFlow()

    private var ticTacToeNextFirstSeat: Int = 0
    private var ticTacToeCumulativeScores: List<Int> = listOf(0, 0)

    private val _lastResult = MutableStateFlow<ActiveResultSummary?>(null)
    val lastResult: StateFlow<ActiveResultSummary?> = _lastResult.asStateFlow()

    private var aiJob: Job? = null
    private var bannerJob: Job? = null
    private var autoSkipJob: Job? = null
    private var rollAnimJob: Job? = null
    private var timerJob: Job? = null
    private var toastJob: Job? = null
    private var isPaused: Boolean = false
    private var isBackgrounded: Boolean = false
    private var skipAutoSaveOnExit: Boolean = false
    private var lastAcceptedMoveAtMs: Long = 0L

    private var pausedTimerGameId: GameId? = null
    private var pausedTimerSeq: Long = -1L
    private var pausedTimerRemainingMs: Long = 0L
    private var pausedTimerTotalSec: Int = 0

    private val isSuspended: Boolean
        get() = isPaused || isBackgrounded

    companion object {
        const val POST_MOVE_DEBOUNCE_MS = 180L
        const val LUDO_TURN_SECONDS = 30
        const val DOTS_TURN_SECONDS = 20
        const val SHOLO_TURN_SECONDS = 30
        const val CARROM_TURN_SECONDS = 30
        const val TTT_TURN_SECONDS = TicTacToeEngine.TURN_DURATION_SECONDS
        const val AUTO_MOVE_TOAST_MS = 1600L
        const val TOAST_TIME_UP = "TIME_UP_AUTO_MOVE"
        const val TIMER_TICK_MS = 200L
    }

    private fun cancelJobs() {
        aiJob?.cancel()
        bannerJob?.cancel()
        autoSkipJob?.cancel()
        rollAnimJob?.cancel()
        timerJob?.cancel()
    }

    private fun clearPausedTimer() {
        pausedTimerGameId = null
        pausedTimerSeq = -1L
        pausedTimerRemainingMs = 0L
        pausedTimerTotalSec = 0
    }

    private fun cancelAndClearTimerDisplay(gameId: GameId?) {
        timerJob?.cancel()
        clearPausedTimer()
        when (gameId) {
            GameId.DOTS_AND_BOXES -> _session.value = _session.value.copy(
                turnTimeRemainingSec = 0,
                turnTimeTotalSec = 0,
                turnDeadlineMs = 0L,
                state = _session.value.state?.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            )
            GameId.LUDO -> _ludoSession.value = _ludoSession.value.copy(
                turnTimeRemainingSec = 0,
                turnTimeTotalSec = 0,
                turnDeadlineMs = 0L,
                state = _ludoSession.value.state?.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            )
            GameId.SHOLO_GUTI -> _sholoSession.value = _sholoSession.value.copy(
                turnTimeRemainingSec = 0,
                turnTimeTotalSec = 0,
                turnDeadlineMs = 0L,
                state = _sholoSession.value.state?.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            )
            GameId.CARROM -> _carromSession.value = _carromSession.value.copy(
                turnTimeRemainingSec = 0,
                turnTimeTotalSec = 0,
                turnDeadlineMs = 0L,
                state = _carromSession.value.state?.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            )
            GameId.CHESS -> Unit
            GameId.TIC_TAC_TOE -> _ticTacToeSession.value = _ticTacToeSession.value.copy(
                turnTimeRemainingSec = 0,
                turnTimeTotalSec = 0,
                turnDeadlineMs = 0L,
                state = _ticTacToeSession.value.state?.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            )
            else -> Unit
        }
    }

    private fun showAutoMoveToast(gameId: GameId) {
        toastJob?.cancel()
        when (gameId) {
            GameId.DOTS_AND_BOXES -> _session.value = _session.value.copy(toastMessageKey = TOAST_TIME_UP)
            GameId.LUDO -> _ludoSession.value = _ludoSession.value.copy(toastMessageKey = TOAST_TIME_UP)
            GameId.SHOLO_GUTI -> _sholoSession.value = _sholoSession.value.copy(toastMessageKey = TOAST_TIME_UP)
            GameId.CARROM -> _carromSession.value = _carromSession.value.copy(toastMessageKey = TOAST_TIME_UP)
            GameId.CHESS -> _chessSession.value = _chessSession.value.copy(toastMessageKey = TOAST_TIME_UP)
            GameId.TIC_TAC_TOE -> _ticTacToeSession.value = _ticTacToeSession.value.copy(toastMessageKey = TOAST_TIME_UP)
            else -> Unit
        }
        toastJob = scope.launch {
            delay(AUTO_MOVE_TOAST_MS)
            when (gameId) {
                GameId.DOTS_AND_BOXES -> if (_session.value.toastMessageKey == TOAST_TIME_UP) {
                    _session.value = _session.value.copy(toastMessageKey = null)
                }
                GameId.LUDO -> if (_ludoSession.value.toastMessageKey == TOAST_TIME_UP) {
                    _ludoSession.value = _ludoSession.value.copy(toastMessageKey = null)
                }
                GameId.SHOLO_GUTI -> if (_sholoSession.value.toastMessageKey == TOAST_TIME_UP) {
                    _sholoSession.value = _sholoSession.value.copy(toastMessageKey = null)
                }
                GameId.CARROM -> if (_carromSession.value.toastMessageKey == TOAST_TIME_UP) {
                    _carromSession.value = _carromSession.value.copy(toastMessageKey = null)
                }
                GameId.CHESS -> if (_chessSession.value.toastMessageKey == TOAST_TIME_UP) {
                    _chessSession.value = _chessSession.value.copy(toastMessageKey = null)
                }
                GameId.TIC_TAC_TOE -> if (_ticTacToeSession.value.toastMessageKey == TOAST_TIME_UP) {
                    _ticTacToeSession.value = _ticTacToeSession.value.copy(toastMessageKey = null)
                }
                else -> Unit
            }
        }
    }

    private fun startTurnTimer(
        gameId: GameId,
        expectedSeq: Long,
        totalSec: Int,
        durationMs: Long = totalSec * 1000L,
    ) {
        timerJob?.cancel()
        clearPausedTimer()
        if (isSuspended || durationMs <= 0L) return

        val deadlineMs = clockMs() + durationMs
        val initialRemainingSec = kotlin.math.ceil(durationMs / 1000.0).toInt().coerceIn(1, totalSec)

        applyTimerSnapshot(gameId, expectedSeq, initialRemainingSec, totalSec, deadlineMs)

        timerJob = scope.launch {
            var lastShownSec = initialRemainingSec
            while (true) {
                val now = clockMs()
                val remainingMs = deadlineMs - now
                if (remainingMs <= 0L) {
                    applyTimerSnapshot(gameId, expectedSeq, 0, totalSec, deadlineMs)
                    onTurnTimerExpired(gameId, expectedSeq)
                    return@launch
                }
                val sec = kotlin.math.ceil(remainingMs / 1000.0).toInt().coerceIn(1, totalSec)
                if (sec != lastShownSec) {
                    lastShownSec = sec
                    applyTimerSnapshot(gameId, expectedSeq, sec, totalSec, deadlineMs)
                }
                delay(minOf(TIMER_TICK_MS, remainingMs))
            }
        }
    }

    private fun applyTimerSnapshot(
        gameId: GameId,
        expectedSeq: Long,
        remainingSec: Int,
        totalSec: Int,
        deadlineMs: Long,
    ) {
        when (gameId) {
            GameId.DOTS_AND_BOXES -> {
                val cur = _session.value
                if (cur.seq != expectedSeq || cur.outcome != null) return
                _session.value = cur.copy(
                    turnTimeRemainingSec = remainingSec,
                    turnTimeTotalSec = totalSec,
                    turnDeadlineMs = deadlineMs,
                    state = cur.state?.copy(turnDeadlineMs = deadlineMs, timeRemainingSec = remainingSec),
                )
            }
            GameId.LUDO -> {
                val cur = _ludoSession.value
                if (cur.seq != expectedSeq || cur.outcome != null) return
                _ludoSession.value = cur.copy(
                    turnTimeRemainingSec = remainingSec,
                    turnTimeTotalSec = totalSec,
                    turnDeadlineMs = deadlineMs,
                    state = cur.state?.copy(turnDeadlineMs = deadlineMs, timeRemainingSec = remainingSec),
                )
            }
            GameId.SHOLO_GUTI -> {
                val cur = _sholoSession.value
                if (cur.seq != expectedSeq || cur.outcome != null) return
                _sholoSession.value = cur.copy(
                    turnTimeRemainingSec = remainingSec,
                    turnTimeTotalSec = totalSec,
                    turnDeadlineMs = deadlineMs,
                    state = cur.state?.copy(turnDeadlineMs = deadlineMs, timeRemainingSec = remainingSec),
                )
            }
            GameId.CARROM -> {
                val cur = _carromSession.value
                if (cur.seq != expectedSeq || cur.outcome != null) return
                _carromSession.value = cur.copy(
                    turnTimeRemainingSec = remainingSec,
                    turnTimeTotalSec = totalSec,
                    turnDeadlineMs = deadlineMs,
                    state = cur.state?.copy(turnDeadlineMs = deadlineMs, timeRemainingSec = remainingSec),
                )
            }
            GameId.TIC_TAC_TOE -> {
                val cur = _ticTacToeSession.value
                if (cur.seq != expectedSeq || cur.outcome != null) return
                _ticTacToeSession.value = cur.copy(
                    turnTimeRemainingSec = remainingSec,
                    turnTimeTotalSec = totalSec,
                    turnDeadlineMs = deadlineMs,
                    state = cur.state?.copy(turnDeadlineMs = deadlineMs, timeRemainingSec = remainingSec),
                )
            }
            else -> Unit
        }
    }

    private fun captureTimerForSuspend() {
        val gameId = _activeGameId.value ?: return
        val now = clockMs()
        when (gameId) {
            GameId.DOTS_AND_BOXES -> {
                val cur = _session.value
                if (cur.outcome == null && cur.turnDeadlineMs > 0L && cur.turnTimeTotalSec > 0) {
                    pausedTimerGameId = gameId
                    pausedTimerSeq = cur.seq
                    pausedTimerTotalSec = cur.turnTimeTotalSec
                    pausedTimerRemainingMs = (cur.turnDeadlineMs - now).coerceAtLeast(1000L)
                }
            }
            GameId.LUDO -> {
                val cur = _ludoSession.value
                if (cur.outcome == null && cur.turnDeadlineMs > 0L && cur.turnTimeTotalSec > 0) {
                    pausedTimerGameId = gameId
                    pausedTimerSeq = cur.seq
                    pausedTimerTotalSec = cur.turnTimeTotalSec
                    pausedTimerRemainingMs = (cur.turnDeadlineMs - now).coerceAtLeast(1000L)
                }
            }
            GameId.SHOLO_GUTI -> {
                val cur = _sholoSession.value
                if (cur.outcome == null && cur.turnDeadlineMs > 0L && cur.turnTimeTotalSec > 0) {
                    pausedTimerGameId = gameId
                    pausedTimerSeq = cur.seq
                    pausedTimerTotalSec = cur.turnTimeTotalSec
                    pausedTimerRemainingMs = (cur.turnDeadlineMs - now).coerceAtLeast(1000L)
                }
            }
            GameId.CARROM -> {
                val cur = _carromSession.value
                if (cur.outcome == null && cur.turnDeadlineMs > 0L && cur.turnTimeTotalSec > 0) {
                    pausedTimerGameId = gameId
                    pausedTimerSeq = cur.seq
                    pausedTimerTotalSec = cur.turnTimeTotalSec
                    pausedTimerRemainingMs = (cur.turnDeadlineMs - now).coerceAtLeast(1000L)
                }
            }
            GameId.TIC_TAC_TOE -> {
                val cur = _ticTacToeSession.value
                if (cur.outcome == null && cur.turnDeadlineMs > 0L && cur.turnTimeTotalSec > 0) {
                    pausedTimerGameId = gameId
                    pausedTimerSeq = cur.seq
                    pausedTimerTotalSec = cur.turnTimeTotalSec
                    pausedTimerRemainingMs = (cur.turnDeadlineMs - now).coerceAtLeast(1000L)
                }
            }
            else -> Unit
        }
        timerJob?.cancel()
    }

    private fun resumeTurnTimerOrSchedule() {
        val gameId = _activeGameId.value ?: return
        val shouldRestore = pausedTimerGameId == gameId && pausedTimerRemainingMs > 0L && pausedTimerTotalSec > 0
        when (gameId) {
            GameId.DOTS_AND_BOXES -> {
                val cur = _session.value
                val s = cur.state ?: return
                if (cur.outcome != null) return
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return
                if (seat.kind == SeatKind.COMPUTER) {
                    scheduleDotsAiIfNeeded()
                } else if (shouldRestore && cur.seq == pausedTimerSeq) {
                    startTurnTimer(gameId, cur.seq, pausedTimerTotalSec, pausedTimerRemainingMs)
                } else {
                    startTurnTimer(gameId, cur.seq, DOTS_TURN_SECONDS)
                }
            }
            GameId.LUDO -> {
                val cur = _ludoSession.value
                val s = cur.state ?: return
                if (cur.outcome != null) return
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return
                if (s.phase == TurnPhase.WAITING_FOR_MOVE && s.statusCode == "NO_MOVES") {
                    scheduleLudoAutoSkip()
                } else if (seat.kind == SeatKind.COMPUTER) {
                    scheduleLudoAiIfNeeded()
                } else if (shouldRestore && cur.seq == pausedTimerSeq) {
                    startTurnTimer(gameId, cur.seq, pausedTimerTotalSec, pausedTimerRemainingMs)
                } else {
                    startTurnTimer(gameId, cur.seq, LUDO_TURN_SECONDS)
                }
            }
            GameId.SHOLO_GUTI -> {
                val cur = _sholoSession.value
                val s = cur.state ?: return
                if (cur.outcome != null) return
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return
                if (seat.kind == SeatKind.COMPUTER) {
                    scheduleSholoAiIfNeeded()
                } else if (shouldRestore && cur.seq == pausedTimerSeq) {
                    startTurnTimer(gameId, cur.seq, pausedTimerTotalSec, pausedTimerRemainingMs)
                } else {
                    startTurnTimer(gameId, cur.seq, SHOLO_TURN_SECONDS)
                }
            }
            GameId.CARROM -> {
                val cur = _carromSession.value
                val s = cur.state ?: return
                if (cur.outcome != null) return
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return
                if (seat.kind == SeatKind.COMPUTER) {
                    scheduleCarromAiIfNeeded()
                } else if (shouldRestore && cur.seq == pausedTimerSeq) {
                    startTurnTimer(gameId, cur.seq, pausedTimerTotalSec, pausedTimerRemainingMs)
                } else {
                    startTurnTimer(gameId, cur.seq, CARROM_TURN_SECONDS)
                }
            }
            GameId.CHESS -> {
                val cur = _chessSession.value
                val s = cur.state ?: return
                if (cur.outcome != null) return
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return
                if (seat.kind == SeatKind.COMPUTER) {
                    scheduleChessAiIfNeeded()
                } else {
                    startChessClockIfNeeded()
                }
            }
            GameId.TIC_TAC_TOE -> {
                val cur = _ticTacToeSession.value
                val s = cur.state ?: return
                if (cur.outcome != null) return
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return
                if (seat.kind == SeatKind.COMPUTER) {
                    scheduleTicTacToeAiIfNeeded()
                } else if (shouldRestore && cur.seq == pausedTimerSeq) {
                    startTurnTimer(gameId, cur.seq, pausedTimerTotalSec, pausedTimerRemainingMs)
                } else {
                    startTurnTimer(gameId, cur.seq, TTT_TURN_SECONDS)
                }
            }
            else -> Unit
        }
    }

    /**
     * Handles deterministic auto-move when a human turn timer reaches 0.
     * Public for pure JVM unit testing. Guards strictly against paused, AI,
     * finished, or stale sequence calls so double-turns can never happen.
     */
    fun onTurnTimerExpired(expectedGameId: GameId, expectedSeq: Long): Boolean {
        if (isSuspended || _activeGameId.value != expectedGameId) return false
        val now = clockMs()
        return when (expectedGameId) {
            GameId.DOTS_AND_BOXES -> {
                val cur = _session.value
                val s = cur.state ?: return false
                if (cur.seq != expectedSeq || cur.outcome != null || cur.isAiThinking) return false
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return false
                if (seat.kind != SeatKind.HUMAN) return false
                val move = dotsEngine.legalMoves(s, seat.seatIndex).firstOrNull() ?: return false
                val updatedCounts = cur.timeoutCountBySeat + (seat.seatIndex to ((cur.timeoutCountBySeat[seat.seatIndex] ?: 0) + 1))
                _session.value = cur.copy(timeoutCountBySeat = updatedCounts)
                feedback.playBlockedTick()
                commitDotsMove(seat.seatIndex, move, now)
                showAutoMoveToast(GameId.DOTS_AND_BOXES)
                true
            }
            GameId.LUDO -> {
                val cur = _ludoSession.value
                val s = cur.state ?: return false
                if (cur.seq != expectedSeq || cur.outcome != null || cur.isAiThinking || cur.isRolling || cur.isAnimatingToken) return false
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return false
                if (seat.kind != SeatKind.HUMAN) return false
                val move: LudoMove = when (s.phase) {
                    TurnPhase.WAITING_FOR_ROLL -> LudoMove.RollDie
                    TurnPhase.WAITING_FOR_MOVE -> {
                        if (s.statusCode == "NO_MOVES") LudoMove.SkipTurn
                        else ludoEngine.legalMoves(s, seat.seatIndex).firstOrNull() ?: return false
                    }
                    else -> return false
                }
                val updatedCounts = cur.timeoutCountBySeat + (seat.seatIndex to ((cur.timeoutCountBySeat[seat.seatIndex] ?: 0) + 1))
                _ludoSession.value = cur.copy(timeoutCountBySeat = updatedCounts)
                feedback.playBlockedTick()
                commitLudoMove(seat.seatIndex, move, now)
                showAutoMoveToast(GameId.LUDO)
                true
            }
            GameId.SHOLO_GUTI -> {
                val cur = _sholoSession.value
                val s = cur.state ?: return false
                if (cur.seq != expectedSeq || cur.outcome != null || cur.isAiThinking || cur.isAnimatingJump) return false
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return false
                if (seat.kind != SeatKind.HUMAN) return false
                val move: SholoGutiMove = if (s.activeChainNodeId != null && !s.rules.forcedCapture) {
                    SholoGutiMove.EndChain
                } else {
                    sholoEngine.legalMoves(s, seat.seatIndex).firstOrNull() ?: return false
                }
                val updatedCounts = cur.timeoutCountBySeat + (seat.seatIndex to ((cur.timeoutCountBySeat[seat.seatIndex] ?: 0) + 1))
                _sholoSession.value = cur.copy(timeoutCountBySeat = updatedCounts)
                feedback.playBlockedTick()
                commitSholoMove(seat.seatIndex, move, now)
                showAutoMoveToast(GameId.SHOLO_GUTI)
                true
            }
            GameId.CARROM -> {
                val cur = _carromSession.value
                val s = cur.state ?: return false
                if (cur.seq != expectedSeq || cur.outcome != null || cur.isAiThinking || cur.isAnimatingShot) return false
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return false
                if (seat.kind != SeatKind.HUMAN) return false
                val updatedCounts = cur.timeoutCountBySeat + (seat.seatIndex to ((cur.timeoutCountBySeat[seat.seatIndex] ?: 0) + 1))
                _carromSession.value = cur.copy(timeoutCountBySeat = updatedCounts)
                feedback.playBlockedTick()
                commitCarromMove(seat.seatIndex, CarromMove.TimeoutPass, now)
                showAutoMoveToast(GameId.CARROM)
                true
            }
            GameId.TIC_TAC_TOE -> {
                val cur = _ticTacToeSession.value
                val s = cur.state ?: return false
                if (cur.seq != expectedSeq || cur.outcome != null || cur.isAiThinking) return false
                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return false
                if (seat.kind != SeatKind.HUMAN) return false
                val move = TicTacToeEngine.deterministicAutoMove(s) ?: return false
                feedback.playBlockedTick()
                commitTicTacToeMove(seat.seatIndex, move, now)
                showAutoMoveToast(GameId.TIC_TAC_TOE)
                true
            }
            else -> false
        }
    }

    fun startNewMatch(
        gameId: GameId,
        seats: List<PlayerSeat>,
        mode: MatchMode,
        difficulty: Difficulty,
        rules: RuleConfig,
    ) {
        when (gameId) {
            GameId.DOTS_AND_BOXES -> startNewDotsMatch(seats, mode, difficulty, rules)
            GameId.LUDO -> startNewLudoMatch(seats, mode, difficulty, rules)
            GameId.SHOLO_GUTI -> startNewSholoMatch(seats, mode, difficulty, rules)
            GameId.CARROM -> startNewCarromMatch(seats, mode, difficulty, rules)
            GameId.CHESS -> startNewChessMatch(seats, mode, difficulty, rules)
            GameId.TIC_TAC_TOE -> startNewTicTacToeMatch(seats, mode, difficulty, rules, isRematch = false)
        }
    }

    fun startNewDotsMatch(
        seats: List<PlayerSeat>,
        mode: MatchMode,
        difficulty: Difficulty,
        rules: RuleConfig,
    ) {
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        skipAutoSaveOnExit = false
        lastAcceptedMoveAtMs = 0L
        _activeGameId.value = GameId.DOTS_AND_BOXES
        _ludoSession.value = LudoSessionUiState()
        _sholoSession.value = SholoSessionUiState()
        _ticTacToeSession.value = TicTacToeSessionUiState()
        _lastResult.value = null
        val initial = dotsEngine.initialState(seats, rules, clockMs())
        _session.value = DotsSessionUiState(
            state = initial,
            mode = mode,
            difficulty = difficulty,
            rules = rules,
            seq = 0L,
        )
        scope.launch { repository.clearSavedMatch() }
        scheduleDotsAiOrTimer()
    }

    fun startNewLudoMatch(
        seats: List<PlayerSeat>,
        mode: MatchMode,
        difficulty: Difficulty,
        rules: RuleConfig,
    ) {
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        skipAutoSaveOnExit = false
        lastAcceptedMoveAtMs = 0L
        _activeGameId.value = GameId.LUDO
        _session.value = DotsSessionUiState()
        _sholoSession.value = SholoSessionUiState()
        _ticTacToeSession.value = TicTacToeSessionUiState()
        _lastResult.value = null
        val initial = ludoEngine.initialState(seats, rules, clockMs())
        _ludoSession.value = LudoSessionUiState(
            state = initial,
            mode = mode,
            difficulty = difficulty,
            rules = rules,
            dieDisplayValue = 6,
            seq = 0L,
        )
        scope.launch { repository.clearSavedMatch() }
        scheduleLudoAiOrTimer()
    }

    fun startNewSholoMatch(
        seats: List<PlayerSeat>,
        mode: MatchMode,
        difficulty: Difficulty,
        rules: RuleConfig,
    ) {
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        skipAutoSaveOnExit = false
        lastAcceptedMoveAtMs = 0L
        _activeGameId.value = GameId.SHOLO_GUTI
        _session.value = DotsSessionUiState()
        _ludoSession.value = LudoSessionUiState()
        _ticTacToeSession.value = TicTacToeSessionUiState()
        _lastResult.value = null
        val initial = sholoEngine.initialState(seats, rules, clockMs())
        _sholoSession.value = SholoSessionUiState(
            state = initial,
            mode = mode,
            difficulty = difficulty,
            rules = rules,
            selectedNodeId = null,
            seq = 0L,
        )
        scope.launch { repository.clearSavedMatch() }
        scheduleSholoAiOrTimer()
    }

    fun startNewCarromMatch(
        seats: List<PlayerSeat>,
        mode: MatchMode,
        difficulty: Difficulty,
        rules: RuleConfig,
    ) {
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        skipAutoSaveOnExit = false
        lastAcceptedMoveAtMs = 0L
        _activeGameId.value = GameId.CARROM
        _session.value = DotsSessionUiState()
        _ludoSession.value = LudoSessionUiState()
        _sholoSession.value = SholoSessionUiState()
        _chessSession.value = ChessSessionUiState()
        _ticTacToeSession.value = TicTacToeSessionUiState()
        _lastResult.value = null
        val initial = carromEngine.initialState(seats, rules, clockMs())
        _carromSession.value = CarromSessionUiState(
            state = initial,
            mode = mode,
            difficulty = difficulty,
            rules = rules,
            turnTimeRemainingSec = CARROM_TURN_SECONDS,
            turnTimeTotalSec = CARROM_TURN_SECONDS,
            seq = 0L,
        )
        scope.launch { repository.clearSavedMatch() }
        scheduleCarromAiOrTimer()
    }

    fun startNewChessMatch(
        seats: List<PlayerSeat>,
        mode: MatchMode,
        difficulty: Difficulty,
        rules: RuleConfig,
    ) {
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        skipAutoSaveOnExit = false
        lastAcceptedMoveAtMs = 0L
        _activeGameId.value = GameId.CHESS
        _session.value = DotsSessionUiState()
        _ludoSession.value = LudoSessionUiState()
        _sholoSession.value = SholoSessionUiState()
        _carromSession.value = CarromSessionUiState()
        _ticTacToeSession.value = TicTacToeSessionUiState()
        _lastResult.value = null
        val initial = chessEngine.initialState(seats, rules, clockMs())
        _chessSession.value = ChessSessionUiState(
            state = initial,
            mode = mode,
            difficulty = difficulty,
            rules = rules,
            selectedSquare = null,
            seq = 0L,
        )
        scope.launch { repository.clearSavedMatch() }
        scheduleChessAiOrClock()
    }

    fun startNewTicTacToeMatch(
        seats: List<PlayerSeat>,
        mode: MatchMode,
        difficulty: Difficulty,
        rules: RuleConfig,
        isRematch: Boolean = false,
    ) {
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        skipAutoSaveOnExit = false
        lastAcceptedMoveAtMs = 0L
        _activeGameId.value = GameId.TIC_TAC_TOE
        _session.value = DotsSessionUiState()
        _ludoSession.value = LudoSessionUiState()
        _sholoSession.value = SholoSessionUiState()
        _carromSession.value = CarromSessionUiState()
        _chessSession.value = ChessSessionUiState()
        _lastResult.value = null

        val safeSeats = seats.take(2)
        val firstSeat: Int
        val carryScores: List<Int>
        if (isRematch) {
            firstSeat = ticTacToeNextFirstSeat
            carryScores = ticTacToeCumulativeScores
        } else {
            firstSeat = 0
            carryScores = listOf(0, 0)
            ticTacToeCumulativeScores = listOf(0, 0)
        }
        ticTacToeNextFirstSeat = 1 - firstSeat

        val variant = TicTacToeEngine.parseVariant(rules.variantPreset)
        val initial = ticTacToeEngine.initialStateWithFirstSeat(
            seats = safeSeats,
            variant = variant,
            firstSeatIndex = firstSeat,
            scores = carryScores,
        )
        _ticTacToeSession.value = TicTacToeSessionUiState(
            state = initial,
            mode = mode,
            difficulty = difficulty,
            rules = rules,
            turnTimeRemainingSec = TTT_TURN_SECONDS,
            turnTimeTotalSec = TTT_TURN_SECONDS,
            seq = 0L,
        )
        scope.launch { repository.clearSavedMatch() }
        scheduleTicTacToeAiOrTimer()
    }

    fun resumeFromSnapshot(snapshot: GameSnapshot): GameId? {
        cancelJobs()
        isPaused = false
        skipAutoSaveOnExit = false
        lastAcceptedMoveAtMs = 0L
        _lastResult.value = null
        return when (snapshot.gameId) {
            GameId.DOTS_AND_BOXES -> {
                val restored = runCatching { dotsEngine.deserialize(snapshot.serializedState) }.getOrNull() ?: return null
                val outcome = dotsEngine.isTerminal(restored)
                _activeGameId.value = GameId.DOTS_AND_BOXES
                _ludoSession.value = LudoSessionUiState()
                _sholoSession.value = SholoSessionUiState()
                _session.value = DotsSessionUiState(
                    state = restored,
                    mode = snapshot.mode,
                    difficulty = snapshot.difficulty,
                    rules = snapshot.rules,
                    outcome = outcome,
                    canUndo = dotsEngine.canUndo(restored, snapshot.mode),
                    seq = snapshot.seq,
                )
                if (outcome == null) scheduleDotsAiOrTimer()
                GameId.DOTS_AND_BOXES
            }
            GameId.LUDO -> {
                val restored = runCatching { ludoEngine.deserialize(snapshot.serializedState) }.getOrNull() ?: return null
                val outcome = ludoEngine.isTerminal(restored)
                _activeGameId.value = GameId.LUDO
                _session.value = DotsSessionUiState()
                _sholoSession.value = SholoSessionUiState()
                _ludoSession.value = LudoSessionUiState(
                    state = restored,
                    mode = snapshot.mode,
                    difficulty = snapshot.difficulty,
                    rules = snapshot.rules,
                    outcome = outcome,
                    canUndo = ludoEngine.canUndo(restored, snapshot.mode),
                    dieDisplayValue = restored.currentRoll ?: 6,
                    seq = snapshot.seq,
                )
                if (outcome == null) {
                    if (restored.phase == TurnPhase.WAITING_FOR_MOVE && restored.statusCode == "NO_MOVES") {
                        scheduleLudoAutoSkip()
                    } else {
                        scheduleLudoAiOrTimer()
                    }
                }
                GameId.LUDO
            }
            GameId.SHOLO_GUTI -> {
                val restored = runCatching { sholoEngine.deserialize(snapshot.serializedState) }.getOrNull() ?: return null
                val outcome = sholoEngine.isTerminal(restored)
                _activeGameId.value = GameId.SHOLO_GUTI
                _session.value = DotsSessionUiState()
                _ludoSession.value = LudoSessionUiState()
                _sholoSession.value = SholoSessionUiState(
                    state = restored,
                    mode = snapshot.mode,
                    difficulty = snapshot.difficulty,
                    rules = snapshot.rules,
                    outcome = outcome,
                    canUndo = sholoEngine.canUndo(restored, snapshot.mode),
                    selectedNodeId = restored.activeChainNodeId,
                    seq = snapshot.seq,
                )
                if (outcome == null) scheduleSholoAiOrTimer()
                GameId.SHOLO_GUTI
            }
            GameId.CARROM -> {
                val restored = runCatching { carromEngine.deserialize(snapshot.serializedState) }.getOrNull() ?: return null
                val outcome = carromEngine.isTerminal(restored)
                _activeGameId.value = GameId.CARROM
                _session.value = DotsSessionUiState()
                _ludoSession.value = LudoSessionUiState()
                _sholoSession.value = SholoSessionUiState()
                _chessSession.value = ChessSessionUiState()
                _carromSession.value = CarromSessionUiState(
                    state = restored,
                    mode = snapshot.mode,
                    difficulty = snapshot.difficulty,
                    rules = snapshot.rules,
                    outcome = outcome,
                    turnTimeRemainingSec = CARROM_TURN_SECONDS,
                    turnTimeTotalSec = CARROM_TURN_SECONDS,
                    seq = snapshot.seq,
                )
                if (outcome == null) scheduleCarromAiOrTimer()
                GameId.CARROM
            }
            GameId.CHESS -> {
                val restored = runCatching { chessEngine.deserialize(snapshot.serializedState) }.getOrNull() ?: return null
                val outcome = chessEngine.isTerminal(restored)
                _activeGameId.value = GameId.CHESS
                _session.value = DotsSessionUiState()
                _ludoSession.value = LudoSessionUiState()
                _sholoSession.value = SholoSessionUiState()
                _carromSession.value = CarromSessionUiState()
                _chessSession.value = ChessSessionUiState(
                    state = restored,
                    mode = snapshot.mode,
                    difficulty = snapshot.difficulty,
                    rules = snapshot.rules,
                    outcome = outcome,
                    seq = snapshot.seq,
                )
                if (outcome == null) scheduleChessAiOrClock()
                GameId.CHESS
            }
            GameId.TIC_TAC_TOE -> {
                val restored = runCatching { ticTacToeEngine.deserialize(snapshot.serializedState) }.getOrNull() ?: return null
                val outcome = ticTacToeEngine.isTerminal(restored)
                _activeGameId.value = GameId.TIC_TAC_TOE
                _session.value = DotsSessionUiState()
                _ludoSession.value = LudoSessionUiState()
                _sholoSession.value = SholoSessionUiState()
                _carromSession.value = CarromSessionUiState()
                _chessSession.value = ChessSessionUiState()
                ticTacToeCumulativeScores = listOf(restored.scores.getOrElse(0) { 0 }, restored.scores.getOrElse(1) { 0 })
                ticTacToeNextFirstSeat = 1 - restored.firstSeatIndex
                _ticTacToeSession.value = TicTacToeSessionUiState(
                    state = restored,
                    mode = snapshot.mode,
                    difficulty = snapshot.difficulty,
                    rules = snapshot.rules,
                    outcome = outcome,
                    turnTimeRemainingSec = TTT_TURN_SECONDS,
                    turnTimeTotalSec = TTT_TURN_SECONDS,
                    seq = snapshot.seq,
                )
                if (outcome == null) scheduleTicTacToeAiOrTimer()
                GameId.TIC_TAC_TOE
            }
        }
    }

    fun restartCurrentMatch(): GameId? = when (_activeGameId.value) {
        GameId.DOTS_AND_BOXES -> {
            val c = _session.value
            val s = c.state ?: return null
            startNewDotsMatch(s.seats, c.mode, c.difficulty, c.rules)
            GameId.DOTS_AND_BOXES
        }
        GameId.LUDO -> {
            val c = _ludoSession.value
            val s = c.state ?: return null
            startNewLudoMatch(s.seats, c.mode, c.difficulty, c.rules)
            GameId.LUDO
        }
        GameId.SHOLO_GUTI -> {
            val c = _sholoSession.value
            val s = c.state ?: return null
            startNewSholoMatch(s.seats, c.mode, c.difficulty, c.rules)
            GameId.SHOLO_GUTI
        }
        GameId.CARROM -> {
            val c = _carromSession.value
            val s = c.state ?: return null
            startNewCarromMatch(s.seats, c.mode, c.difficulty, c.rules)
            GameId.CARROM
        }
        GameId.CHESS -> {
            val c = _chessSession.value
            val s = c.state ?: return null
            startNewChessMatch(s.seats, c.mode, c.difficulty, c.rules)
            GameId.CHESS
        }
        GameId.TIC_TAC_TOE -> {
            val c = _ticTacToeSession.value
            val s = c.state ?: return null
            startNewTicTacToeMatch(s.seats, c.mode, c.difficulty, c.rules, isRematch = true)
            GameId.TIC_TAC_TOE
        }
        null -> null
    }

    // -------------------------------------------------------------------------
    // Dots & Boxes input
    // -------------------------------------------------------------------------
    fun onHumanEdgeTap(move: DotsEdgeMove, nowMs: Long = clockMs()) {
        val current = _session.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null || current.isAiThinking) return
        if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.HUMAN) return
        commitDotsMove(seat.seatIndex, move, nowMs)
    }

    private fun commitDotsMove(seatIndex: Int, move: DotsEdgeMove, nowMs: Long = System.currentTimeMillis()) {
        val current = _session.value
        val state = current.state ?: return
        val result = dotsEngine.applyMove(state, seatIndex, move)
        if (!result.accepted) return

        lastAcceptedMoveAtMs = nowMs
        val outcome = dotsEngine.isTerminal(result.newState)
        val nextSeq = current.seq + 1
        when {
            outcome != null -> feedback.playWin()
            result.bonusTurn -> feedback.playBoxClaimed()
            else -> feedback.playMove()
        }
        _session.value = current.copy(
            state = result.newState.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            outcome = outcome,
            canUndo = outcome == null && dotsEngine.canUndo(result.newState, current.mode),
            isAiThinking = false,
            bonusBannerVisible = result.bonusTurn && outcome == null,
            turnTimeRemainingSec = 0,
            turnTimeTotalSec = 0,
            turnDeadlineMs = 0L,
            seq = nextSeq,
        )
        timerJob?.cancel()
        clearPausedTimer()
        if (result.bonusTurn && outcome == null) {
            bannerJob?.cancel()
            bannerJob = scope.launch {
                delay(1100L)
                _session.value = _session.value.copy(bonusBannerVisible = false)
            }
        }
        if (outcome != null) {
            skipAutoSaveOnExit = true
            val humanSeat = result.newState.seats.indexOfFirst { it.kind == SeatKind.HUMAN }
            val winnerSeat = outcome.winnerSeats.firstOrNull()?.let { result.newState.seats.getOrNull(it) }
            val topScore = outcome.scores.maxOrNull() ?: 0
            val humanWon = !outcome.isDraw && humanSeat in outcome.winnerSeats
            _lastResult.value = ActiveResultSummary(
                gameId = GameId.DOTS_AND_BOXES,
                outcome = outcome,
                turns = result.newState.turnNumber - 1,
                winnerName = winnerSeat?.name ?: "",
                winnerColorIndex = winnerSeat?.colorIndex ?: 3,
                winnerSeatIndex = winnerSeat?.seatIndex ?: -1,
                humanWon = humanWon,
                primaryStatLabelKey = "boxes",
                primaryStatValue = topScore.toString(),
                secondaryStatLabelKey = "turns",
                secondaryStatValue = (result.newState.turnNumber - 1).toString(),
                boardLabel = "${result.newState.size}×${result.newState.size}",
            )
            scope.launch {
                repository.clearSavedMatch()
                val humanScore = if (humanSeat >= 0) outcome.scores.getOrElse(humanSeat) { 0 } else topScore
                repository.appendMatchRecord(
                    MatchRecord(
                        id = clockMs(),
                        gameId = GameId.DOTS_AND_BOXES,
                        mode = current.mode,
                        wonByHuman = humanWon,
                        isDraw = outcome.isDraw,
                        humanScore = humanScore,
                        topScore = topScore,
                        turns = result.newState.turnNumber - 1,
                        boardSize = result.newState.size,
                        finishedAtEpochMs = clockMs(),
                    )
                )
            }
        } else {
            persistDotsSnapshot(result.newState, current.mode, current.difficulty, current.rules, nextSeq)
            scheduleDotsAiOrTimer()
        }
    }

    private fun scheduleDotsAiOrTimer() {
        val current = _session.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind == SeatKind.COMPUTER) {
            cancelAndClearTimerDisplay(GameId.DOTS_AND_BOXES)
            scheduleDotsAiIfNeeded()
        } else {
            startTurnTimer(GameId.DOTS_AND_BOXES, current.seq, DOTS_TURN_SECONDS)
        }
    }

    private fun scheduleDotsAiIfNeeded() {
        val current = _session.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.COMPUTER) return
        aiJob?.cancel()
        aiJob = scope.launch {
            _session.value = _session.value.copy(isAiThinking = true)
            delay(460L)
            val chosen = withContext(Dispatchers.Default) {
                dotsAi.chooseMove(state, seat.seatIndex, current.difficulty)
            }
            if (!isSuspended && chosen != null) {
                commitDotsMove(seat.seatIndex, chosen)
            } else {
                _session.value = _session.value.copy(isAiThinking = false)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Ludo input
    // -------------------------------------------------------------------------
    fun onHumanLudoRoll(nowMs: Long = clockMs()) {
        val current = _ludoSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null || current.isAiThinking || current.isRolling || current.isAnimatingToken) return
        if (state.phase != TurnPhase.WAITING_FOR_ROLL) return
        if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.HUMAN) return
        performLudoRollAnimated(seat.seatIndex, nowMs)
    }

    fun onHumanLudoTokenTap(tokenIndex: Int, nowMs: Long = clockMs()) {
        val current = _ludoSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null || current.isAiThinking || current.isRolling || current.isAnimatingToken) return
        if (state.phase != TurnPhase.WAITING_FOR_MOVE) return
        if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.HUMAN) return
        commitLudoMove(seat.seatIndex, LudoMove.MoveToken(tokenIndex), nowMs)
    }

    fun onLudoDieSettled() {
        feedback.playDiceSettle()
    }

    private fun performLudoRollAnimated(seatIndex: Int, nowMs: Long = clockMs()) {
        val current = _ludoSession.value
        val state = current.state ?: return
        val result = ludoEngine.applyMove(state, seatIndex, LudoMove.RollDie)
        if (!result.accepted) return
        val authoritativeRoll = result.newState.currentRoll ?: return

        rollAnimJob?.cancel()
        timerJob?.cancel()
        rollAnimJob = scope.launch {
            _ludoSession.value = _ludoSession.value.copy(
                isRolling = true,
                rollTriggerKey = _ludoSession.value.rollTriggerKey + 1,
                dieDisplayValue = authoritativeRoll,
                bannerCode = null,
            )
            feedback.playTap()
            // Wait for 3D cube tumble (~590ms) + crisp settle bounce (~110ms)
            delay(680L)
            if (!isSuspended) {
                finalizeLudoResult(result, LudoMove.RollDie, nowMs)
            } else {
                _ludoSession.value = _ludoSession.value.copy(isRolling = false)
            }
        }
    }

    private fun commitLudoMove(seatIndex: Int, move: LudoMove, nowMs: Long = System.currentTimeMillis()) {
        val current = _ludoSession.value
        val state = current.state ?: return
        val result = ludoEngine.applyMove(state, seatIndex, move)
        if (!result.accepted) return

        if (move is LudoMove.MoveToken) {
            val oldP = state.tokenProgress[seatIndex][move.tokenIndex]
            val newP = result.newState.tokenProgress[seatIndex][move.tokenIndex]
            val corner = state.seatCorners[seatIndex]
            val path = com.example.games.ludo.LudoEngine.buildStepPath(corner, move.tokenIndex, oldP, newP)
            val victims = mutableListOf<CapturedTokenAnim>()
            for (other in state.seats.indices) {
                if (other == seatIndex) continue
                for (tIdx in 0 until com.example.games.ludo.LudoState.TOKENS_PER_SEAT) {
                    val prevOp = state.tokenProgress[other][tIdx]
                    val nextOp = result.newState.tokenProgress[other][tIdx]
                    if (prevOp >= 0 && nextOp < 0) {
                        victims.add(
                            CapturedTokenAnim(
                                seatIndex = other,
                                corner = state.seatCorners[other],
                                tokenIndex = tIdx,
                                fromCoord = state.tokenCoord(other, tIdx),
                            ),
                        )
                    }
                }
            }
            if (path.isNotEmpty()) {
                val anim = LudoMoveAnimation(
                    id = current.seq + 1,
                    seatIndex = seatIndex,
                    corner = corner,
                    tokenIndex = move.tokenIndex,
                    fromYard = oldP < 0,
                    toHome = newP == com.example.games.ludo.LudoState.HOME_PROGRESS,
                    path = path,
                    capturedVictims = victims,
                )
                timerJob?.cancel()
                rollAnimJob?.cancel()
                _ludoSession.value = current.copy(
                    isAnimatingToken = true,
                    isAiThinking = false,
                    isRolling = false,
                    activeMoveAnim = anim,
                    bannerCode = null,
                    turnTimeRemainingSec = 0,
                    turnTimeTotalSec = 0,
                    turnDeadlineMs = 0L,
                )
                rollAnimJob = scope.launch {
                    val stepMs = if (anim.fromYard) 240L else 160L
                    repeat(path.size) {
                        delay(stepMs)
                        if (!isSuspended) feedback.playWoodTick()
                    }
                    if (victims.isNotEmpty()) {
                        feedback.playBoxClaimed()
                        delay(200L + 400L) // impact flash + slide victim back to yard
                    } else if (anim.toHome) {
                        feedback.playBoxClaimed()
                        delay(240L)
                    }
                    if (!isSuspended) {
                        finalizeLudoResult(result, move, nowMs)
                    } else {
                        _ludoSession.value = _ludoSession.value.copy(
                            isAnimatingToken = false,
                            activeMoveAnim = null,
                        )
                    }
                }
                return
            }
        }
        finalizeLudoResult(result, move, nowMs)
    }

    private fun finalizeLudoResult(
        result: com.example.core.engine.MoveResult<com.example.games.ludo.LudoState>,
        move: LudoMove,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val current = _ludoSession.value
        lastAcceptedMoveAtMs = nowMs
        val newState = result.newState
        val outcome = ludoEngine.isTerminal(newState)
        val nextSeq = current.seq + 1
        val dieFace = newState.currentRoll ?: current.dieDisplayValue

        val banner = when {
            outcome != null -> null
            newState.statusCode == "TRIPLE_SIX" -> "TRIPLE_SIX"
            newState.statusCode == "NO_MOVES" -> "NO_MOVES"
            newState.statusCode == "CAPTURED" -> "CAPTURED"
            newState.statusCode == "HOME" -> "HOME"
            result.bonusTurn -> "BONUS_TURN"
            else -> null
        }

        when {
            outcome != null -> feedback.playWin()
            newState.statusCode == "TRIPLE_SIX" || newState.statusCode == "NO_MOVES" -> feedback.playBlockedTick()
            else -> Unit
        }

        _ludoSession.value = current.copy(
            state = newState.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            outcome = outcome,
            canUndo = outcome == null && ludoEngine.canUndo(newState, current.mode),
            isAiThinking = false,
            isRolling = false,
            isAnimatingToken = false,
            activeMoveAnim = null,
            dieDisplayValue = dieFace,
            bannerCode = banner,
            turnTimeRemainingSec = 0,
            turnTimeTotalSec = 0,
            turnDeadlineMs = 0L,
            seq = nextSeq,
        )
        timerJob?.cancel()
        clearPausedTimer()

        if (banner != null && banner != "NO_MOVES") {
            bannerJob?.cancel()
            bannerJob = scope.launch {
                delay(1250L)
                if (_ludoSession.value.bannerCode == banner) {
                    _ludoSession.value = _ludoSession.value.copy(bannerCode = null)
                }
            }
        }

        if (outcome != null) {
            skipAutoSaveOnExit = true
            val humanSeat = newState.seats.indexOfFirst { it.kind == SeatKind.HUMAN }
            val winnerSeat = outcome.winnerSeats.firstOrNull()?.let { newState.seats.getOrNull(it) }
            val humanWon = !outcome.isDraw && humanSeat in outcome.winnerSeats
            val winnerCaptures = winnerSeat?.let { newState.capturesBySeat.getOrElse(it.seatIndex) { 0 } } ?: 0
            _lastResult.value = ActiveResultSummary(
                gameId = GameId.LUDO,
                outcome = outcome,
                turns = newState.turnNumber - 1,
                winnerName = winnerSeat?.name ?: "",
                winnerColorIndex = winnerSeat?.colorIndex ?: 3,
                winnerSeatIndex = winnerSeat?.seatIndex ?: -1,
                humanWon = humanWon,
                primaryStatLabelKey = "captures",
                primaryStatValue = winnerCaptures.toString(),
                secondaryStatLabelKey = "turns",
                secondaryStatValue = (newState.turnNumber - 1).toString(),
                verifiedRolls = newState.verifiedRollCount(),
                totalRolls = newState.totalRollCount(),
            )
            scope.launch {
                repository.clearSavedMatch()
                repository.appendMatchRecord(
                    MatchRecord(
                        id = clockMs(),
                        gameId = GameId.LUDO,
                        mode = current.mode,
                        wonByHuman = humanWon,
                        isDraw = outcome.isDraw,
                        humanScore = if (humanSeat >= 0) newState.homeCount(humanSeat) else 0,
                        topScore = LudoState.TOKENS_PER_SEAT,
                        turns = newState.turnNumber - 1,
                        boardSize = 15,
                        finishedAtEpochMs = clockMs(),
                    )
                )
            }
        } else {
            persistLudoSnapshot(newState, current.mode, current.difficulty, current.rules, nextSeq)
            if (newState.phase == TurnPhase.WAITING_FOR_MOVE && newState.statusCode == "NO_MOVES") {
                cancelAndClearTimerDisplay(GameId.LUDO)
                scheduleLudoAutoSkip()
            } else {
                scheduleLudoAiOrTimer()
            }
        }
    }

    private fun scheduleLudoAutoSkip() {
        autoSkipJob?.cancel()
        autoSkipJob = scope.launch {
            delay(820L)
            val s = _ludoSession.value.state ?: return@launch
            if (isSuspended || _ludoSession.value.outcome != null) return@launch
            if (s.phase == TurnPhase.WAITING_FOR_MOVE && s.statusCode == "NO_MOVES") {
                commitLudoMove(s.currentSeatIndex, LudoMove.SkipTurn)
            }
        }
    }

    private fun scheduleLudoAiOrTimer() {
        val current = _ludoSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (state.phase == TurnPhase.WAITING_FOR_MOVE && state.statusCode == "NO_MOVES") {
            cancelAndClearTimerDisplay(GameId.LUDO)
            scheduleLudoAutoSkip()
            return
        }
        if (seat.kind == SeatKind.COMPUTER) {
            cancelAndClearTimerDisplay(GameId.LUDO)
            scheduleLudoAiIfNeeded()
        } else {
            // Fresh 30s both for rolling and after a roll lands in WAITING_FOR_MOVE
            startTurnTimer(GameId.LUDO, current.seq, LUDO_TURN_SECONDS)
        }
    }

    private fun scheduleLudoAiIfNeeded() {
        val current = _ludoSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.COMPUTER) return

        aiJob?.cancel()
        aiJob = scope.launch {
            _ludoSession.value = _ludoSession.value.copy(isAiThinking = true)
            when (state.phase) {
                TurnPhase.WAITING_FOR_ROLL -> {
                    delay(480L)
                    if (!isSuspended) performLudoRollAnimated(seat.seatIndex)
                }
                TurnPhase.WAITING_FOR_MOVE -> {
                    delay(520L)
                    val chosen = withContext(Dispatchers.Default) {
                        ludoAi.chooseMove(state, seat.seatIndex, current.difficulty)
                    }
                    if (!isSuspended && chosen != null) {
                        commitLudoMove(seat.seatIndex, chosen)
                    } else {
                        _ludoSession.value = _ludoSession.value.copy(isAiThinking = false)
                    }
                }
                else -> _ludoSession.value = _ludoSession.value.copy(isAiThinking = false)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Sholo Guti input
    // -------------------------------------------------------------------------
    fun onHumanSholoNodeTap(nodeId: Int, nowMs: Long = clockMs()): Boolean {
        val current = _sholoSession.value
        val state = current.state ?: return false
        if (isSuspended || current.outcome != null || current.isAiThinking) return false
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return false
        if (seat.kind != SeatKind.HUMAN) return false

        val action = SholoGutiHitTester.resolveTap(nodeId, current.selectedNodeId, state, sholoEngine)
        return when (action) {
            is SholoGutiHitTester.TapAction.SelectNode -> {
                feedback.playTap()
                _sholoSession.value = current.copy(selectedNodeId = action.nodeId)
                true
            }
            is SholoGutiHitTester.TapAction.ClearSelection -> {
                _sholoSession.value = current.copy(selectedNodeId = null)
                true
            }
            is SholoGutiHitTester.TapAction.ExecuteMove -> {
                if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return false
                commitSholoMove(seat.seatIndex, action.move, nowMs)
                true
            }
            SholoGutiHitTester.TapAction.Blocked -> {
                feedback.playBlockedTick()
                false
            }
        }
    }

    fun onHumanSholoEndChain(nowMs: Long = clockMs()) {
        val current = _sholoSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null || current.isAiThinking) return
        if (!current.canEndChain) return
        if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return
        commitSholoMove(state.currentSeatIndex, SholoGutiMove.EndChain, nowMs)
    }

    private fun commitSholoMove(seatIndex: Int, move: SholoGutiMove, nowMs: Long = clockMs()) {
        val current = _sholoSession.value
        val state = current.state ?: return
        val result = sholoEngine.applyMove(state, seatIndex, move)
        if (!result.accepted) return

        lastAcceptedMoveAtMs = nowMs
        val newState = result.newState
        val outcome = sholoEngine.isTerminal(newState)
        val nextSeq = current.seq + 1

        when {
            outcome != null -> feedback.playWin()
            move is SholoGutiMove.Capture -> feedback.playCaptureJump()
            else -> feedback.playMove()
        }

        _sholoSession.value = current.copy(
            state = newState.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            outcome = outcome,
            canUndo = outcome == null && sholoEngine.canUndo(newState, current.mode),
            isAiThinking = false,
            isAnimatingJump = move is SholoGutiMove.Capture,
            selectedNodeId = newState.activeChainNodeId,
            turnTimeRemainingSec = 0,
            turnTimeTotalSec = 0,
            turnDeadlineMs = 0L,
            seq = nextSeq,
        )
        if (move is SholoGutiMove.Capture) {
            scope.launch {
                delay(290L)
                _sholoSession.value = _sholoSession.value.copy(isAnimatingJump = false)
            }
        }
        timerJob?.cancel()
        clearPausedTimer()

        if (outcome != null) {
            skipAutoSaveOnExit = true
            val humanSeat = newState.seats.indexOfFirst { it.kind == SeatKind.HUMAN }
            val winnerSeat = outcome.winnerSeats.firstOrNull()?.let { newState.seats.getOrNull(it) }
            val humanWon = !outcome.isDraw && humanSeat in outcome.winnerSeats
            val winnerCaps = winnerSeat?.let { newState.capturesBySeat.getOrElse(it.seatIndex) { 0 } } ?: outcome.scores.maxOrNull() ?: 0
            _lastResult.value = ActiveResultSummary(
                gameId = GameId.SHOLO_GUTI,
                outcome = outcome,
                turns = newState.turnNumber - 1,
                winnerName = winnerSeat?.name ?: "",
                winnerColorIndex = winnerSeat?.colorIndex ?: 3,
                winnerSeatIndex = winnerSeat?.seatIndex ?: -1,
                humanWon = humanWon,
                primaryStatLabelKey = "captures",
                primaryStatValue = winnerCaps.toString(),
                secondaryStatLabelKey = "turns",
                secondaryStatValue = (newState.turnNumber - 1).toString(),
            )
            scope.launch {
                repository.clearSavedMatch()
                val humanScore = if (humanSeat >= 0) newState.capturesBySeat.getOrElse(humanSeat) { 0 } else winnerCaps
                repository.appendMatchRecord(
                    MatchRecord(
                        id = clockMs(),
                        gameId = GameId.SHOLO_GUTI,
                        mode = current.mode,
                        wonByHuman = humanWon,
                        isDraw = outcome.isDraw,
                        humanScore = humanScore,
                        topScore = winnerCaps,
                        turns = newState.turnNumber - 1,
                        boardSize = 37,
                        finishedAtEpochMs = clockMs(),
                    )
                )
            }
        } else {
            persistSholoSnapshot(newState, current.mode, current.difficulty, current.rules, nextSeq)
            scheduleSholoAiOrTimer()
        }
    }

    private fun scheduleSholoAiOrTimer() {
        val current = _sholoSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind == SeatKind.COMPUTER) {
            cancelAndClearTimerDisplay(GameId.SHOLO_GUTI)
            scheduleSholoAiIfNeeded()
        } else {
            startTurnTimer(GameId.SHOLO_GUTI, current.seq, SHOLO_TURN_SECONDS)
        }
    }

    private fun scheduleSholoAiIfNeeded() {
        val current = _sholoSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.COMPUTER) return

        aiJob?.cancel()
        aiJob = scope.launch {
            _sholoSession.value = _sholoSession.value.copy(isAiThinking = true)
            delay(if (state.activeChainNodeId != null) 380L else 480L)
            val chosen = withContext(Dispatchers.Default) {
                sholoAi.chooseMove(state, seat.seatIndex, current.difficulty)
            }
            if (!isSuspended && chosen != null) {
                commitSholoMove(seat.seatIndex, chosen)
            } else {
                _sholoSession.value = _sholoSession.value.copy(isAiThinking = false)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Carrom input
    // -------------------------------------------------------------------------
    fun onHumanCarromShoot(baselinePos: Double, dirX: Double, dirY: Double, power: Double, nowMs: Long = clockMs()): Boolean {
        val current = _carromSession.value
        val state = current.state ?: return false
        if (isSuspended || current.outcome != null || current.isAiThinking || current.isAnimatingShot) return false
        if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return false
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return false
        if (seat.kind != SeatKind.HUMAN) return false
        return launchCarromShotPlayback(seat.seatIndex, CarromMove.Shoot(baselinePos, dirX, dirY, power), nowMs)
    }

    fun onCarromPlaybackFinished() {
        val cur = _carromSession.value
        val playback = cur.activePlayback ?: return
        scope.launch {
            // Brief 320ms settle pause so coins rest cleanly before striker glides to next baseline
            delay(320L)
            if (_carromSession.value.activePlayback === playback) {
                finalizeCarromState(playback.finalState, clockMs())
            }
        }
    }

    fun playCarromClink(intensity: Float) {
        feedback.playCarromClink(intensity)
    }

    fun playCarromPocket() {
        feedback.playCarromPocket()
    }

    private fun launchCarromShotPlayback(seatIndex: Int, shot: CarromMove.Shoot, nowMs: Long = clockMs()): Boolean {
        val current = _carromSession.value
        val state = current.state ?: return false
        val playback = carromEngine.simulateShot(state, seatIndex, shot)
        if (playback == null) {
            feedback.playBlockedTick()
            return false
        }
        lastAcceptedMoveAtMs = nowMs
        timerJob?.cancel()
        clearPausedTimer()
        _carromSession.value = current.copy(
            isAiThinking = false,
            isAnimatingShot = true,
            activePlayback = playback,
            lockedShooterSeat = playback.shooterSeatIndex,
            aiAimPreview = null,
            turnTimeRemainingSec = 0,
            turnDeadlineMs = 0L,
        )
        return true
    }

    private fun commitCarromMove(seatIndex: Int, move: CarromMove, nowMs: Long = clockMs()): Boolean {
        if (move is CarromMove.Shoot) {
            return launchCarromShotPlayback(seatIndex, move, nowMs)
        }
        val current = _carromSession.value
        val state = current.state ?: return false
        val result = carromEngine.applyMove(state, seatIndex, move)
        if (!result.accepted) {
            feedback.playBlockedTick()
            return false
        }
        lastAcceptedMoveAtMs = nowMs
        finalizeCarromState(result.newState, nowMs)
        return true
    }

    private fun finalizeCarromState(newState: com.example.games.carrom.CarromState, nowMs: Long = clockMs()) {
        val current = _carromSession.value
        val outcome = carromEngine.isTerminal(newState)
        val nextSeq = current.seq + 1
        when {
            outcome != null -> feedback.playWin()
            newState.statusCode == "FOUL" -> feedback.playBlockedTick()
            newState.statusCode == "QUEEN_COVERED" -> feedback.playBoxClaimed()
            else -> Unit
        }
        _carromSession.value = current.copy(
            state = newState.copy(turnDeadlineMs = 0L, timeRemainingSec = CARROM_TURN_SECONDS),
            outcome = outcome,
            isAiThinking = false,
            isAnimatingShot = false,
            activePlayback = null,
            lockedShooterSeat = null,
            aiAimPreview = null,
            turnTimeRemainingSec = 0,
            turnTimeTotalSec = CARROM_TURN_SECONDS,
            turnDeadlineMs = 0L,
            seq = nextSeq,
        )
        timerJob?.cancel()
        clearPausedTimer()

        if (outcome != null) {
            skipAutoSaveOnExit = true
            val humanSeat = newState.seats.indexOfFirst { it.kind == SeatKind.HUMAN }
            val winnerSeat = outcome.winnerSeats.firstOrNull()?.let { newState.seats.getOrNull(it) }
            val humanWon = !outcome.isDraw && humanSeat in outcome.winnerSeats
            val isPoints = newState.rules.preset == CarromPreset.OFFICIAL_ICF || newState.rules.preset == CarromPreset.FREESTYLE
            val topScore = outcome.scores.maxOrNull() ?: 0
            _lastResult.value = ActiveResultSummary(
                gameId = GameId.CARROM,
                outcome = outcome,
                turns = newState.turnNumber - 1,
                winnerName = winnerSeat?.name ?: "",
                winnerColorIndex = winnerSeat?.colorIndex ?: 3,
                winnerSeatIndex = winnerSeat?.seatIndex ?: -1,
                humanWon = humanWon,
                primaryStatLabelKey = if (isPoints) "points" else "pocketed",
                primaryStatValue = topScore.toString(),
                secondaryStatLabelKey = "turns",
                secondaryStatValue = (newState.turnNumber - 1).toString(),
            )
            scope.launch {
                repository.clearSavedMatch()
                val humanScore = if (humanSeat >= 0) outcome.scores.getOrElse(humanSeat) { 0 } else topScore
                repository.appendMatchRecord(
                    MatchRecord(
                        id = clockMs(),
                        gameId = GameId.CARROM,
                        mode = current.mode,
                        wonByHuman = humanWon,
                        isDraw = outcome.isDraw,
                        humanScore = humanScore,
                        topScore = topScore,
                        turns = newState.turnNumber - 1,
                        boardSize = 1,
                        finishedAtEpochMs = clockMs(),
                    )
                )
            }
        } else {
            persistCarromSnapshot(newState, current.mode, current.difficulty, current.rules, nextSeq)
            scheduleCarromAiOrTimer()
        }
    }

    private fun scheduleCarromAiOrTimer() {
        val current = _carromSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind == SeatKind.COMPUTER) {
            cancelAndClearTimerDisplay(GameId.CARROM)
            scheduleCarromAiIfNeeded()
        } else {
            startTurnTimer(GameId.CARROM, current.seq, CARROM_TURN_SECONDS)
        }
    }

    private fun scheduleCarromAiIfNeeded() {
        val current = _carromSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.COMPUTER) return
        aiJob?.cancel()
        aiJob = scope.launch {
            _carromSession.value = _carromSession.value.copy(isAiThinking = true, aiAimPreview = null)
            delay(380L)
            val chosen = withContext(Dispatchers.Default) {
                carromAi.chooseMove(state, seat.seatIndex, current.difficulty)
            }
            if (!isSuspended) {
                if (chosen is CarromMove.Shoot) {
                    // Brief smooth aim preview before launching through identical 60 Hz playback pipeline
                    _carromSession.value = _carromSession.value.copy(
                        aiAimPreview = CarromAiAimPreview(
                            seatIndex = seat.seatIndex,
                            baselinePos = chosen.baselinePos,
                            dirX = chosen.dirX,
                            dirY = chosen.dirY,
                            power = chosen.power,
                        ),
                    )
                    delay(420L)
                }
                if (!isSuspended) {
                    commitCarromMove(seat.seatIndex, chosen)
                } else {
                    _carromSession.value = _carromSession.value.copy(isAiThinking = false, aiAimPreview = null)
                }
            } else {
                _carromSession.value = _carromSession.value.copy(isAiThinking = false, aiAimPreview = null)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Chess input
    // -------------------------------------------------------------------------
    fun onHumanChessSquareTap(squareIndex: Int?, nowMs: Long = clockMs()): Boolean {
        val current = _chessSession.value
        val state = current.state ?: return false
        if (isSuspended || current.outcome != null || current.isAiThinking) return false
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return false
        if (seat.kind != SeatKind.HUMAN) return false
        return when (val action = ChessHitTester.resolveTap(squareIndex, current.selectedSquare, state, chessEngine)) {
            is ChessHitTester.TapAction.SelectSquare -> {
                feedback.playTap()
                _chessSession.value = current.copy(selectedSquare = action.square)
                true
            }
            ChessHitTester.TapAction.ClearSelection -> {
                _chessSession.value = current.copy(selectedSquare = null)
                false
            }
            is ChessHitTester.TapAction.RequestPromotion -> {
                _chessSession.value = current.copy(
                    pendingPromotionFrom = action.from,
                    pendingPromotionTo = action.to,
                )
                true
            }
            is ChessHitTester.TapAction.ExecuteMove -> {
                if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return false
                commitChessMove(seat.seatIndex, action.move, nowMs)
            }
            ChessHitTester.TapAction.Ignore -> false
        }
    }

    fun onHumanChessDragMove(from: Int, to: Int, nowMs: Long = clockMs()): Boolean {
        val current = _chessSession.value
        val state = current.state ?: return false
        if (isSuspended || current.outcome != null || current.isAiThinking) return false
        if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return false
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return false
        if (seat.kind != SeatKind.HUMAN) return false
        val matching = chessEngine.legalMovesFrom(state, from).filter { it.to == to }
        if (matching.isEmpty()) {
            _chessSession.value = current.copy(selectedSquare = null)
            return false
        }
        return if (matching.any { it.promotion != null }) {
            _chessSession.value = current.copy(pendingPromotionFrom = from, pendingPromotionTo = to)
            true
        } else {
            commitChessMove(seat.seatIndex, matching.first(), nowMs)
        }
    }

    fun onHumanChessPromotionSelect(pieceType: ChessPieceType) {
        val cur = _chessSession.value
        val from = cur.pendingPromotionFrom ?: return
        val to = cur.pendingPromotionTo ?: return
        _chessSession.value = cur.copy(pendingPromotionFrom = null, pendingPromotionTo = null)
        commitChessMove(cur.state?.currentSeatIndex ?: return, ChessMove.PieceMove(from, to, pieceType))
    }

    fun dismissChessPromotion() {
        _chessSession.value = _chessSession.value.copy(pendingPromotionFrom = null, pendingPromotionTo = null, selectedSquare = null)
    }

    fun onHumanChessResign() {
        val cur = _chessSession.value
        val st = cur.state ?: return
        if (cur.outcome != null) return
        val resigningSeat = if (cur.mode == MatchMode.COMPUTER) {
            st.seats.indexOfFirst { it.kind == SeatKind.HUMAN }.coerceAtLeast(0)
        } else {
            st.currentSeatIndex
        }
        commitChessMove(resigningSeat, ChessMove.Resign)
    }

    fun onHumanChessOfferDraw() {
        val cur = _chessSession.value
        val st = cur.state ?: return
        if (cur.outcome != null) return
        if (cur.mode == MatchMode.COMPUTER) {
            // Against Computer, accept draw only if material is roughly equal and after 15+ plies
            if (st.turnNumber >= 30 && kotlin.math.abs(st.materialBalanceForWhite()) <= 1) {
                val offered = chessEngine.applyMove(st, st.currentSeatIndex, ChessMove.OfferDraw).newState
                _chessSession.value = cur.copy(state = offered)
                commitChessMove(1 - st.currentSeatIndex, ChessMove.AcceptDraw)
            } else {
                feedback.playBlockedTick()
            }
        } else {
            commitChessMove(st.currentSeatIndex, ChessMove.OfferDraw)
        }
    }

    fun onHumanChessRespondDraw(accept: Boolean) {
        val cur = _chessSession.value
        val st = cur.state ?: return
        val offeredBy = st.drawOfferedBySeat ?: return
        val responder = 1 - offeredBy
        commitChessMove(responder, if (accept) ChessMove.AcceptDraw else ChessMove.DeclineDraw)
    }

    private fun commitChessMove(seatIndex: Int, move: ChessMove, nowMs: Long = clockMs()): Boolean {
        val current = _chessSession.value
        val state = current.state ?: return false
        val result = chessEngine.applyMove(state, seatIndex, move)
        if (!result.accepted) return false
        lastAcceptedMoveAtMs = nowMs
        val newState = result.newState
        val outcome = chessEngine.isTerminal(newState)
        val nextSeq = current.seq + 1
        when {
            outcome != null -> feedback.playWin()
            newState.inCheck -> feedback.playBoxClaimed()
            else -> feedback.playMove()
        }
        _chessSession.value = current.copy(
            state = newState,
            outcome = outcome,
            isAiThinking = false,
            selectedSquare = null,
            pendingPromotionFrom = null,
            pendingPromotionTo = null,
            seq = nextSeq,
        )
        timerJob?.cancel()
        clearPausedTimer()

        if (outcome != null) {
            skipAutoSaveOnExit = true
            val humanSeat = newState.seats.indexOfFirst { it.kind == SeatKind.HUMAN }
            val winnerSeat = outcome.winnerSeats.firstOrNull()?.let { newState.seats.getOrNull(it) }
            val humanWon = !outcome.isDraw && humanSeat in outcome.winnerSeats
            _lastResult.value = ActiveResultSummary(
                gameId = GameId.CHESS,
                outcome = outcome,
                turns = newState.fullMoveNumber,
                winnerName = winnerSeat?.name ?: "",
                winnerColorIndex = winnerSeat?.colorIndex ?: 3,
                winnerSeatIndex = winnerSeat?.seatIndex ?: -1,
                humanWon = humanWon,
                primaryStatLabelKey = "moves",
                primaryStatValue = newState.fullMoveNumber.toString(),
                secondaryStatLabelKey = "reason",
                secondaryStatValue = outcome.reason.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
            )
            scope.launch {
                repository.clearSavedMatch()
                val humanScore = if (humanSeat >= 0) outcome.scores.getOrElse(humanSeat) { 0 } else 0
                repository.appendMatchRecord(
                    MatchRecord(
                        id = clockMs(),
                        gameId = GameId.CHESS,
                        mode = current.mode,
                        wonByHuman = humanWon,
                        isDraw = outcome.isDraw,
                        humanScore = humanScore,
                        topScore = outcome.scores.maxOrNull() ?: 0,
                        turns = newState.fullMoveNumber,
                        boardSize = 8,
                        finishedAtEpochMs = clockMs(),
                    )
                )
            }
        } else {
            persistChessSnapshot(newState, current.mode, current.difficulty, current.rules, nextSeq)
            scheduleChessAiOrClock()
        }
        return true
    }

    private fun scheduleChessAiOrClock() {
        val current = _chessSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind == SeatKind.COMPUTER) {
            scheduleChessAiIfNeeded()
        } else {
            startChessClockIfNeeded()
        }
    }

    private fun startChessClockIfNeeded() {
        timerJob?.cancel()
        val cur = _chessSession.value
        val st = cur.state ?: return
        if (isSuspended || cur.outcome != null || !st.rules.isTimed) return
        val expectedSeq = cur.seq
        val activeColor = st.sideToMove
        timerJob = scope.launch {
            var lastTickMs = clockMs()
            while (true) {
                delay(TIMER_TICK_MS)
                if (isSuspended) return@launch
                val latest = _chessSession.value
                val latestState = latest.state ?: return@launch
                if (latest.seq != expectedSeq || latest.outcome != null) return@launch
                val now = clockMs()
                val dt = (now - lastTickMs).coerceAtLeast(0L)
                lastTickMs = now
                val newW = if (activeColor == ChessColor.WHITE) (latestState.whiteClockMs - dt).coerceAtLeast(0L) else latestState.whiteClockMs
                val newB = if (activeColor == ChessColor.BLACK) (latestState.blackClockMs - dt).coerceAtLeast(0L) else latestState.blackClockMs
                val updated = latestState.copy(whiteClockMs = newW, blackClockMs = newB)
                _chessSession.value = latest.copy(
                    state = updated,
                    turnTimeRemainingSec = ((if (activeColor == ChessColor.WHITE) newW else newB) / 1000L).toInt(),
                )
                if ((activeColor == ChessColor.WHITE && newW <= 0L) || (activeColor == ChessColor.BLACK && newB <= 0L)) {
                    commitChessMove(activeColor.seatIndex, ChessMove.Timeout)
                    return@launch
                }
            }
        }
    }

    private fun scheduleChessAiIfNeeded() {
        val current = _chessSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.COMPUTER) return
        aiJob?.cancel()
        aiJob = scope.launch {
            _chessSession.value = _chessSession.value.copy(isAiThinking = true)
            delay(280L)
            val chosen = withContext(Dispatchers.Default) {
                chessAi.chooseMove(state, seat.seatIndex, current.difficulty)
            }
            if (!isSuspended && chosen != null) {
                commitChessMove(seat.seatIndex, chosen)
            } else {
                _chessSession.value = _chessSession.value.copy(isAiThinking = false)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tic-Tac-Toe input & AI loop
    // -------------------------------------------------------------------------
    fun onHumanTicTacToeCellTap(cellIndex: Int, nowMs: Long = clockMs()): Boolean {
        val current = _ticTacToeSession.value
        val state = current.state ?: return false
        if (isSuspended || current.outcome != null || current.isAiThinking) return false
        if (nowMs - lastAcceptedMoveAtMs < POST_MOVE_DEBOUNCE_MS) return false
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return false
        if (seat.kind != SeatKind.HUMAN) return false
        return commitTicTacToeMove(seat.seatIndex, TicTacToeMove.PlaceMark(cellIndex), nowMs)
    }

    private fun commitTicTacToeMove(seatIndex: Int, move: TicTacToeMove, nowMs: Long = clockMs()): Boolean {
        val current = _ticTacToeSession.value
        val state = current.state ?: return false
        val result = ticTacToeEngine.applyMove(state, seatIndex, move)
        if (!result.accepted) return false

        lastAcceptedMoveAtMs = nowMs
        val newState = result.newState
        val outcome = ticTacToeEngine.isTerminal(newState)
        val nextSeq = current.seq + 1
        when {
            outcome != null -> feedback.playWin()
            else -> feedback.playMove()
        }
        _ticTacToeSession.value = current.copy(
            state = newState.copy(turnDeadlineMs = 0L, timeRemainingSec = 0),
            outcome = outcome,
            isAiThinking = false,
            turnTimeRemainingSec = 0,
            turnTimeTotalSec = 0,
            turnDeadlineMs = 0L,
            seq = nextSeq,
        )
        timerJob?.cancel()
        clearPausedTimer()

        if (outcome != null) {
            skipAutoSaveOnExit = true
            ticTacToeCumulativeScores = listOf(newState.scores.getOrElse(0) { 0 }, newState.scores.getOrElse(1) { 0 })
            val humanSeat = newState.seats.indexOfFirst { it.kind == SeatKind.HUMAN }
            val winnerSeat = outcome.winnerSeats.firstOrNull()?.let { newState.seats.getOrNull(it) }
            val humanWon = !outcome.isDraw && humanSeat in outcome.winnerSeats
            val humanScore = if (humanSeat >= 0) newState.scores.getOrElse(humanSeat) { 0 } else 0
            val topScore = newState.scores.maxOrNull() ?: 0
            _lastResult.value = ActiveResultSummary(
                gameId = GameId.TIC_TAC_TOE,
                outcome = outcome,
                turns = newState.turnNumber - 1,
                winnerName = winnerSeat?.name ?: "",
                winnerColorIndex = winnerSeat?.colorIndex ?: 0,
                winnerSeatIndex = winnerSeat?.seatIndex ?: -1,
                humanWon = humanWon,
                primaryStatLabelKey = "score",
                primaryStatValue = humanScore.toString(),
                secondaryStatLabelKey = "turns",
                secondaryStatValue = (newState.turnNumber - 1).toString(),
                boardLabel = if (newState.variant == TicTacToeVariant.TWIST) "Twist" else "Classic",
            )
            scope.launch {
                repository.clearSavedMatch()
                repository.appendMatchRecord(
                    MatchRecord(
                        id = clockMs(),
                        gameId = GameId.TIC_TAC_TOE,
                        mode = current.mode,
                        wonByHuman = humanWon,
                        isDraw = outcome.isDraw,
                        humanScore = humanScore,
                        topScore = topScore,
                        turns = newState.turnNumber - 1,
                        boardSize = TicTacToeEngine.BOARD_SIZE,
                        finishedAtEpochMs = clockMs(),
                    )
                )
            }
        } else {
            persistTicTacToeSnapshot(newState, current.mode, current.difficulty, current.rules, nextSeq)
            scheduleTicTacToeAiOrTimer()
        }
        return true
    }

    private fun scheduleTicTacToeAiOrTimer() {
        val current = _ticTacToeSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind == SeatKind.COMPUTER) {
            cancelAndClearTimerDisplay(GameId.TIC_TAC_TOE)
            scheduleTicTacToeAiIfNeeded()
        } else {
            startTurnTimer(GameId.TIC_TAC_TOE, current.seq, TTT_TURN_SECONDS)
        }
    }

    private fun scheduleTicTacToeAiIfNeeded() {
        val current = _ticTacToeSession.value
        val state = current.state ?: return
        if (isSuspended || current.outcome != null) return
        val seat = state.seats.getOrNull(state.currentSeatIndex) ?: return
        if (seat.kind != SeatKind.COMPUTER) return
        aiJob?.cancel()
        aiJob = scope.launch {
            _ticTacToeSession.value = _ticTacToeSession.value.copy(isAiThinking = true)
            delay(320L)
            val chosen = withContext(Dispatchers.Default) {
                ticTacToeAi.chooseMove(state, seat.seatIndex, current.difficulty)
            }
            if (!isSuspended && chosen != null) {
                commitTicTacToeMove(seat.seatIndex, chosen)
            } else {
                _ticTacToeSession.value = _ticTacToeSession.value.copy(isAiThinking = false)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Shared Undo / Pause / Save / Exit
    // -------------------------------------------------------------------------
    fun undoMove() {
        cancelJobs()
        when (_activeGameId.value) {
            GameId.DOTS_AND_BOXES -> {
                val c = _session.value
                val s = c.state ?: return
                if (!dotsEngine.canUndo(s, c.mode)) return
                var rolled = dotsEngine.undo(s) ?: return
                if (c.mode == MatchMode.COMPUTER) {
                    var guard = 0
                    while (rolled.seats.getOrNull(rolled.currentSeatIndex)?.kind == SeatKind.COMPUTER && guard < 40) {
                        rolled = dotsEngine.undo(rolled) ?: break
                        guard++
                    }
                }
                feedback.playUndo()
                val nextSeq = c.seq + 1
                _session.value = c.copy(state = rolled, outcome = null, canUndo = dotsEngine.canUndo(rolled, c.mode), isAiThinking = false, bonusBannerVisible = false, seq = nextSeq)
                if (rolled.claimedEdgeCount() >= 1) persistDotsSnapshot(rolled, c.mode, c.difficulty, c.rules, nextSeq) else scope.launch { repository.clearSavedMatch() }
            }
            GameId.LUDO -> {
                val c = _ludoSession.value
                val s = c.state ?: return
                if (!ludoEngine.canUndo(s, c.mode)) return
                var rolled = ludoEngine.undo(s) ?: return
                if (c.mode == MatchMode.COMPUTER) {
                    var guard = 0
                    while (rolled.seats.getOrNull(rolled.currentSeatIndex)?.kind == SeatKind.COMPUTER && guard < 40) {
                        rolled = ludoEngine.undo(rolled) ?: break
                        guard++
                    }
                }
                feedback.playUndo()
                val nextSeq = c.seq + 1
                _ludoSession.value = c.copy(state = rolled, outcome = null, canUndo = ludoEngine.canUndo(rolled, c.mode), isAiThinking = false, isRolling = false, dieDisplayValue = rolled.currentRoll ?: 6, bannerCode = null, seq = nextSeq)
                if (rolled.totalRollCount() >= 1) persistLudoSnapshot(rolled, c.mode, c.difficulty, c.rules, nextSeq) else scope.launch { repository.clearSavedMatch() }
            }
            GameId.SHOLO_GUTI -> {
                val c = _sholoSession.value
                val s = c.state ?: return
                if (!sholoEngine.canUndo(s, c.mode)) return
                var rolled = sholoEngine.undo(s) ?: return
                if (c.mode == MatchMode.COMPUTER) {
                    var guard = 0
                    while (rolled.seats.getOrNull(rolled.currentSeatIndex)?.kind == SeatKind.COMPUTER && guard < 40) {
                        rolled = sholoEngine.undo(rolled) ?: break
                        guard++
                    }
                }
                feedback.playUndo()
                val nextSeq = c.seq + 1
                _sholoSession.value = c.copy(state = rolled, outcome = null, canUndo = sholoEngine.canUndo(rolled, c.mode), isAiThinking = false, selectedNodeId = rolled.activeChainNodeId, seq = nextSeq)
                if (rolled.history.isNotEmpty()) persistSholoSnapshot(rolled, c.mode, c.difficulty, c.rules, nextSeq) else scope.launch { repository.clearSavedMatch() }
            }
            else -> Unit
        }
    }

    fun setPaused(paused: Boolean) {
        if (paused == isPaused) return
        val wasSuspended = isSuspended
        isPaused = paused
        if (paused) {
            if (!wasSuspended) captureTimerForSuspend()
            cancelJobs()
            _carromSession.value.activePlayback?.let { pending ->
                finalizeCarromState(pending.finalState, clockMs())
            }
            _session.value = _session.value.copy(isAiThinking = false)
            _ludoSession.value = _ludoSession.value.copy(isAiThinking = false, isRolling = false, isAnimatingToken = false, activeMoveAnim = null)
            _sholoSession.value = _sholoSession.value.copy(isAiThinking = false, isAnimatingJump = false)
            _carromSession.value = _carromSession.value.copy(isAiThinking = false, isAnimatingShot = false, activePlayback = null, lockedShooterSeat = null, aiAimPreview = null)
            _chessSession.value = _chessSession.value.copy(isAiThinking = false)
            _ticTacToeSession.value = _ticTacToeSession.value.copy(isAiThinking = false)
            saveNowIfEligible()
        } else {
            skipAutoSaveOnExit = false
            if (!isSuspended) {
                resumeTurnTimerOrSchedule()
            }
        }
    }

    fun onAppBackgrounded() {
        if (isBackgrounded) return
        val wasSuspended = isSuspended
        isBackgrounded = true
        if (!wasSuspended) captureTimerForSuspend()
        cancelJobs()
        _carromSession.value.activePlayback?.let { pending ->
            finalizeCarromState(pending.finalState, clockMs())
        }
        _session.value = _session.value.copy(isAiThinking = false)
        _ludoSession.value = _ludoSession.value.copy(isAiThinking = false, isRolling = false, isAnimatingToken = false, activeMoveAnim = null)
        _sholoSession.value = _sholoSession.value.copy(isAiThinking = false, isAnimatingJump = false)
        _carromSession.value = _carromSession.value.copy(isAiThinking = false, isAnimatingShot = false, activePlayback = null, lockedShooterSeat = null, aiAimPreview = null)
        _chessSession.value = _chessSession.value.copy(isAiThinking = false)
        _ticTacToeSession.value = _ticTacToeSession.value.copy(isAiThinking = false)
    }

    fun onAppForegrounded() {
        if (!isBackgrounded) return
        isBackgrounded = false
        if (!isSuspended) {
            resumeTurnTimerOrSchedule()
        }
    }

    fun saveNowIfEligible() {
        if (skipAutoSaveOnExit) return
        when (_activeGameId.value) {
            GameId.DOTS_AND_BOXES -> {
                val c = _session.value
                val s = c.state ?: return
                if (c.outcome == null && s.claimedEdgeCount() >= 1) persistDotsSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
            }
            GameId.LUDO -> {
                val c = _ludoSession.value
                val s = c.state ?: return
                if (c.outcome == null && s.totalRollCount() >= 1) persistLudoSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
            }
            GameId.SHOLO_GUTI -> {
                val c = _sholoSession.value
                val s = c.state ?: return
                if (c.outcome == null && s.history.isNotEmpty()) persistSholoSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
            }
            GameId.CARROM -> {
                val c = _carromSession.value
                val s = c.state ?: return
                if (c.outcome == null && s.lastShotSeq >= 1) persistCarromSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
            }
            GameId.CHESS -> {
                val c = _chessSession.value
                val s = c.state ?: return
                if (c.outcome == null && s.turnNumber > 1) persistChessSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
            }
            GameId.TIC_TAC_TOE -> {
                val c = _ticTacToeSession.value
                val s = c.state ?: return
                if (c.outcome == null && s.turnNumber > 1) persistTicTacToeSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
            }
            null -> Unit
        }
    }

    fun saveAndExit() {
        skipAutoSaveOnExit = false
        var saved = false
        when (_activeGameId.value) {
            GameId.DOTS_AND_BOXES -> {
                val c = _session.value
                val s = c.state
                if (s != null && c.outcome == null && s.claimedEdgeCount() >= 1) {
                    persistDotsSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
                    saved = true
                }
            }
            GameId.LUDO -> {
                val c = _ludoSession.value
                val s = c.state
                if (s != null && c.outcome == null && s.totalRollCount() >= 1) {
                    persistLudoSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
                    saved = true
                }
            }
            GameId.SHOLO_GUTI -> {
                val c = _sholoSession.value
                val s = c.state
                if (s != null && c.outcome == null && s.history.isNotEmpty()) {
                    persistSholoSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
                    saved = true
                }
            }
            GameId.CARROM -> {
                val c = _carromSession.value
                val s = c.state
                if (s != null && c.outcome == null && s.lastShotSeq >= 1) {
                    persistCarromSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
                    saved = true
                }
            }
            GameId.CHESS -> {
                val c = _chessSession.value
                val s = c.state
                if (s != null && c.outcome == null && s.turnNumber > 1) {
                    persistChessSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
                    saved = true
                }
            }
            GameId.TIC_TAC_TOE -> {
                val c = _ticTacToeSession.value
                val s = c.state
                if (s != null && c.outcome == null && s.turnNumber > 1) {
                    persistTicTacToeSnapshot(s, c.mode, c.difficulty, c.rules, c.seq)
                    saved = true
                }
            }
            null -> Unit
        }
        if (!saved) {
            scope.launch { repository.clearSavedMatch() }
        }
        clearActiveSession(keepSkipFlag = false)
    }

    fun exitWithoutSaving() {
        skipAutoSaveOnExit = true
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        _activeGameId.value = null
        _session.value = DotsSessionUiState()
        _ludoSession.value = LudoSessionUiState()
        _sholoSession.value = SholoSessionUiState()
        _carromSession.value = CarromSessionUiState()
        _chessSession.value = ChessSessionUiState()
        _ticTacToeSession.value = TicTacToeSessionUiState()
        _lastResult.value = null
        scope.launch { repository.clearSavedMatch() }
    }

    fun clearActiveSession(keepSkipFlag: Boolean = false) {
        cancelJobs()
        toastJob?.cancel()
        clearPausedTimer()
        isPaused = false
        if (!keepSkipFlag) skipAutoSaveOnExit = false
        _activeGameId.value = null
        _session.value = DotsSessionUiState()
        _ludoSession.value = LudoSessionUiState()
        _sholoSession.value = SholoSessionUiState()
        _carromSession.value = CarromSessionUiState()
        _chessSession.value = ChessSessionUiState()
        _ticTacToeSession.value = TicTacToeSessionUiState()
    }

    private fun persistDotsSnapshot(state: DotsState, mode: MatchMode, difficulty: Difficulty, rules: RuleConfig, seq: Long) {
        if (skipAutoSaveOnExit || state.claimedEdgeCount() < 1) return
        scope.launch {
            repository.saveMatchSnapshot(
                GameSnapshot(
                    gameId = GameId.DOTS_AND_BOXES,
                    mode = mode,
                    difficulty = difficulty,
                    seats = state.seats,
                    rules = rules,
                    serializedState = dotsEngine.serialize(state),
                    checksum = dotsEngine.stateChecksum(state),
                    savedAtEpochMs = System.currentTimeMillis(),
                    seq = seq,
                )
            )
        }
    }

    private fun persistLudoSnapshot(state: LudoState, mode: MatchMode, difficulty: Difficulty, rules: RuleConfig, seq: Long) {
        if (skipAutoSaveOnExit || state.totalRollCount() < 1) return
        scope.launch {
            repository.saveMatchSnapshot(
                GameSnapshot(
                    gameId = GameId.LUDO,
                    mode = mode,
                    difficulty = difficulty,
                    seats = state.seats,
                    rules = rules,
                    serializedState = ludoEngine.serialize(state),
                    checksum = ludoEngine.stateChecksum(state),
                    savedAtEpochMs = System.currentTimeMillis(),
                    seq = seq,
                )
            )
        }
    }

    private fun persistSholoSnapshot(state: SholoGutiState, mode: MatchMode, difficulty: Difficulty, rules: RuleConfig, seq: Long) {
        if (skipAutoSaveOnExit || state.history.isEmpty()) return
        scope.launch {
            repository.saveMatchSnapshot(
                GameSnapshot(
                    gameId = GameId.SHOLO_GUTI,
                    mode = mode,
                    difficulty = difficulty,
                    seats = state.seats,
                    rules = rules,
                    serializedState = sholoEngine.serialize(state),
                    checksum = sholoEngine.stateChecksum(state),
                    savedAtEpochMs = System.currentTimeMillis(),
                    seq = seq,
                )
            )
        }
    }

    private fun persistCarromSnapshot(state: CarromState, mode: MatchMode, difficulty: Difficulty, rules: RuleConfig, seq: Long) {
        if (skipAutoSaveOnExit || state.lastShotSeq < 1) return
        scope.launch {
            repository.saveMatchSnapshot(
                GameSnapshot(
                    gameId = GameId.CARROM,
                    mode = mode,
                    difficulty = difficulty,
                    seats = state.seats,
                    rules = rules,
                    serializedState = carromEngine.serialize(state),
                    checksum = carromEngine.stateChecksum(state),
                    savedAtEpochMs = System.currentTimeMillis(),
                    seq = seq,
                )
            )
        }
    }

    private fun persistChessSnapshot(state: ChessState, mode: MatchMode, difficulty: Difficulty, rules: RuleConfig, seq: Long) {
        if (skipAutoSaveOnExit || state.turnNumber <= 1) return
        scope.launch {
            repository.saveMatchSnapshot(
                GameSnapshot(
                    gameId = GameId.CHESS,
                    mode = mode,
                    difficulty = difficulty,
                    seats = state.seats,
                    rules = rules,
                    serializedState = chessEngine.serialize(state),
                    checksum = chessEngine.stateChecksum(state),
                    savedAtEpochMs = System.currentTimeMillis(),
                    seq = seq,
                )
            )
        }
    }

    private fun persistTicTacToeSnapshot(state: TicTacToeState, mode: MatchMode, difficulty: Difficulty, rules: RuleConfig, seq: Long) {
        if (skipAutoSaveOnExit || state.turnNumber <= 1) return
        scope.launch {
            repository.saveMatchSnapshot(
                GameSnapshot(
                    gameId = GameId.TIC_TAC_TOE,
                    mode = mode,
                    difficulty = difficulty,
                    seats = state.seats,
                    rules = rules,
                    serializedState = ticTacToeEngine.serialize(state),
                    checksum = ticTacToeEngine.stateChecksum(state),
                    savedAtEpochMs = System.currentTimeMillis(),
                    seq = seq,
                )
            )
        }
    }
}
