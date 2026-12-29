package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.app.session.LudoMoveAnimation
import com.example.app.session.LudoSessionUiState
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import com.example.data.AppSettings
import com.example.data.PlayerProfile
import com.example.games.ludo.GridCoord
import com.example.games.ludo.LudoBoardMetrics
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoHitResult
import com.example.games.ludo.LudoHitTester
import com.example.games.ludo.LudoState
import com.example.ui.components.LudoDice3D
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.TurnToastPill
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatGold
import com.example.ui.theme.SeatShapes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Classic high-contrast Ludo visual palette matching the reference layout:
// TL Yellow/Gold, TR Red, BR Green, BL Blue (local user always bottom-left)
private val LudoNavyCenter = Color(0xFF12326B)
private val LudoNavyEdge = Color(0xFF0A1A3A)
private val LudoYellow = Color(0xFFF0B608)
private val LudoRed = Color(0xFFD63329)
private val LudoGreen = Color(0xFF1D9640)
private val LudoBlue = Color(0xFF1972C4)
private val LudoLineDark = Color(0xFF1F2730)
private val LudoPedestal = Color(0xFFD2D5DA)

private fun ludoColorForVisualCorner(visualCorner: Int): Color = when (visualCorner.mod(4)) {
    0 -> LudoYellow // Top-Left
    1 -> LudoRed    // Top-Right
    2 -> LudoGreen  // Bottom-Right
    else -> LudoBlue // Bottom-Left (local user)
}

