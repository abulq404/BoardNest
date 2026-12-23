package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.app.session.LudoSessionUiState
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import com.example.data.AppSettings
import com.example.data.PlayerProfile
import com.example.games.ludo.LudoBoardMetrics
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoHitResult
import com.example.games.ludo.LudoHitTester
import com.example.games.ludo.LudoState
import com.example.ui.components.CountdownDieFrame
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.TurnToastPill
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatShapes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
    multiplayerOverlayTop: (@Composable () -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
) {
    val state = session.state
    if (state == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onExitZeroMove() }
        return
    }
    val context = LocalContext.current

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
    val currentSeat = state.seats.getOrNull(state.currentSeatIndex)
    val activeColor = currentSeat?.let { SeatColors[it.colorIndex.mod(SeatColors.size)] } ?: BnGold
    val isFaceToFace = !isMultiplayer && settings.faceToFaceEnabled && session.mode == MatchMode.PASS_AND_PLAY
    val isLocalTurn = !isMultiplayer || state.currentSeatIndex == safeLocalSeat

    val seatForVisualCorner: (Int) -> PlayerSeat? = { visualCorner ->
        val logicalCorner = LudoState.logicalCornerForVisual(visualCorner, rotationStepsCW)
        val idx = state.seatCorners.indexOf(logicalCorner)
        if (idx >= 0) state.seats.getOrNull(idx) else null
    }

    val pulseTransition = rememberInfiniteTransition(label = "ludo_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "pulse_scale",
    )

    val textMeasurer = rememberTextMeasurer()
    var canvasWidth by remember { mutableIntStateOf(0) }
    var canvasHeight by remember { mutableIntStateOf(0) }
    var previewTokenIndex by remember { mutableStateOf<Int?>(null) }

    val latestState by rememberUpdatedState(state)
    val latestOnTokenTap by rememberUpdatedState(onTokenTap)
    val latestOnBlocked by rememberUpdatedState(onBlockedTap)
    val latestIsAi by rememberUpdatedState(session.isAiThinking || session.isRolling)
    val latestIsLocalTurn by rememberUpdatedState(isLocalTurn)
    val latestRotationStepsCW by rememberUpdatedState(rotationStepsCW)

    val statusText = when {
        session.bannerCode == "TRIPLE_SIX" -> stringResource(R.string.ludo_triple_six)
        session.bannerCode == "NO_MOVES" -> stringResource(R.string.ludo_no_moves)
        session.bannerCode == "BONUS_TURN" -> stringResource(R.string.bonus_turn)
        session.isAiThinking -> stringResource(R.string.thinking)
        state.phase == TurnPhase.WAITING_FOR_ROLL && currentSeat?.kind == SeatKind.HUMAN -> stringResource(R.string.ludo_tap_die)
        state.phase == TurnPhase.WAITING_FOR_MOVE && currentSeat?.kind == SeatKind.HUMAN -> stringResource(R.string.ludo_choose_token)
        else -> ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (multiplayerOverlayTop != null) {
            Box(modifier = Modifier.widthIn(max = 540.dp)) {
                multiplayerOverlayTop()
            }
        }
        // Minimal top header: turn label + Pause button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = currentSeat?.let { stringResource(R.string.turn_label, it.name) } ?: "",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = activeColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SettingsGearButton(
                    onClick = onOpenSettings,
                    visualSize = 40.dp,
                    iconSize = 19.dp,
                    tag = "ludo_settings_icon_button",
                )
                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(BnSurface)
                        .border(1.dp, BnBorder, CircleShape)
                        .testTag("ludo_pause_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = stringResource(R.string.pause),
                        tint = BnTextPrimary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Top corner pods anchored directly over TL (0) and TR (1) home yards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            val tlSeat = seatForVisualCorner(0)
            val trSeat = seatForVisualCorner(1)
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (tlSeat != null) {
                    LudoCornerPod(
                        seat = tlSeat,
                        homeCount = state.homeCount(tlSeat.seatIndex),
                        isActive = state.currentSeatIndex == tlSeat.seatIndex,
                        canRoll = state.currentSeatIndex == tlSeat.seatIndex &&
                            state.phase == TurnPhase.WAITING_FOR_ROLL &&
                            tlSeat.kind == SeatKind.HUMAN &&
                            !session.isRolling && !session.isAiThinking,
                        isRolling = session.isRolling && state.currentSeatIndex == tlSeat.seatIndex,
                        dieValue = if (state.currentSeatIndex == tlSeat.seatIndex) {
                            state.currentRoll ?: session.dieDisplayValue
                        } else null,
                        remainingSec = if (state.currentSeatIndex == tlSeat.seatIndex) session.turnTimeRemainingSec else 0,
                        totalSec = if (state.currentSeatIndex == tlSeat.seatIndex) session.turnTimeTotalSec else 0,
                        alignRight = false,
                        rotated = isFaceToFace,
                        showColorBlindMark = settings.colorBlindMarksEnabled,
                        avatarBitmap = if (tlSeat.seatIndex == 0 && tlSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                        profileStyleIndex = profile.avatarStyleIndex,
                        onRoll = { if (isLocalTurn) onRollDie() },
                    )
                }
            }

            // Center compact toast / status indicator between top pods
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .widthIn(max = 180.dp)
                    .height(34.dp),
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
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120)),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BnSurface,
                            border = BorderStroke(1.dp, activeColor.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = activeColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (trSeat != null) {
                    LudoCornerPod(
                        seat = trSeat,
                        homeCount = state.homeCount(trSeat.seatIndex),
                        isActive = state.currentSeatIndex == trSeat.seatIndex,
                        canRoll = state.currentSeatIndex == trSeat.seatIndex &&
                            state.phase == TurnPhase.WAITING_FOR_ROLL &&
                            trSeat.kind == SeatKind.HUMAN &&
                            !session.isRolling && !session.isAiThinking,
                        isRolling = session.isRolling && state.currentSeatIndex == trSeat.seatIndex,
                        dieValue = if (state.currentSeatIndex == trSeat.seatIndex) {
                            state.currentRoll ?: session.dieDisplayValue
                        } else null,
                        remainingSec = if (state.currentSeatIndex == trSeat.seatIndex) session.turnTimeRemainingSec else 0,
                        totalSec = if (state.currentSeatIndex == trSeat.seatIndex) session.turnTimeTotalSec else 0,
                        alignRight = true,
                        rotated = isFaceToFace,
                        showColorBlindMark = settings.colorBlindMarksEnabled,
                        avatarBitmap = if (trSeat.seatIndex == 0 && trSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                        profileStyleIndex = profile.avatarStyleIndex,
                        onRoll = { if (isLocalTurn) onRollDie() },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Spacious elevated 15x15 Cross Board Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 540.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF151E28),
                border = BorderStroke(1.5.dp, Color(0xFF2E3E4E)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .testTag("ludo_board_canvas")
                        .onSizeChanged {
                            canvasWidth = it.width
                            canvasHeight = it.height
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (latestIsAi) return@awaitEachGesture
                                val s = latestState
                                if (s.phase != TurnPhase.WAITING_FOR_MOVE) return@awaitEachGesture
                                if (!latestIsLocalTurn) return@awaitEachGesture
                                val seat = s.seats.getOrNull(s.currentSeatIndex) ?: return@awaitEachGesture
                                if (seat.kind != SeatKind.HUMAN) return@awaitEachGesture
                                val metrics = LudoBoardMetrics.fromCanvas(
                                    width = canvasWidth.toFloat(),
                                    height = canvasHeight.toFloat(),
                                    paddingFraction = 0.008f,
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
                        paddingFraction = 0.008f,
                        rotationStepsCW = rotationStepsCW,
                    )
                    drawLudoBoard(
                        metrics = metrics,
                        state = state,
                        engine = engine,
                        pulseScale = pulse,
                        previewTokenIndex = previewTokenIndex,
                        moveHints = settings.moveHintsEnabled,
                        colorBlindMarks = settings.colorBlindMarksEnabled,
                        textMeasurer = textMeasurer,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Bottom corner pods anchored snugly under BL (3) and BR (2) home yards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            val blSeat = seatForVisualCorner(3)
            val brSeat = seatForVisualCorner(2)
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (blSeat != null) {
                    LudoCornerPod(
                        seat = blSeat,
                        homeCount = state.homeCount(blSeat.seatIndex),
                        isActive = state.currentSeatIndex == blSeat.seatIndex,
                        canRoll = state.currentSeatIndex == blSeat.seatIndex &&
                            state.phase == TurnPhase.WAITING_FOR_ROLL &&
                            blSeat.kind == SeatKind.HUMAN &&
                            !session.isRolling && !session.isAiThinking,
                        isRolling = session.isRolling && state.currentSeatIndex == blSeat.seatIndex,
                        dieValue = if (state.currentSeatIndex == blSeat.seatIndex) {
                            state.currentRoll ?: session.dieDisplayValue
                        } else null,
                        remainingSec = if (state.currentSeatIndex == blSeat.seatIndex) session.turnTimeRemainingSec else 0,
                        totalSec = if (state.currentSeatIndex == blSeat.seatIndex) session.turnTimeTotalSec else 0,
                        alignRight = false,
                        rotated = false,
                        showColorBlindMark = settings.colorBlindMarksEnabled,
                        avatarBitmap = if (blSeat.seatIndex == 0 && blSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                        profileStyleIndex = profile.avatarStyleIndex,
                        onRoll = { if (isLocalTurn) onRollDie() },
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (brSeat != null) {
                    LudoCornerPod(
                        seat = brSeat,
                        homeCount = state.homeCount(brSeat.seatIndex),
                        isActive = state.currentSeatIndex == brSeat.seatIndex,
                        canRoll = state.currentSeatIndex == brSeat.seatIndex &&
                            state.phase == TurnPhase.WAITING_FOR_ROLL &&
                            brSeat.kind == SeatKind.HUMAN &&
                            !session.isRolling && !session.isAiThinking,
                        isRolling = session.isRolling && state.currentSeatIndex == brSeat.seatIndex,
                        dieValue = if (state.currentSeatIndex == brSeat.seatIndex) {
                            state.currentRoll ?: session.dieDisplayValue
                        } else null,
                        remainingSec = if (state.currentSeatIndex == brSeat.seatIndex) session.turnTimeRemainingSec else 0,
                        totalSec = if (state.currentSeatIndex == brSeat.seatIndex) session.turnTimeTotalSec else 0,
                        alignRight = true,
                        rotated = false,
                        showColorBlindMark = settings.colorBlindMarksEnabled,
                        avatarBitmap = if (brSeat.seatIndex == 0 && brSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                        profileStyleIndex = profile.avatarStyleIndex,
                        onRoll = { if (isLocalTurn) onRollDie() },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun LudoCornerPod(
    seat: PlayerSeat,
    homeCount: Int,
    isActive: Boolean,
    canRoll: Boolean,
    isRolling: Boolean,
    dieValue: Int?,
    remainingSec: Int,
    totalSec: Int,
    alignRight: Boolean,
    rotated: Boolean,
    showColorBlindMark: Boolean,
    avatarBitmap: Bitmap?,
    profileStyleIndex: Int,
    onRoll: () -> Unit,
) {
    val seatColor = SeatColors[seat.colorIndex.mod(SeatColors.size)]
    val horizAlign = if (alignRight) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier
            .graphicsLayer { rotationZ = if (rotated) 180f else 0f }
            .testTag("ludo_pod_${seat.seatIndex}"),
        horizontalAlignment = horizAlign,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!alignRight) {
                PlayerAvatar(
                    displayName = seat.name,
                    ringColor = if (isActive) seatColor else seatColor.copy(alpha = 0.50f),
                    avatarBitmap = avatarBitmap,
                    styleIndex = if (seat.seatIndex == 0) profileStyleIndex else seat.colorIndex,
                    size = 28.dp,
                )
            }
            CountdownDieFrame(
                dieValue = dieValue,
                seatColor = seatColor,
                isActive = isActive,
                canRoll = canRoll,
                isRolling = isRolling,
                remainingSec = remainingSec,
                totalSec = totalSec,
                onRoll = onRoll,
                testTag = "ludo_die_${seat.seatIndex}",
            )
            if (alignRight) {
                PlayerAvatar(
                    displayName = seat.name,
                    ringColor = if (isActive) seatColor else seatColor.copy(alpha = 0.50f),
                    avatarBitmap = avatarBitmap,
                    styleIndex = if (seat.seatIndex == 0) profileStyleIndex else seat.colorIndex,
                    size = 28.dp,
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val nameText = if (showColorBlindMark) {
                "${SeatShapes[seat.colorIndex.mod(SeatShapes.size)]} ${seat.name}"
            } else {
                seat.name
            }
            Text(
                text = nameText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (isActive) BnTextPrimary else BnTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (alignRight) TextAlign.End else TextAlign.Start,
                modifier = Modifier.widthIn(max = 76.dp),
            )
            // Compact 4-dot home-progress indicator
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(LudoState.TOKENS_PER_SEAT) { i ->
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (i < homeCount) seatColor else BnBorder),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawLudoBoard(
    metrics: LudoBoardMetrics,
    state: LudoState,
    engine: LudoEngine,
    pulseScale: Float,
    previewTokenIndex: Int?,
    moveHints: Boolean,
    colorBlindMarks: Boolean,
    textMeasurer: TextMeasurer,
) {
    val cs = metrics.cellSize
    val ox = metrics.originX
    val oy = metrics.originY
    val boardW = metrics.boardSize
    val rot = metrics.rotationStepsCW

    val ivoryTile = Color(0xFFE6E2D8)
    val tileDivider = Color(0xFFC5BFB2)
    val recessedFrame = Color(0xFF1A242F)

    // Subtle warm ivory track base inside dark beveled outer frame
    drawRoundRect(
        color = ivoryTile,
        topLeft = Offset(ox, oy),
        size = Size(boardW, boardW),
        cornerRadius = CornerRadius(cs * 0.55f, cs * 0.55f),
    )

    // 4 Corner yards mapped by visual corner
    val visualYardOrigins = listOf(
        0 to (0 to 0),
        1 to (0 to 9),
        2 to (9 to 9),
        3 to (9 to 0),
    )
    visualYardOrigins.forEach { (visualCorner, rc) ->
        val logicalCorner = LudoState.logicalCornerForVisual(visualCorner, rot)
        val seatIdx = state.seatCorners.indexOf(logicalCorner)
        val isActiveYard = seatIdx >= 0
        val yardBaseColor = if (isActiveYard) {
            SeatColors[LudoState.paletteColorIndexForCorner(logicalCorner)]
        } else {
            recessedFrame
        }
        val (r0, c0) = rc
        val x = ox + c0 * cs
        val y = oy + r0 * cs
        val yardSide = 6 * cs

        drawRoundRect(
            color = yardBaseColor,
            topLeft = Offset(x, y),
            size = Size(yardSide, yardSide),
            cornerRadius = CornerRadius(cs * 0.45f, cs * 0.45f),
        )
        // Soft recessed inner shading border
        drawRoundRect(
            color = Color.Black.copy(alpha = if (isActiveYard) 0.16f else 0.35f),
            topLeft = Offset(x, y),
            size = Size(yardSide, yardSide),
            cornerRadius = CornerRadius(cs * 0.45f, cs * 0.45f),
            style = Stroke(width = 2f),
        )

        // Nested rounded ivory card inside the yard
        val cardPad = cs * 0.78f
        val cardSize = 6 * cs - cardPad * 2f
        drawRoundRect(
            color = if (isActiveYard) Color(0xFFECE8DF) else Color(0xFF131B24),
            topLeft = Offset(x + cardPad, y + cardPad),
            size = Size(cardSize, cardSize),
            cornerRadius = CornerRadius(cs * 0.55f, cs * 0.55f),
        )
        drawRoundRect(
            color = if (isActiveYard) yardBaseColor.copy(alpha = 0.25f) else BnBorder.copy(alpha = 0.5f),
            topLeft = Offset(x + cardPad, y + cardPad),
            size = Size(cardSize, cardSize),
            cornerRadius = CornerRadius(cs * 0.55f, cs * 0.55f),
            style = Stroke(width = 1.6f),
        )

        // 4 resting pedestals rotated to match token positions exactly
        LudoState.YARD_SLOTS[logicalCorner]!!.forEach { (sr, sc) ->
            val (rr, rcRot) = LudoState.rotateBoardPointCW(sr + 0.5f, sc + 0.5f, rot)
            val center = Offset(ox + rcRot * cs, oy + rr * cs)
            drawCircle(
                color = if (isActiveYard) yardBaseColor.copy(alpha = 0.20f) else BnBorder.copy(alpha = 0.45f),
                radius = cs * 0.48f,
                center = center,
            )
            drawCircle(
                color = if (isActiveYard) yardBaseColor.copy(alpha = 0.40f) else BnBorder.copy(alpha = 0.25f),
                radius = cs * 0.48f,
                center = center,
                style = Stroke(width = 1.5f),
            )
        }
    }

    // Outer 52-square track tiles rotated cleanly
    LudoState.OUTER_TRACK.forEachIndexed { idx, coord ->
        val rCoord = LudoState.rotateGridCoordCW(coord, rot)
        val x = ox + rCoord.col * cs
        val y = oy + rCoord.row * cs
        val startCorner = LudoState.START_INDICES.indexOf(idx)
        val isActiveStart = startCorner >= 0 && state.seatCorners.contains(startCorner)
        val cellBg = if (isActiveStart) {
            SeatColors[LudoState.paletteColorIndexForCorner(startCorner)].copy(alpha = 0.34f)
        } else {
            ivoryTile
        }
        drawRect(color = cellBg, topLeft = Offset(x, y), size = Size(cs, cs))
        drawRect(
            color = tileDivider,
            topLeft = Offset(x, y),
            size = Size(cs, cs),
            style = Stroke(width = 1.2f),
        )

        if (idx in LudoState.SAFE_STAR_INDICES) {
            val starColor = if (isActiveStart) {
                SeatColors[LudoState.paletteColorIndexForCorner(startCorner)]
            } else {
                Color(0xFF7B8894)
            }
            drawEightPointStar(
                center = Offset(x + cs * 0.5f, y + cs * 0.5f),
                outerRadius = cs * 0.34f,
                color = starColor,
            )
        }
    }

    // Home lanes rotated cleanly
    LudoState.HOME_LANES.forEach { (logicalCorner, coords) ->
        val active = state.seatCorners.contains(logicalCorner)
        val laneColor = if (active) {
            SeatColors[LudoState.paletteColorIndexForCorner(logicalCorner)].copy(alpha = 0.88f)
        } else {
            Color(0xFF202B36)
        }
        coords.forEach { coord ->
            val rCoord = LudoState.rotateGridCoordCW(coord, rot)
            val x = ox + rCoord.col * cs
            val y = oy + rCoord.row * cs
            drawRect(color = laneColor, topLeft = Offset(x, y), size = Size(cs, cs))
            drawRect(
                color = if (active) Color.Black.copy(alpha = 0.16f) else Color(0xFF2E3C4B),
                topLeft = Offset(x, y),
                size = Size(cs, cs),
                style = Stroke(width = 1.2f),
            )
        }
    }

    // Polished 4-triangle center finish crown
    val cx = ox + 7.5f * cs
    val cy = oy + 7.5f * cs
    val left = ox + 6f * cs
    val right = ox + 9f * cs
    val top = oy + 6f * cs
    val bottom = oy + 9f * cs
    val visualTriangles = listOf(
        0 to listOf(Offset(left, top), Offset(left, bottom), Offset(cx, cy)),
        1 to listOf(Offset(left, top), Offset(right, top), Offset(cx, cy)),
        2 to listOf(Offset(right, top), Offset(right, bottom), Offset(cx, cy)),
        3 to listOf(Offset(left, bottom), Offset(right, bottom), Offset(cx, cy)),
    )
    visualTriangles.forEach { (visualCorner, pts) ->
        val logicalCorner = LudoState.logicalCornerForVisual(visualCorner, rot)
        val active = state.seatCorners.contains(logicalCorner)
        val triColor = if (active) {
            SeatColors[LudoState.paletteColorIndexForCorner(logicalCorner)]
        } else {
            recessedFrame
        }
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            lineTo(pts[1].x, pts[1].y)
            lineTo(pts[2].x, pts[2].y)
            close()
        }
        drawPath(path, color = triColor)
        drawPath(path, color = Color(0xFF151E28).copy(alpha = 0.45f), style = Stroke(1.8f))
    }
    // Crisp small center crown diamond
    val capR = cs * 0.28f
    val capPath = Path().apply {
        moveTo(cx, cy - capR)
        lineTo(cx + capR, cy)
        lineTo(cx, cy + capR)
        lineTo(cx - capR, cy)
        close()
    }
    drawPath(capPath, color = Color(0xFFF4F1EA))
    drawPath(capPath, color = Color(0xFF151E28).copy(alpha = 0.55f), style = Stroke(1.5f))

    // Group tokens sharing an outer track square
    val trackGroups = mutableMapOf<Pair<Int, Int>, MutableList<Int>>()
    for (sIdx in state.seats.indices) {
        for (tIdx in 0 until LudoState.TOKENS_PER_SEAT) {
            val p = state.tokenProgress[sIdx][tIdx]
            if (p in 0..50) {
                val trackIdx = state.outerTrackIndex(sIdx, p)
                trackGroups.getOrPut(sIdx to trackIdx) { mutableListOf() }.add(tIdx)
            }
        }
    }

    val roll = state.currentRoll
    val currentSeatIdx = state.currentSeatIndex
    val drawOrder = mutableListOf<Pair<Int, Int>>()
    for (sIdx in state.seats.indices) {
        for (tIdx in 0 until LudoState.TOKENS_PER_SEAT) {
            drawOrder.add(sIdx to tIdx)
        }
    }
    drawOrder.sortBy { (sIdx, tIdx) ->
        if (sIdx == currentSeatIdx && roll != null && state.phase == TurnPhase.WAITING_FOR_MOVE && engine.canMoveToken(state, sIdx, tIdx, roll)) 1 else 0
    }

    val drawnStacks = HashSet<Pair<Int, Int>>()
    drawOrder.forEach { (sIdx, tIdx) ->
        val p = state.tokenProgress[sIdx][tIdx]
        val seatColor = SeatColors[state.seats[sIdx].colorIndex.mod(SeatColors.size)]
        val isMovable = sIdx == currentSeatIdx &&
            state.phase == TurnPhase.WAITING_FOR_MOVE &&
            roll != null &&
            engine.canMoveToken(state, sIdx, tIdx, roll)
        val isLastMoved = state.lastMovedSeat == sIdx && state.lastMovedToken == tIdx && p != LudoState.HOME_PROGRESS

        var stackCount = 1
        var isBlockade = false
        if (p in 0..50) {
            val trackIdx = state.outerTrackIndex(sIdx, p)
            val key = sIdx to trackIdx
            val group = trackGroups[key]
            if (group != null && group.size > 1) {
                if (key in drawnStacks) return@forEach
                drawnStacks.add(key)
                stackCount = group.size
                isBlockade = engine.isBlockadeAt(state, sIdx, trackIdx)
            }
        }

        val (tx, ty) = metrics.tokenVisualCenter(state, sIdx, tIdx)
        val center = Offset(tx, ty)
        val baseR = if (p == LudoState.HOME_PROGRESS) cs * 0.22f else cs * 0.34f
        val isPreviewed = previewTokenIndex == tIdx && isMovable
        val liftOffset = if (isPreviewed) -cs * 0.14f else if (moveHints && isMovable) -cs * 0.05f * (pulseScale - 0.90f) / 0.25f else 0f
        val pawnCenter = Offset(center.x, center.y + liftOffset)

        // Subtle halo for most recently moved token strictly in owner's seat color
        if (isLastMoved) {
            drawCircle(
                color = seatColor.copy(alpha = 0.28f),
                radius = baseR * 1.48f,
                center = center,
            )
        }

        if (moveHints && isMovable) {
            drawCircle(
                color = seatColor.copy(alpha = if (isPreviewed) 0.45f else 0.24f),
                radius = baseR * (if (isPreviewed) 1.52f else 1.32f * pulseScale),
                center = center,
            )
            drawCircle(
                color = seatColor,
                radius = baseR * 1.24f,
                center = center,
                style = Stroke(width = 2.6f),
            )
        }

        if (isBlockade) {
            // Metallic pair ring signifying blockade
            drawCircle(
                color = Color(0xFF141C24),
                radius = baseR * 1.26f,
                center = center,
                style = Stroke(width = 4.2f),
            )
            drawCircle(
                color = Color(0xFFD5DCE2),
                radius = baseR * 1.26f,
                center = center,
                style = Stroke(width = 1.8f),
            )
        }

        // Layered teardrop/pin pawn: contact shadow -> dark rim -> radial glossy body -> white inner dot
        drawOval(
            color = Color.Black.copy(alpha = if (isPreviewed) 0.30f else 0.42f),
            topLeft = Offset(center.x - baseR * 0.85f, center.y + baseR * 0.12f),
            size = Size(baseR * 1.7f, baseR * 0.9f),
        )

        val pinPath = Path().apply {
            val headR = baseR * 0.92f
            val tipY = pawnCenter.y + baseR * 0.62f
            addOval(
                androidx.compose.ui.geometry.Rect(
                    left = pawnCenter.x - headR,
                    top = pawnCenter.y - baseR * 0.98f,
                    right = pawnCenter.x + headR,
                    bottom = pawnCenter.y + baseR * 0.42f,
                ),
            )
            moveTo(pawnCenter.x - headR * 0.72f, pawnCenter.y - baseR * 0.05f)
            lineTo(pawnCenter.x, tipY)
            lineTo(pawnCenter.x + headR * 0.72f, pawnCenter.y - baseR * 0.05f)
            close()
        }
        drawPath(pinPath, color = Color(0xFF141C24), style = Stroke(width = 3.2f))
        drawPath(
            path = pinPath,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.25f).compositeOver(seatColor),
                    seatColor,
                    Color.Black.copy(alpha = 0.24f).compositeOver(seatColor),
                ),
                center = Offset(pawnCenter.x - baseR * 0.26f, pawnCenter.y - baseR * 0.48f),
                radius = baseR * 1.6f,
            ),
        )

        // Inner white ring dot on pawn crown
        val crownCenter = Offset(pawnCenter.x, pawnCenter.y - baseR * 0.26f)
        drawCircle(
            color = Color.White.copy(alpha = 0.90f),
            radius = baseR * 0.42f,
            center = crownCenter,
        )
        drawCircle(
            color = seatColor.copy(alpha = 0.85f),
            radius = baseR * 0.28f,
            center = crownCenter,
        )

        val label = when {
            stackCount > 1 -> stackCount.toString()
            colorBlindMarks && p != LudoState.HOME_PROGRESS -> SeatShapes[state.seats[sIdx].colorIndex.mod(SeatShapes.size)]
            else -> null
        }
        if (label != null) {
            val pillR = baseR * 0.48f
            val pillCenter = if (stackCount > 1) {
                Offset(pawnCenter.x + baseR * 0.65f, pawnCenter.y - baseR * 0.72f)
            } else {
                crownCenter
            }
            if (stackCount > 1) {
                drawCircle(color = Color(0xFF141C24), radius = pillR + 1.5f, center = pillCenter)
                drawCircle(color = Color(0xFFF4F1EA), radius = pillR, center = pillCenter)
            }
            val layout = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = Color(0xFF141C24),
                    fontSize = (cs * if (stackCount > 1) 0.24f else 0.20f).sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(pillCenter.x - layout.size.width / 2f, pillCenter.y - layout.size.height / 2f),
            )
        }
    }
}

private fun Color.compositeOver(background: Color): Color {
    val a = this.alpha
    val inv = 1f - a
    return Color(
        red = this.red * a + background.red * inv,
        green = this.green * a + background.green * inv,
        blue = this.blue * a + background.blue * inv,
        alpha = 1f,
    )
}

private fun DrawScope.drawEightPointStar(center: Offset, outerRadius: Float, color: Color) {
    val innerRadius = outerRadius * 0.48f
    val path = Path()
    for (i in 0 until 16) {
        val angle = (-90.0 + i * 22.5) * PI / 180.0
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color.copy(alpha = 0.20f))
    drawPath(path, color = color, style = Stroke(width = 1.8f))
}
