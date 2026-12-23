package com.example.app.session

import com.example.core.engine.Difficulty
import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import com.example.data.BoardNestRepository
import com.example.feedback.FeedbackManager
import com.example.games.ludo.LudoBoardMetrics
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoHitResult
import com.example.games.ludo.LudoHitTester
import com.example.games.ludo.LudoState
import com.example.games.shologuti.SholoBoardMetrics
import com.example.games.shologuti.SholoGutiHitTester
import com.example.games.shologuti.SholoHitResult
import com.example.games.shologuti.SholoTopology
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SeatOrientationAndTimerTest {

    private fun soloSeats() = listOf(
        PlayerSeat(0, "You", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Computer", SeatKind.COMPUTER, colorIndex = 1),
    )

    private fun passAndPlaySeats() = listOf(
        PlayerSeat(0, "You", SeatKind.HUMAN, colorIndex = 0),
        PlayerSeat(1, "Rafi", SeatKind.HUMAN, colorIndex = 1),
    )

    @Test
    fun ludoSoloPlacesHumanBottomLeftAndComputerTopRightAndRotationsAnchorLocalSeatAtBL() {
        val engine = LudoEngine()
        val s2 = engine.initialState(soloSeats(), RuleConfig(), seed = 1L)
        assertEquals(3, s2.seatCorners[0]) // Human always Bottom-Left
        assertEquals(1, s2.seatCorners[1]) // Computer always Top-Right

        val s3 = engine.initialState(
            listOf(
                PlayerSeat(0, "You", SeatKind.HUMAN, 0),
                PlayerSeat(1, "AI 1", SeatKind.COMPUTER, 1),
                PlayerSeat(2, "AI 2", SeatKind.COMPUTER, 2),
            ),
            RuleConfig(),
            seed = 1L,
        )
        assertEquals(listOf(3, 0, 1), s3.seatCorners)

        val s4 = engine.initialState(
            listOf(
                PlayerSeat(0, "You", SeatKind.HUMAN, 0),
                PlayerSeat(1, "AI 1", SeatKind.COMPUTER, 1),
                PlayerSeat(2, "AI 2", SeatKind.COMPUTER, 2),
                PlayerSeat(3, "AI 3", SeatKind.COMPUTER, 3),
            ),
            RuleConfig(),
            seed = 1L,
        )
        assertEquals(listOf(3, 0, 1, 2), s4.seatCorners)

        // Verify localSeatIndex rotation helper always places local seat at visual Bottom-Left (3)
        for (localIdx in s4.seats.indices) {
            val steps = LudoState.rotationStepsToBottomLeft(s4.seatCorners[localIdx])
            assertEquals(3, LudoState.visualCorner(s4.seatCorners[localIdx], steps))
            assertEquals(s4.seatCorners[localIdx], LudoState.logicalCornerForVisual(3, steps))

            val metrics = LudoBoardMetrics.fromCanvas(900f, 900f, rotationStepsCW = steps)
            val movableState = s4.copy(
                currentSeatIndex = localIdx,
                currentRoll = 6,
                phase = TurnPhase.WAITING_FOR_MOVE,
            )
            val (tx, ty) = metrics.tokenVisualCenter(movableState, localIdx, 0)
            // Visual token for local seat in yard MUST sit in Bottom-Left quadrant (x < mid, y > mid)
            assertTrue("Expected x < 450 for local seat $localIdx, got $tx", tx < 450f)
            assertTrue("Expected y > 450 for local seat $localIdx, got $ty", ty > 450f)
            // Rotated hit-test MUST match visual center accurately
            val hit = LudoHitTester.hitTestToken(tx, ty, metrics, movableState, localIdx, engine)
            assertEquals(LudoHitResult.ValidToken(0), hit)
        }
    }

    @Test
    fun sholoRotatedBoardFlipsCoordinatesAndHitTestsAccurately() {
        val normal = SholoBoardMetrics.fromCanvas(720f, 1100f, rotate180 = false)
        val flipped = SholoBoardMetrics.fromCanvas(720f, 1100f, rotate180 = true)
        val topCorner = SholoTopology.nodeIdAt(0, 0)!!
        val bottomCorner = SholoTopology.nodeIdAt(8, 4)!!

        val (tx, ty) = normal.nodeCenter(topCorner)
        val (bx, by) = flipped.nodeCenter(bottomCorner)
        assertEquals(tx, bx, 0.01f)
        assertEquals(ty, by, 0.01f)

        val (fTopX, fTopY) = flipped.nodeCenter(topCorner)
        assertEquals(SholoHitResult.Node(topCorner), SholoGutiHitTester.hitTestNode(fTopX, fTopY, flipped))
    }

    @Test
    fun dotsTimerExpiryAutoPlaysLegalEdgeAndBlocksDuplicateOrPausedExpiry() = runTest {
        var fakeNow = 10_000L
        val app = RuntimeEnvironment.getApplication()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val repo = BoardNestRepository(app)
        val feedback = FeedbackManager(app).apply {
            soundEnabled = false
            vibrationEnabled = false
        }
        val controller = GameSessionController(repo, feedback, scope, clockMs = { fakeNow })

        controller.startNewDotsMatch(passAndPlaySeats(), MatchMode.PASS_AND_PLAY, Difficulty.MEDIUM, RuleConfig())
        runCurrent()

        val initialSeq = controller.session.value.seq
        assertEquals(0L, initialSeq)
        assertEquals(GameSessionController.DOTS_TURN_SECONDS, controller.session.value.turnTimeTotalSec)

        // While paused, expiry must be rejected cleanly
        controller.setPaused(true)
        assertFalse(controller.onTurnTimerExpired(GameId.DOTS_AND_BOXES, initialSeq))
        assertEquals(0, controller.session.value.movesMade)

        // While backgrounded, expiry must also be rejected cleanly
        controller.setPaused(false)
        controller.onAppBackgrounded()
        assertFalse(controller.onTurnTimerExpired(GameId.DOTS_AND_BOXES, initialSeq))
        controller.onAppForegrounded()

        // Valid expiry auto-claims exactly 1 legal edge and advances seq
        assertTrue(controller.onTurnTimerExpired(GameId.DOTS_AND_BOXES, initialSeq))
        val after = controller.session.value
        assertEquals(1, after.movesMade)
        assertEquals(1, after.timeoutCountBySeat[0])
        assertEquals(GameSessionController.TOAST_TIME_UP, after.toastMessageKey)
        assertEquals(1, after.state!!.currentSeatIndex)

        // Duplicate stale expiry call MUST be ignored (no double-turn)
        assertFalse(controller.onTurnTimerExpired(GameId.DOTS_AND_BOXES, initialSeq))
        assertEquals(1, controller.session.value.movesMade)

        // Toast auto-clears after AUTO_MOVE_TOAST_MS
        advanceTimeBy(GameSessionController.AUTO_MOVE_TOAST_MS + 100L)
        runCurrent()
        controller.exitWithoutSaving()
    }

    @Test
    fun ludoTimerExpiryAutoRollsAndDoesNotDoubleFire() = runTest {
        var fakeNow = 20_000L
        val app = RuntimeEnvironment.getApplication()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val repo = BoardNestRepository(app)
        val feedback = FeedbackManager(app).apply {
            soundEnabled = false
            vibrationEnabled = false
        }
        val controller = GameSessionController(repo, feedback, scope, clockMs = { fakeNow })

        controller.startNewLudoMatch(passAndPlaySeats(), MatchMode.PASS_AND_PLAY, Difficulty.MEDIUM, RuleConfig())
        runCurrent()

        val seq0 = controller.ludoSession.value.seq
        assertEquals(TurnPhase.WAITING_FOR_ROLL, controller.ludoSession.value.state!!.phase)
        assertEquals(GameSessionController.LUDO_TURN_SECONDS, controller.ludoSession.value.turnTimeTotalSec)

        assertTrue(controller.onTurnTimerExpired(GameId.LUDO, seq0))
        val afterRoll = controller.ludoSession.value
        assertEquals(1, afterRoll.state!!.totalRollCount())
        assertEquals(1, afterRoll.timeoutCountBySeat[0])
        assertEquals(GameSessionController.TOAST_TIME_UP, afterRoll.toastMessageKey)
        assertEquals(TurnPhase.WAITING_FOR_MOVE, afterRoll.state.phase)

        // Duplicate expiry on old seq is ignored
        assertFalse(controller.onTurnTimerExpired(GameId.LUDO, seq0))

        // If roll produced legal moves, a fresh 30s timer starts for token selection and expiry moves cleanly
        if (afterRoll.state.statusCode != "NO_MOVES") {
            val seq1 = afterRoll.seq
            assertEquals(GameSessionController.LUDO_TURN_SECONDS, afterRoll.turnTimeTotalSec)
            assertTrue(controller.onTurnTimerExpired(GameId.LUDO, seq1))
            assertEquals(2, controller.ludoSession.value.timeoutCountBySeat[0])
        }
        controller.exitWithoutSaving()
    }

    @Test
    fun sholoGutiTimerExpiryPlaysLegalMoveAndBlocksDuplicateExpiry() = runTest {
        var fakeNow = 30_000L
        val app = RuntimeEnvironment.getApplication()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val repo = BoardNestRepository(app)
        val feedback = FeedbackManager(app).apply {
            soundEnabled = false
            vibrationEnabled = false
        }
        val controller = GameSessionController(repo, feedback, scope, clockMs = { fakeNow })

        controller.startNewSholoMatch(passAndPlaySeats(), MatchMode.PASS_AND_PLAY, Difficulty.MEDIUM, RuleConfig())
        runCurrent()

        val seq0 = controller.sholoSession.value.seq
        assertEquals(GameSessionController.SHOLO_TURN_SECONDS, controller.sholoSession.value.turnTimeTotalSec)

        assertTrue(controller.onTurnTimerExpired(GameId.SHOLO_GUTI, seq0))
        val after = controller.sholoSession.value
        assertEquals(1, after.movesMade)
        assertEquals(1, after.timeoutCountBySeat[0])
        assertEquals(GameSessionController.TOAST_TIME_UP, after.toastMessageKey)
        assertEquals(1, after.state!!.currentSeatIndex)

        // Stale expiry ignored
        assertFalse(controller.onTurnTimerExpired(GameId.SHOLO_GUTI, seq0))
        assertEquals(1, controller.sholoSession.value.movesMade)
        controller.exitWithoutSaving()
    }
}