@Composable
fun LudoScreen(
    session: LudoSessionUiState,
    engine: LudoEngine,
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onRollDie: () -> Unit,
    onTokenTap: (Int) -> Unit,
    onBlockedTap: () -> Unit,
    onPause: () -> Unit,
    onExitZeroMove: () -> Unit,
    localSeatIndex: Int = 0,
    isMultiplayer: Boolean = false,
    pendingRollAck: Boolean = false,
    connectionStatus: com.example.multiplayer.session.ConnectionStatus? = null,
    multiplayerOverlayTop: (@Composable () -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onDieSettled: () -> Unit = {},
) {
    val state = session.state
    if (state == null) {
        LaunchedEffect(Unit) { onExitZeroMove() }
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    var showRulesDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    BackHandler {
        if (session.movesMade == 0) onExitZeroMove() else onPause()
    }

    val safeLocalSeat = localSeatIndex.coerceIn(0, state.seats.lastIndex)
    val rotationStepsCW = LudoState.rotationStepsToBottomLeft(state.seatCorners[safeLocalSeat])
    val visualCornerForSeat: (Int) -> Int = { sIdx ->
        LudoState.visualCorner(state.seatCorners[sIdx], rotationStepsCW)
    }
    val seatForVisualCorner: (Int) -> PlayerSeat? = { visualCorner ->
        val logicalCorner = LudoState.logicalCornerForVisual(visualCorner, rotationStepsCW)
        val idx = state.seatCorners.indexOf(logicalCorner)
        if (idx >= 0) state.seats.getOrNull(idx) else null
    }
    val currentVisualCorner = visualCornerForSeat(state.currentSeatIndex)
    val activeColor = ludoColorForVisualCorner(currentVisualCorner)
    val isFaceToFace = !isMultiplayer && settings.faceToFaceEnabled && session.mode == MatchMode.PASS_AND_PLAY
    val isLocalTurn = !isMultiplayer || state.currentSeatIndex == safeLocalSeat

    val pulseTransition = rememberInfiniteTransition(label = "ludo_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(680, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_scale",
    )

    val textMeasurer = rememberTextMeasurer()
    var canvasWidth by remember { mutableIntStateOf(0) }
    var canvasHeight by remember { mutableIntStateOf(0) }
    var previewTokenIndex by remember { mutableStateOf<Int?>(null) }

    // Drive step-by-step hop animation strictly in Compose using activeMoveAnim
    val hopAnim = session.activeMoveAnim
    val hopProgress = remember(hopAnim?.id) { Animatable(0f) }
    val captureProgress = remember(hopAnim?.id) { Animatable(0f) }
    val homeRingProgress = remember(hopAnim?.id) { Animatable(0f) }

    LaunchedEffect(hopAnim?.id) {
        if (hopAnim != null && hopAnim.path.isNotEmpty()) {
            hopProgress.snapTo(0f)
            val totalSteps = hopAnim.path.size
            val stepMs = if (hopAnim.fromYard) 240 else 160
            hopProgress.animateTo(
                targetValue = totalSteps.toFloat(),
                animationSpec = tween(durationMillis = totalSteps * stepMs, easing = LinearEasing),
            )
            if (hopAnim.capturedVictims.isNotEmpty()) {
                captureProgress.snapTo(0f)
                captureProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 580, easing = FastOutSlowInEasing),
                )
            } else if (hopAnim.toHome) {
                homeRingProgress.snapTo(0f)
                homeRingProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestOnTokenTap by rememberUpdatedState(onTokenTap)
    val latestOnBlocked by rememberUpdatedState(onBlockedTap)
    val latestBlockedInput by rememberUpdatedState(session.isAiThinking || session.isRolling || session.isAnimatingToken)
    val latestIsLocalTurn by rememberUpdatedState(isLocalTurn)
    val latestRotationStepsCW by rememberUpdatedState(rotationStepsCW)

    val currentSeat = state.seats.getOrNull(state.currentSeatIndex)
    val statusText = when {
        session.bannerCode == "TRIPLE_SIX" -> stringResource(R.string.ludo_triple_six)
        session.bannerCode == "NO_MOVES" -> stringResource(R.string.ludo_no_moves)
        session.bannerCode == "CAPTURED" -> "Captured! Bonus roll"
        session.bannerCode == "HOME" -> "Home! Bonus roll"
        session.bannerCode == "BONUS_TURN" -> stringResource(R.string.bonus_turn)
        session.isAiThinking -> stringResource(R.string.thinking)
        state.phase == TurnPhase.WAITING_FOR_ROLL && currentSeat?.kind == SeatKind.HUMAN && !session.isRolling -> stringResource(R.string.ludo_tap_die)
        state.phase == TurnPhase.WAITING_FOR_MOVE && currentSeat?.kind == SeatKind.HUMAN && !session.isAnimatingToken -> stringResource(R.string.ludo_choose_token)
        else -> ""
    }

    val hopLiftMaxPx = with(density) { 11.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(LudoNavyCenter, LudoNavyEdge),
                    radius = 1200f,
                ),
            ),
    ) {
        // Subtle geometric royal-navy diamond backdrop pattern
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 64.dp.toPx()
            val stroke = Color.White.copy(alpha = 0.032f)
            var y = 0f
            while (y < size.height + step) {
                var x = 0f
                while (x < size.width + step) {
                    val p = Path().apply {
                        moveTo(x, y - step * 0.4f)
                        lineTo(x + step * 0.4f, y)
                        lineTo(x, y + step * 0.4f)
                        lineTo(x - step * 0.4f, y)
                        close()
                    }
                    drawPath(p, color = stroke, style = Stroke(width = 1.dp.toPx()))
                    x += step
                }
                y += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (multiplayerOverlayTop != null) {
                Box(modifier = Modifier.widthIn(max = 540.dp)) {
                    multiplayerOverlayTop()
                }
            }

            // Slim 48dp top utility bar: Left Menu/Pause, Right Help (?) + 4dp + Dark Settings Gear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .widthIn(max = 540.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ludo_pause_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF142442))
                            .border(1.dp, Color(0xFF284270), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = stringResource(R.string.pause),
                            tint = BnTextPrimary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                // Compact live status badge in center
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (session.toastMessageKey != null) {
                        TurnToastPill(
                            toastMessageKey = session.toastMessageKey,
                            accentColor = activeColor,
                        )
                    } else {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = statusText.isNotEmpty(),
                            enter = fadeIn(tween(140)),
                            exit = fadeOut(tween(120)),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0E1D3B).copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, activeColor.copy(alpha = 0.65f)),
                            ) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = BnTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { showRulesDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ludo_help_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF142442))
                                .border(1.dp, Color(0xFF284270), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HelpOutline,
                                contentDescription = stringResource(R.string.how_to_play),
                                tint = BnTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (isMultiplayer && connectionStatus != null) {
                        ConnectionStatusDot(status = connectionStatus)
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    SettingsGearButton(
                        onClick = onOpenSettings,
                        visualSize = 40.dp,
                        iconSize = 19.dp,
                        tag = "ludo_settings_icon_button",
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Top external corner Avatar + side-by-side 3D Dice Boxes (TL Yellow / TR Red)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tlSeat = seatForVisualCorner(0)
                val trSeat = seatForVisualCorner(1)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (tlSeat != null) {
                        LudoExternalSeatPod(
                            seat = tlSeat,
                            accentColor = ludoColorForVisualCorner(0),
                            isActive = state.currentSeatIndex == tlSeat.seatIndex,
                            canRoll = state.currentSeatIndex == tlSeat.seatIndex &&
                                (!isMultiplayer || tlSeat.seatIndex == localSeatIndex) &&
                                state.phase == TurnPhase.WAITING_FOR_ROLL &&
                                tlSeat.kind == SeatKind.HUMAN &&
                                !session.isRolling && !session.isAiThinking && !session.isAnimatingToken &&
                                !pendingRollAck,
                            isRolling = session.isRolling && state.currentSeatIndex == tlSeat.seatIndex,
                            dieValue = if (state.currentSeatIndex == tlSeat.seatIndex) {
                                if (session.isRolling) session.dieDisplayValue else (state.currentRoll ?: session.dieDisplayValue)
                            } else 6,
                            rollTriggerKey = session.rollTriggerKey,
                            remainingSec = if (state.currentSeatIndex == tlSeat.seatIndex) session.turnTimeRemainingSec else 0,
                            totalSec = if (state.currentSeatIndex == tlSeat.seatIndex) session.turnTimeTotalSec else 0,
                            alignRight = false,
                            rotated = isFaceToFace,
                            avatarBitmap = if (tlSeat.seatIndex == 0 && tlSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                            onRoll = { if (isLocalTurn) onRollDie() },
                            onDieSettled = onDieSettled,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (trSeat != null) {
                        LudoExternalSeatPod(
                            seat = trSeat,
                            accentColor = ludoColorForVisualCorner(1),
                            isActive = state.currentSeatIndex == trSeat.seatIndex,
                            canRoll = state.currentSeatIndex == trSeat.seatIndex &&
                                (!isMultiplayer || trSeat.seatIndex == localSeatIndex) &&
                                state.phase == TurnPhase.WAITING_FOR_ROLL &&
                                trSeat.kind == SeatKind.HUMAN &&
                                !session.isRolling && !session.isAiThinking && !session.isAnimatingToken &&
                                !pendingRollAck,
                            isRolling = session.isRolling && state.currentSeatIndex == trSeat.seatIndex,
                            dieValue = if (state.currentSeatIndex == trSeat.seatIndex) {
                                if (session.isRolling) session.dieDisplayValue else (state.currentRoll ?: session.dieDisplayValue)
                            } else 6,
                            rollTriggerKey = session.rollTriggerKey,
                            remainingSec = if (state.currentSeatIndex == trSeat.seatIndex) session.turnTimeRemainingSec else 0,
                            totalSec = if (state.currentSeatIndex == trSeat.seatIndex) session.turnTimeTotalSec else 0,
                            alignRight = true,
                            rotated = isFaceToFace,
                            avatarBitmap = if (trSeat.seatIndex == 0 && trSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                            onRoll = { if (isLocalTurn) onRollDie() },
                            onDieSettled = onDieSettled,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main Classic White 15x15 Ludo Board framed crisply
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 540.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(2.5.dp, Color(0xFF0A162D)),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .testTag("ludo_board_canvas")
                            .onSizeChanged {
                                canvasWidth = it.width
                                canvasHeight = it.height
                            }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (latestBlockedInput) return@awaitEachGesture
                                    val s = latestState
                                    if (s.phase != TurnPhase.WAITING_FOR_MOVE) return@awaitEachGesture
                                    if (!latestIsLocalTurn) return@awaitEachGesture
                                    val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return@awaitEachGesture
                                    if (seat.kind != SeatKind.HUMAN) return@awaitEachGesture
                                    val metrics = LudoBoardMetrics.fromCanvas(
                                        width = canvasWidth.toFloat(),
                                        height = canvasHeight.toFloat(),
                                        paddingFraction = 0.005f,
                                        rotationStepsCW = latestRotationStepsCW,
                                    )
                                    val primaryId = down.id
                                    val hit = LudoHitTester.hitTestToken(down.position.x, down.position.y, metrics, s, seat.seatIndex, engine)
                                    when (hit) {
                                        is LudoHitResult.ValidToken -> {
                                            previewTokenIndex = hit.tokenIndex
                                            down.consume()
                                            var activeCandidate: Int? = hit.tokenIndex
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == primaryId } ?: break
                                                if (!change.pressed) {
                                                    if (activeCandidate != null) {
                                                        latestOnTokenTap(activeCandidate)
                                                    }
                                                    previewTokenIndex = null
                                                    break
                                                }
                                                val reHit = LudoHitTester.hitTestToken(change.position.x, change.position.y, metrics, s, seat.seatIndex, engine)
                                                activeCandidate = if (reHit is LudoHitResult.ValidToken && reHit.tokenIndex == hit.tokenIndex) {
                                                    hit.tokenIndex
                                                } else {
                                                    null
                                                }
                                                previewTokenIndex = activeCandidate
                                            }
                                        }
                                        LudoHitResult.BlockedToken -> latestOnBlocked()
                                        LudoHitResult.None -> Unit
                                    }
                                }
                            },
                    ) {
                        val metrics = LudoBoardMetrics.fromCanvas(
                            width = size.width,
                            height = size.height,
                            paddingFraction = 0.005f,
                            rotationStepsCW = rotationStepsCW,
                        )
                        drawReferenceLudoBoard(
                            metrics = metrics,
                            state = state,
                            engine = engine,
                            seatForVisualCorner = seatForVisualCorner,
                            pulseScale = pulse,
                            previewTokenIndex = previewTokenIndex,
                            moveHints = settings.moveHintsEnabled,
                            colorBlindMarks = settings.colorBlindMarksEnabled,
                            textMeasurer = textMeasurer,
                            hopAnim = hopAnim,
                            hopProgress = hopProgress.value,
                            captureProgress = captureProgress.value,
                            homeRingProgress = homeRingProgress.value,
                            hopLiftMaxPx = hopLiftMaxPx,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Bottom external corner Avatar + side-by-side 3D Dice Boxes (BL Blue / BR Green)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val blSeat = seatForVisualCorner(3)
                val brSeat = seatForVisualCorner(2)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (blSeat != null) {
                        LudoExternalSeatPod(
                            seat = blSeat,
                            accentColor = ludoColorForVisualCorner(3),
                            isActive = state.currentSeatIndex == blSeat.seatIndex,
                            canRoll = state.currentSeatIndex == blSeat.seatIndex &&
                                (!isMultiplayer || blSeat.seatIndex == localSeatIndex) &&
                                state.phase == TurnPhase.WAITING_FOR_ROLL &&
                                blSeat.kind == SeatKind.HUMAN &&
                                !session.isRolling && !session.isAiThinking && !session.isAnimatingToken &&
                                !pendingRollAck,
                            isRolling = session.isRolling && state.currentSeatIndex == blSeat.seatIndex,
                            dieValue = if (state.currentSeatIndex == blSeat.seatIndex) {
                                if (session.isRolling) session.dieDisplayValue else (state.currentRoll ?: session.dieDisplayValue)
                            } else 6,
                            rollTriggerKey = session.rollTriggerKey,
                            remainingSec = if (state.currentSeatIndex == blSeat.seatIndex) session.turnTimeRemainingSec else 0,
                            totalSec = if (state.currentSeatIndex == blSeat.seatIndex) session.turnTimeTotalSec else 0,
                            alignRight = false,
                            rotated = false,
                            avatarBitmap = if (blSeat.seatIndex == 0 && blSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                            onRoll = { if (isLocalTurn) onRollDie() },
                            onDieSettled = onDieSettled,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (brSeat != null) {
                        LudoExternalSeatPod(
                            seat = brSeat,
                            accentColor = ludoColorForVisualCorner(2),
                            isActive = state.currentSeatIndex == brSeat.seatIndex,
                            canRoll = state.currentSeatIndex == brSeat.seatIndex &&
                                (!isMultiplayer || brSeat.seatIndex == localSeatIndex) &&
                                state.phase == TurnPhase.WAITING_FOR_ROLL &&
                                brSeat.kind == SeatKind.HUMAN &&
                                !session.isRolling && !session.isAiThinking && !session.isAnimatingToken &&
                                !pendingRollAck,
                            isRolling = session.isRolling && state.currentSeatIndex == brSeat.seatIndex,
                            dieValue = if (state.currentSeatIndex == brSeat.seatIndex) {
                                if (session.isRolling) session.dieDisplayValue else (state.currentRoll ?: session.dieDisplayValue)
                            } else 6,
                            rollTriggerKey = session.rollTriggerKey,
                            remainingSec = if (state.currentSeatIndex == brSeat.seatIndex) session.turnTimeRemainingSec else 0,
                            totalSec = if (state.currentSeatIndex == brSeat.seatIndex) session.turnTimeTotalSec else 0,
                            alignRight = true,
                            rotated = false,
                            avatarBitmap = if (brSeat.seatIndex == 0 && brSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                            onRoll = { if (isLocalTurn) onRollDie() },
                            onDieSettled = onDieSettled,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showRulesDialog) {
        AlertDialog(
            onDismissRequest = { showRulesDialog = false },
            containerColor = BnSurface,
            title = {
                Text(
                    text = stringResource(R.string.ludo_rules_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = BnGold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ludo_rules_1), style = MaterialTheme.typography.bodyMedium, color = BnTextPrimary)
                    Text(stringResource(R.string.ludo_rules_2), style = MaterialTheme.typography.bodyMedium, color = BnTextPrimary)
                    Text(stringResource(R.string.ludo_rules_3), style = MaterialTheme.typography.bodyMedium, color = BnTextPrimary)
                    Text(stringResource(R.string.ludo_rules_4), style = MaterialTheme.typography.bodyMedium, color = BnTextPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = { showRulesDialog = false }) {
                    Text(stringResource(R.string.close), color = BnGold)
                }
            },
        )
    }
}

@Composable
private fun LudoExternalSeatPod(
    seat: PlayerSeat,
    accentColor: Color,
    isActive: Boolean,
    canRoll: Boolean,
    isRolling: Boolean,
    dieValue: Int,
    rollTriggerKey: Int,
    remainingSec: Int,
    totalSec: Int,
    alignRight: Boolean,
    rotated: Boolean,
    avatarBitmap: Bitmap?,
    onRoll: () -> Unit,
    onDieSettled: () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val activeAlpha = if (isActive) 1f else 0.45f
    val showCountdownBadge = isActive && remainingSec in 1..10
    val ringColor = when {
        remainingSec in 1..5 -> SeatCoral
        remainingSec in 6..10 -> SeatGold
        else -> accentColor
    }
    val fraction = if (isActive && totalSec > 0 && remainingSec > 0) {
        (remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val glowAlpha = if (isActive && !reducedMotion) {
        val glowTransition = rememberInfiniteTransition(label = "ludo_pod_glow_${seat.seatIndex}")
        val g by glowTransition.animateFloat(
            initialValue = 0.22f,
            targetValue = 0.58f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ludo_pod_glow_alpha",
        )
        g
    } else if (isActive) {
        0.34f
    } else {
        0f
    }

    val avatarBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isActive) Color(0xFF142A52) else Color(0xFF0E1B33))
                .border(
                    width = if (isActive) 2.2.dp else 1.dp,
                    color = if (isActive) accentColor else Color(0xFF28406B),
                    shape = RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap.asImageBitmap(),
                    contentDescription = seat.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Crisp high-contrast monogram (no green tint glitch!)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(accentColor.copy(alpha = 0.28f), Color(0xFF0E1D3A)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = seat.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    val diceBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier.size(62.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isActive && glowAlpha > 0f) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRoundRect(
                        color = accentColor.copy(alpha = glowAlpha),
                        topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                        size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
                        cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx()),
                        style = Stroke(width = 2.4.dp.toPx()),
                    )
                    drawRoundRect(
                        color = accentColor.copy(alpha = glowAlpha * 0.24f),
                        topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                        size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    )
                }
            }
            if (isActive && totalSec > 0 && remainingSec > 0) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val strokePx = 2.6.dp.toPx()
                    val pad = strokePx / 2f
                    val rrPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = pad,
                                top = pad,
                                right = size.width - pad,
                                bottom = size.height - pad,
                                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                            ),
                        )
                    }
                    drawPath(rrPath, color = Color.White.copy(alpha = 0.14f), style = Stroke(width = strokePx))
                    val pm = PathMeasure()
                    pm.setPath(rrPath, false)
                    val seg = Path()
                    pm.getSegment(0f, pm.length * fraction, seg, true)
                    drawPath(seg, color = ringColor, style = Stroke(width = strokePx, cap = StrokeCap.Round))
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isActive) Color(0xFF1A315E) else Color(0xFF0E1C36),
                border = BorderStroke(if (canRoll) 1.8.dp else 1.dp, if (canRoll) accentColor else Color(0xFF28406B)),
                modifier = Modifier.size(52.dp),
            ) {
                LudoDice3D(
                    targetValue = dieValue,
                    rollTriggerKey = rollTriggerKey,
                    isRolling = isRolling,
                    isActive = isActive,
                    canRoll = canRoll,
                    accentColor = accentColor,
                    onRoll = onRoll,
                    onSettle = onDieSettled,
                    size = 50.dp,
                    testTag = if (isActive) "ludo_die_active" else "ludo_die_seat_${seat.seatIndex}",
                )
            }

            AnimatedVisibility(
                visible = showCountdownBadge,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ringColor,
                ) {
                    Text(
                        text = remainingSec.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = BnBackground,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .graphicsLayer {
                rotationZ = if (rotated) 180f else 0f
                alpha = activeAlpha
            }
            .testTag("ludo_seat_pod_${seat.seatIndex}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (alignRight) {
            diceBox()
            avatarBox()
        } else {
            avatarBox()
            diceBox()
        }
    }
}

private fun DrawScope.drawReferenceLudoBoard(
    metrics: LudoBoardMetrics,
    state: LudoState,
    engine: LudoEngine,
    seatForVisualCorner: (Int) -> PlayerSeat?,
    pulseScale: Float,
    previewTokenIndex: Int?,
    moveHints: Boolean,
    colorBlindMarks: Boolean,
    textMeasurer: TextMeasurer,
    hopAnim: LudoMoveAnimation?,
    hopProgress: Float,
    captureProgress: Float,
    homeRingProgress: Float,
    hopLiftMaxPx: Float,
) {
    val c = metrics.cellSize
    val ox = metrics.originX
    val oy = metrics.originY
    val rot = metrics.rotationStepsCW

    // Pure white base for the entire 15x15 cross board
    drawRect(color = Color.White, topLeft = Offset(ox, oy), size = Size(metrics.boardSize, metrics.boardSize))

    // Draw the 4 classic 6x6 corner yards + white inner rounded box + 4 light-grey pedestals + integrated name label
    val yardPositions = listOf(0 to 0, 0 to 9, 9 to 9, 9 to 0) // TL, TR, BR, BL
    yardPositions.forEachIndexed { visualCorner, (r0, c0) ->
        val yColor = ludoColorForVisualCorner(visualCorner)
        val xLeft = ox + c0 * c
        val yTop = oy + r0 * c
        drawRect(color = yColor, topLeft = Offset(xLeft, yTop), size = Size(6 * c, 6 * c))
        drawRect(color = LudoLineDark, topLeft = Offset(xLeft, yTop), size = Size(6 * c, 6 * c), style = Stroke(width = 1.6f))

        // Crisp white inner square with soft rounded corners + subtle recessed inner bevel
        val innerPad = c * 0.92f
        val innerSize = 6 * c - innerPad * 2f
        val innerCorner = CornerRadius(c * 0.36f, c * 0.36f)
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.20f),
            topLeft = Offset(xLeft + innerPad - 1.5f, yTop + innerPad - 1.5f),
            size = Size(innerSize + 3f, innerSize + 3f),
            cornerRadius = innerCorner,
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(xLeft + innerPad, yTop + innerPad),
            size = Size(innerSize, innerSize),
            cornerRadius = innerCorner,
        )
        // Top-left inner recess shadow + bottom-right bright lip
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.Black.copy(alpha = 0.14f), Color.Transparent, Color.White.copy(alpha = 0.7f)),
                start = Offset(xLeft + innerPad, yTop + innerPad),
                end = Offset(xLeft + innerPad + innerSize, yTop + innerPad + innerSize),
            ),
            topLeft = Offset(xLeft + innerPad + 1f, yTop + innerPad + 1f),
            size = Size(innerSize - 2f, innerSize - 2f),
            cornerRadius = innerCorner,
            style = Stroke(width = 2.6f),
        )
        drawRoundRect(
            color = LudoLineDark.copy(alpha = 0.28f),
            topLeft = Offset(xLeft + innerPad, yTop + innerPad),
            size = Size(innerSize, innerSize),
            cornerRadius = innerCorner,
            style = Stroke(width = 1.2f),
        )

        // 4 soft grey circular pedestals (#D2D5DA) with subtle recessed cup bevel
        val pedestalOffsets = listOf(1.92f to 1.92f, 1.92f to 4.08f, 4.08f to 1.92f, 4.08f to 4.08f)
        pedestalOffsets.forEach { (pr, pc) ->
            val center = Offset(xLeft + pc * c, yTop + pr * c)
            val pRad = c * 0.60f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFC2C6CD), LudoPedestal, Color(0xFFE7E9ED)),
                    center = Offset(center.x + pRad * 0.18f, center.y + pRad * 0.18f),
                    radius = pRad * 1.25f,
                ),
                radius = pRad,
                center = center,
            )
            drawArc(
                color = Color.Black.copy(alpha = 0.20f),
                startAngle = 160f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(center.x - pRad, center.y - pRad),
                size = Size(pRad * 2f, pRad * 2f),
                style = Stroke(width = 1.8f, cap = StrokeCap.Round),
            )
            drawArc(
                color = Color.White.copy(alpha = 0.72f),
                startAngle = -20f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(center.x - pRad, center.y - pRad),
                size = Size(pRad * 2f, pRad * 2f),
                style = Stroke(width = 1.4f, cap = StrokeCap.Round),
            )
            drawCircle(color = yColor.copy(alpha = 0.35f), radius = c * 0.44f, center = center, style = Stroke(width = c * 0.08f))
        }

        // Integrated seat name inside the colored border strip (top edge for top yards, bottom edge for bottom yards)
        val seat = seatForVisualCorner(visualCorner)
        if (seat != null) {
            val isTopYard = visualCorner == 0 || visualCorner == 1
            val labelY = if (isTopYard) yTop + c * 0.46f else yTop + c * 5.54f
            val labelStyle = TextStyle(
                color = Color.White,
                fontSize = (c * 0.40f).toSp(),
                fontWeight = FontWeight.Bold,
            )
            val measured = textMeasurer.measure(
                text = seat.name.take(12),
                style = labelStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val labelLeft = (xLeft + 3f * c - measured.size.width / 2f).coerceIn(xLeft + 6f, xLeft + 6f * c - measured.size.width - 6f)
            val labelTop = labelY - measured.size.height / 2f
            // Subtle dark drop shadow for crisp readability on yellow/green
            drawText(
                textLayoutResult = textMeasurer.measure(
                    text = seat.name.take(12),
                    style = labelStyle.copy(color = Color.Black.copy(alpha = 0.42f)),
                    maxLines = 1,
                ),
                topLeft = Offset(labelLeft + 1.1f, labelTop + 1.3f),
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(labelLeft, labelTop),
            )
        }
    }

    // Draw outer track squares (white cells w/ #1F2730 hairline borders + colored start squares + safe stars)
    LudoState.OUTER_TRACK.forEachIndexed { idx, coord ->
        val visualCoord = LudoState.rotateGridCoordCW(coord, rot)
        val startOwnerVisualCorner = LudoState.START_INDICES.indexOf(idx).takeIf { it >= 0 }?.let {
            LudoState.visualCorner(it, rot)
        }
        val fillColor = if (startOwnerVisualCorner != null) {
            ludoColorForVisualCorner(startOwnerVisualCorner)
        } else {
            Color.White
        }
        val cellLeft = ox + visualCoord.col * c
        val cellTop = oy + visualCoord.row * c
        drawRect(color = fillColor, topLeft = Offset(cellLeft, cellTop), size = Size(c, c))
        drawRect(color = LudoLineDark, topLeft = Offset(cellLeft, cellTop), size = Size(c, c), style = Stroke(width = 1.0f))

        if (idx in LudoState.SAFE_STAR_INDICES) {
            val center = Offset(cellLeft + c * 0.5f, cellTop + c * 0.5f)
            val starFill = if (startOwnerVisualCorner != null) Color.White else Color.Transparent
            val starStroke = if (startOwnerVisualCorner != null) Color.White else Color(0xFF5A6572)
            drawFivePointStar(center = center, outerR = c * 0.34f, innerR = c * 0.15f, fill = starFill, stroke = starStroke)
        }
    }

    // Draw colored home lanes + subtle white borders
    for (logicalCorner in 0..3) {
        val visualCorner = LudoState.visualCorner(logicalCorner, rot)
        val laneColor = ludoColorForVisualCorner(visualCorner)
        LudoState.HOME_LANES[logicalCorner]?.forEach { coord ->
            val vc = LudoState.rotateGridCoordCW(coord, rot)
            val left = ox + vc.col * c
            val top = oy + vc.row * c
            drawRect(color = laneColor, topLeft = Offset(left, top), size = Size(c, c))
            drawRect(color = LudoLineDark, topLeft = Offset(left, top), size = Size(c, c), style = Stroke(width = 1.0f))
        }
    }

    // Colored entry chevrons pointing into each home lane: > left, v top, < right, ^ bottom
    drawEntryChevron(Offset(ox + 0.5f * c, oy + 7.5f * c), c * 0.24f, ludoColorForVisualCorner(0), angleDeg = 0f)
    drawEntryChevron(Offset(ox + 7.5f * c, oy + 0.5f * c), c * 0.24f, ludoColorForVisualCorner(1), angleDeg = 90f)
    drawEntryChevron(Offset(ox + 14.5f * c, oy + 7.5f * c), c * 0.24f, ludoColorForVisualCorner(2), angleDeg = 180f)
    drawEntryChevron(Offset(ox + 7.5f * c, oy + 14.5f * c), c * 0.24f, ludoColorForVisualCorner(3), angleDeg = 270f)

    // 4-triangle center finish square with crisp dark seams
    val cx = ox + 7.5f * c
    val cy = oy + 7.5f * c
    val tl = Offset(ox + 6f * c, oy + 6f * c)
    val tr = Offset(ox + 9f * c, oy + 6f * c)
    val br = Offset(ox + 9f * c, oy + 9f * c)
    val bl = Offset(ox + 6f * c, oy + 9f * c)
    val triangles = listOf(
        Triple(tl, bl, Offset(cx, cy)) to ludoColorForVisualCorner(0),
        Triple(tl, tr, Offset(cx, cy)) to ludoColorForVisualCorner(1),
        Triple(tr, br, Offset(cx, cy)) to ludoColorForVisualCorner(2),
        Triple(bl, br, Offset(cx, cy)) to ludoColorForVisualCorner(3),
    )
    triangles.forEach { (pts, col) ->
        val path = Path().apply {
            moveTo(pts.first.x, pts.first.y)
            lineTo(pts.second.x, pts.second.y)
            lineTo(pts.third.x, pts.third.y)
            close()
        }
        drawPath(path, color = col)
        drawPath(path, color = LudoLineDark, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
    }

    // Group stationary tokens by visual tile so stacks fan cleanly
    val roll = state.currentRoll
    val cellGroups = mutableMapOf<String, MutableList<Pair<Int, Int>>>()
    state.seats.indices.forEach { sIdx ->
        val corner = state.seatCorners[sIdx]
        for (tIdx in 0 until LudoState.TOKENS_PER_SEAT) {
            if (hopAnim != null && hopAnim.seatIndex == sIdx && hopAnim.tokenIndex == tIdx) continue
            val p = state.tokenProgress[sIdx][tIdx]
            val key = when {
                p < 0 -> "Y_${sIdx}_$tIdx"
                p == LudoState.HOME_PROGRESS -> "H_${sIdx}_$tIdx"
                else -> {
                    val coord = LudoState.coordinateForProgress(corner, tIdx, p)
                    "T_${coord.row}_${coord.col}"
                }
            }
            cellGroups.getOrPut(key) { mutableListOf() }.add(sIdx to tIdx)
        }
    }

    // Draw stationary glossy teardrop pin tokens
    cellGroups.forEach { (_, items) ->
        val count = items.size
        items.forEachIndexed { stackIdx, (sIdx, tIdx) ->
            val visualCorner = LudoState.visualCorner(state.seatCorners[sIdx], rot)
            val pinColor = ludoColorForVisualCorner(visualCorner)
            val basePos = metrics.tokenVisualCenter(state, sIdx, tIdx)
            val (dx, dy) = if (count <= 1) {
                0f to 0f
            } else {
                val spread = c * 0.19f
                val angle = (2.0 * PI * stackIdx / count) - PI / 2.0
                (cos(angle) * spread).toFloat() to (sin(angle) * spread).toFloat()
            }
            val pos = Offset(basePos.first + dx, basePos.second + dy)
            val isMovable = state.phase == TurnPhase.WAITING_FOR_MOVE &&
                sIdx == state.currentSeatIndex &&
                roll != null &&
                hopAnim == null &&
                engine.canMoveToken(state, sIdx, tIdx, roll)

            val scale = if (count > 1) 0.78f else 1f
            drawTeardropPin(
                center = pos,
                radius = c * 0.34f * scale,
                color = pinColor,
                highlightPulse = if (moveHints && isMovable) pulseScale else null,
                isPreview = previewTokenIndex == tIdx && sIdx == state.currentSeatIndex,
                liftPx = 0f,
                shapeMark = if (colorBlindMarks) SeatShapes[visualCorner.mod(SeatShapes.size)] else null,
                textMeasurer = textMeasurer,
            )
            if (count >= 3 && stackIdx == count - 1) {
                val badge = textMeasurer.measure(
                    text = "×$count",
                    style = TextStyle(color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold),
                )
                drawCircle(color = LudoLineDark, radius = c * 0.20f, center = Offset(basePos.first + c * 0.26f, basePos.second - c * 0.26f))
                drawText(badge, topLeft = Offset(basePos.first + c * 0.26f - badge.size.width / 2f, basePos.second - c * 0.26f - badge.size.height / 2f))
            }
        }
    }

    // Draw step-by-step hopping animated token (parabolic lift + shrinking shadow + pop)
    if (hopAnim != null && hopAnim.path.isNotEmpty()) {
        val total = hopAnim.path.size
        val clamped = hopProgress.coerceIn(0f, total.toFloat())
        val segIdx = clamped.toInt().coerceIn(0, total - 1)
        val localT = (clamped - segIdx).coerceIn(0f, 1f)

        val startPos = if (segIdx == 0) {
            metrics.tokenVisualCenter(state, hopAnim.seatIndex, hopAnim.tokenIndex)
        } else {
            val prevCoord = hopAnim.path[segIdx - 1]
            metrics.cellCenter(prevCoord.row.toFloat(), prevCoord.col.toFloat())
        }
        val endCoord = hopAnim.path[segIdx]
        val endPos = if (hopAnim.toHome && segIdx == total - 1) {
            val (r, cHome) = LudoState.HOME_CENTER_SLOTS[hopAnim.corner]!![hopAnim.tokenIndex]
            val (rr, rc) = LudoState.rotateBoardPointCW(r, cHome, rot)
            (ox + rc * c) to (oy + rr * c)
        } else {
            metrics.cellCenter(endCoord.row.toFloat(), endCoord.col.toFloat())
        }

        val movingVisualCorner = LudoState.visualCorner(hopAnim.corner, rot)
        val pinColor = ludoColorForVisualCorner(movingVisualCorner)
        val cxPin = startPos.first + (endPos.first - startPos.first) * localT
        val cyPin = startPos.second + (endPos.second - startPos.second) * localT
        val isHoppingNow = clamped < total.toFloat()
        val arcSin = if (isHoppingNow) sin(PI * localT).toFloat() else 0f
        val liftPx = arcSin * hopLiftMaxPx
        val popScale = 1f + arcSin * 0.18f

        // Golden shimmer ring + radial spark burst on reaching Home
        if (hopAnim.toHome && homeRingProgress > 0f) {
            val hCenter = Offset(endPos.first, endPos.second)
            val fade = (1f - homeRingProgress).coerceIn(0f, 1f)
            drawCircle(
                color = BnGold.copy(alpha = fade * 0.90f),
                radius = c * (0.4f + homeRingProgress * 1.15f),
                center = hCenter,
                style = Stroke(width = 4.dp.toPx() * (0.55f + fade * 0.45f)),
            )
            drawCircle(
                color = Color(0xFFFFF4CC).copy(alpha = fade * 0.55f),
                radius = c * (0.25f + homeRingProgress * 0.78f),
                center = hCenter,
                style = Stroke(width = 2.dp.toPx()),
            )
            val sparkCount = 8
            for (i in 0 until sparkCount) {
                val angle = (2.0 * PI * i / sparkCount) + homeRingProgress * 0.55
                val dist = c * (0.28f + homeRingProgress * 1.38f)
                val sx = hCenter.x + (cos(angle) * dist).toFloat()
                val sy = hCenter.y + (sin(angle) * dist).toFloat()
                val sparkR = c * (if (i % 2 == 0) 0.12f else 0.08f) * fade
                drawCircle(
                    color = (if (i % 2 == 0) BnGold else Color(0xFFFFF4CC)).copy(alpha = fade * 0.95f),
                    radius = sparkR.coerceAtLeast(1f),
                    center = Offset(sx, sy),
                )
            }
        }

        // Capture impact expanding ring burst + micro shadow-pop before sliding victim back to yard
        if (hopAnim.capturedVictims.isNotEmpty() && captureProgress > 0f) {
            val impactT = (captureProgress / 0.36f).coerceIn(0f, 1f)
            val impactFade = (1f - impactT).coerceIn(0f, 1f)
            if (impactT < 1f) {
                val hitCenter = Offset(endPos.first, endPos.second)
                drawCircle(
                    color = pinColor.copy(alpha = impactFade * 0.42f),
                    radius = c * (0.25f + impactT * 1.05f),
                    center = hitCenter,
                )
                drawCircle(
                    color = Color.White.copy(alpha = impactFade * 0.92f),
                    radius = c * (0.35f + impactT * 1.10f),
                    center = hitCenter,
                    style = Stroke(width = 4.dp.toPx() * (0.4f + impactFade * 0.6f)),
                )
                drawCircle(
                    color = pinColor.copy(alpha = impactFade * 0.85f),
                    radius = c * (0.22f + impactT * 0.72f),
                    center = hitCenter,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            }
            val popT = (captureProgress / 0.25f).coerceIn(0f, 1f)
            val slideT = ((captureProgress - 0.25f) / 0.75f).coerceIn(0f, 1f)
            val victimPopScale = if (captureProgress < 0.25f) 1f + sin(PI * popT).toFloat() * 0.22f else 1f
            hopAnim.capturedVictims.forEach { victim ->
                val vVisual = LudoState.visualCorner(victim.corner, rot)
                val vColor = ludoColorForVisualCorner(vVisual)
                val vStart = metrics.cellCenter(victim.fromCoord.row.toFloat(), victim.fromCoord.col.toFloat())
                val (yr, yc) = LudoState.YARD_SLOTS[victim.corner]!![victim.tokenIndex]
                val (rr, rc) = LudoState.rotateBoardPointCW(yr + 0.5f, yc + 0.5f, rot)
                val vEnd = (ox + rc * c) to (oy + rr * c)
                val vx = vStart.first + (vEnd.first - vStart.first) * slideT
                val vy = vStart.second + (vEnd.second - vStart.second) * slideT
                val vLift = if (captureProgress < 0.25f) {
                    sin(PI * popT).toFloat() * hopLiftMaxPx * 0.55f
                } else {
                    sin(PI * slideT).toFloat() * hopLiftMaxPx * 1.15f
                }
                drawTeardropPin(
                    center = Offset(vx, vy),
                    radius = c * 0.32f * victimPopScale,
                    color = vColor,
                    highlightPulse = null,
                    isPreview = false,
                    liftPx = vLift,
                    shapeMark = null,
                    textMeasurer = textMeasurer,
                )
            }
        }

        drawTeardropPin(
            center = Offset(cxPin, cyPin),
            radius = c * 0.34f * popScale,
            color = pinColor,
            highlightPulse = null,
            isPreview = false,
            liftPx = liftPx,
            shapeMark = if (colorBlindMarks) SeatShapes[movingVisualCorner.mod(SeatShapes.size)] else null,
            textMeasurer = textMeasurer,
        )
    }
}

private fun DrawScope.drawFivePointStar(
    center: Offset,
    outerR: Float,
    innerR: Float,
    fill: Color,
    stroke: Color,
) {
    val path = Path()
    for (i in 0 until 10) {
        val angle = -PI / 2.0 + i * PI / 5.0
        val r = if (i % 2 == 0) outerR else innerR
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (fill != Color.Transparent) drawPath(path, color = fill)
    drawPath(path, color = stroke, style = Stroke(width = 1.6f, join = StrokeJoin.Round))
}

private fun DrawScope.drawEntryChevron(
    center: Offset,
    size: Float,
    color: Color,
    angleDeg: Float,
) {
    val rad = angleDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    fun rotPt(x: Float, y: Float) = Offset(
        center.x + x * cosA - y * sinA,
        center.y + x * sinA + y * cosA,
    )
    val path = Path().apply {
        val p1 = rotPt(-size * 0.55f, -size * 0.65f)
        val p2 = rotPt(size * 0.45f, 0f)
        val p3 = rotPt(-size * 0.55f, size * 0.65f)
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
    }
    drawPath(path, color = color, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawTeardropPin(
    center: Offset,
    radius: Float,
    color: Color,
    highlightPulse: Float?,
    isPreview: Boolean,
    liftPx: Float,
    shapeMark: String?,
    textMeasurer: TextMeasurer,
) {
    // Contact shadow on board surface shrinks subtly as pin lifts
    val shadowScale = (1f - (liftPx / 48f)).coerceIn(0.55f, 1f)
    drawOval(
        color = Color.Black.copy(alpha = 0.30f * shadowScale),
        topLeft = Offset(center.x - radius * 0.78f * shadowScale, center.y + radius * 0.14f),
        size = Size(radius * 1.56f * shadowScale, radius * 0.70f * shadowScale),
    )

    if (highlightPulse != null) {
        drawCircle(
            color = color.copy(alpha = 0.36f),
            radius = radius * 1.55f * highlightPulse,
            center = center,
        )
        drawCircle(
            color = color,
            radius = radius * 1.32f,
            center = center,
            style = Stroke(width = 2.6f),
        )
    }
    if (isPreview) {
        drawCircle(
            color = Color.White,
            radius = radius * 1.48f,
            center = center,
            style = Stroke(width = 3.0f),
        )
    }

    // Elevated glossy 3D teardrop pin
    val headCenter = Offset(center.x, center.y - radius * 0.38f - liftPx)
    val tip = Offset(center.x, center.y + radius * 0.42f - liftPx)

    val pinPath = Path().apply {
        moveTo(tip.x, tip.y)
        quadraticTo(
            headCenter.x - radius * 0.96f,
            headCenter.y + radius * 0.36f,
            headCenter.x - radius * 0.74f,
            headCenter.y - radius * 0.22f,
        )
        cubicTo(
            headCenter.x - radius * 0.50f,
            headCenter.y - radius * 1.12f,
            headCenter.x + radius * 0.50f,
            headCenter.y - radius * 1.12f,
            headCenter.x + radius * 0.74f,
            headCenter.y - radius * 0.22f,
        )
        quadraticTo(
            headCenter.x + radius * 0.96f,
            headCenter.y + radius * 0.36f,
            tip.x,
            tip.y,
        )
        close()
    }

    drawPath(
        path = pinPath,
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.55f), color, darkenPin(color, 0.72f)),
            center = Offset(headCenter.x - radius * 0.24f, headCenter.y - radius * 0.30f),
            radius = radius * 1.65f,
        ),
    )
    drawPath(path = pinPath, color = LudoLineDark, style = Stroke(width = 1.6f, join = StrokeJoin.Round))

    // White inner pearl ring + specular highlight
    drawCircle(color = Color.White.copy(alpha = 0.88f), radius = radius * 0.34f, center = headCenter)
    drawCircle(color = color, radius = radius * 0.18f, center = headCenter)
    drawCircle(
        color = Color.White.copy(alpha = 0.65f),
        radius = radius * 0.16f,
        center = Offset(headCenter.x - radius * 0.28f, headCenter.y - radius * 0.28f),
    )

    if (shapeMark != null) {
        val layout = textMeasurer.measure(
            text = shapeMark,
            style = TextStyle(color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold),
        )
        drawText(layout, topLeft = Offset(headCenter.x - layout.size.width / 2f, headCenter.y - layout.size.height / 2f))
    }
}

private fun darkenPin(c: Color, factor: Float): Color =
    Color(red = c.red * factor, green = c.green * factor, blue = c.blue * factor, alpha = 1f)
