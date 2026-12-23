package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.app.session.CarromSessionUiState
import com.example.core.engine.MatchMode
import com.example.core.engine.SeatKind
import com.example.data.AppSettings
import com.example.data.PlayerProfile
import com.example.games.carrom.CarromBoardMetrics
import com.example.games.carrom.CarromCoinType
import com.example.games.carrom.CarromGeometry
import com.example.games.carrom.CarromHitTester
import com.example.games.carrom.CarromPiece
import com.example.games.carrom.CarromPreset
import com.example.games.carrom.CarromShotFrame
import com.example.games.carrom.CarromState
import com.example.ui.components.CountdownAvatarRing
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.TurnToastPill
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.CarromFrame
import com.example.ui.theme.CarromQueen
import com.example.ui.theme.CarromTan
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatShapes
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val CarromCoinWhite = Color(0xFFF2ECDC)
private val CarromCoinBlack = Color(0xFF222931)
private val CarromWoodInner = Color(0xFFCFA878)
private val CarromLineDark = Color(0xFF4A3628)

@Composable
fun CarromScreen(
    session: CarromSessionUiState,
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onShoot: (baselinePos: Double, dirX: Double, dirY: Double, power: Double) -> Unit,
    onOpenSettings: () -> Unit,
    onPause: () -> Unit,
    onExitZeroMove: () -> Unit,
    localSeatIndex: Int = 0,
    isMultiplayer: Boolean = false,
    multiplayerOverlayTop: (@Composable () -> Unit)? = null,
) {
    val state = session.state ?: return

    BackHandler {
        if (session.movesMade == 0) onExitZeroMove() else onPause()
    }

    // Rotate board locally so local player's baseline is ALWAYS anchored at Bottom (side 0)
    val localBaseSide = state.baselineSideForSeat(localSeatIndex)
    val visualRotationQuarterTurns = (4 - localBaseSide).mod(4)

    val currentSeatObj = state.seats.getOrNull(state.currentSeatIndex)
    val isHumanTurn = session.outcome == null &&
        !session.isAiThinking &&
        if (isMultiplayer) state.currentSeatIndex == localSeatIndex
        else currentSeatObj?.kind == SeatKind.HUMAN

    val activeSide = state.baselineSideForSeat(state.currentSeatIndex)
    val visualActiveSide = (activeSide + visualRotationQuarterTurns).mod(4)

    var sliderBaselinePos by remember(state.currentSeatIndex, state.lastShotSeq) { mutableDoubleStateOf(0.5) }
    var isAiming by remember { mutableStateOf(false) }
    var aimDirX by remember { mutableDoubleStateOf(0.0) }
    var aimDirY by remember { mutableDoubleStateOf(-1.0) }
    var aimPower by remember { mutableDoubleStateOf(0.0) }
    var aimCancelled by remember { mutableStateOf(false) }
    var animatedFrame by remember { mutableStateOf<CarromShotFrame?>(null) }
    var isAnimating by remember { mutableStateOf(false) }
    var lastPlayedSeq by remember { mutableStateOf(state.lastShotSeq) }

    // Smooth 60 FPS replay whenever a shot finishes on engine
    LaunchedEffect(state.lastShotSeq) {
        if (state.lastShotSeq > lastPlayedSeq) {
            lastPlayedSeq = state.lastShotSeq
            val frames = state.lastShot?.frames.orEmpty()
            if (frames.isNotEmpty()) {
                isAnimating = true
                for (frame in frames) {
                    animatedFrame = frame
                    delay(16L)
                }
                animatedFrame = null
                isAnimating = false
            }
        }
    }

    val renderedPieces = remember(state.pieces, animatedFrame, sliderBaselinePos, isHumanTurn, isAnimating) {
        val frame = animatedFrame
        if (frame != null) {
            state.pieces.map { p ->
                val fp = frame.pieces.firstOrNull { it.id == p.id }
                if (fp != null) p.copy(x = fp.x, y = fp.y, pocketed = fp.pocketed) else p
            }
        } else if (isHumanTurn && !isAnimating) {
            val (sx, sy) = CarromGeometry.baselinePoint(activeSide, sliderBaselinePos)
            state.pieces.map { p ->
                if (p.type == CarromCoinType.STRIKER) p.copy(x = sx, y = sy, pocketed = false) else p
            }
        } else {
            state.pieces
        }
    }

    val isPlacementInvalid = isHumanTurn && !isAnimating &&
        CarromHitTester.isPlacementOverlapping(state.pieces, activeSide, sliderBaselinePos)

    val topSeatIndex = if (state.seats.size <= 2) (if (localSeatIndex == 0) 1 else 0) else (localSeatIndex + 2) % state.seats.size
    val shouldRotateTopPod = !isMultiplayer && session.mode == MatchMode.PASS_AND_PLAY && settings.faceToFaceEnabled && state.seats.size == 2

    val statusHintText = when {
        session.toastMessageKey == "TIME_UP_AUTO_MOVE" -> stringResource(R.string.time_up_auto_move)
        session.isAiThinking -> stringResource(R.string.thinking)
        state.statusCode == "QUEEN_COVERED" -> stringResource(R.string.carrom_queen_covered)
        state.statusCode == "QUEEN_PENDING" -> stringResource(R.string.carrom_cover_queen)
        state.statusCode == "QUEEN_RETURNED" -> stringResource(R.string.carrom_queen_returned)
        state.statusCode == "FOUL" -> stringResource(R.string.carrom_foul_returned)
        isPlacementInvalid -> stringResource(R.string.carrom_overlap_warning)
        isAiming && aimCancelled -> stringResource(R.string.carrom_release_cancelled)
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Slim 48dp top utility bar (cleanly ABOVE all player pods and board)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.game_carrom),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = BnTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            SettingsGearButton(
                onClick = onOpenSettings,
                visualSize = 40.dp,
                iconSize = 19.dp,
                tag = "carrom_settings_icon_button",
            )
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onPause,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("carrom_pause_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = stringResource(R.string.pause),
                    tint = BnTextSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        if (multiplayerOverlayTop != null) {
            multiplayerOverlayTop()
        }

        // Top Player Pod Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.seats.size <= 2) {
                val topSeat = state.seats.getOrNull(topSeatIndex)
                if (topSeat != null) {
                    CarromPlayerPod(
                        state = state,
                        seatIndex = topSeat.seatIndex,
                        displayName = topSeat.name,
                        colorIndex = topSeat.colorIndex,
                        isActive = state.currentSeatIndex == topSeat.seatIndex,
                        remainingSec = session.turnTimeRemainingSec,
                        totalSec = session.turnTimeTotalSec,
                        avatarBitmap = if (topSeat.seatIndex == 0 && !isMultiplayer) avatarBitmap else null,
                        avatarStyle = profile.avatarStyleIndex,
                        showShapeMark = settings.colorBlindMarksEnabled,
                        modifier = Modifier.rotate(if (shouldRotateTopPod) 180f else 0f),
                    )
                }
                if (state.rules.preset != CarromPreset.DISC_POOL) {
                    QueenBadge(state = state)
                }
            } else {
                // 4-player top row: seat+1 (left) and seat+2 (top)
                val seatTopLeft = state.seats.getOrNull((localSeatIndex + 1) % 4)
                val seatTopRight = state.seats.getOrNull((localSeatIndex + 2) % 4)
                if (seatTopLeft != null) {
                    CarromPlayerPod(
                        state = state,
                        seatIndex = seatTopLeft.seatIndex,
                        displayName = seatTopLeft.name,
                        colorIndex = seatTopLeft.colorIndex,
                        isActive = state.currentSeatIndex == seatTopLeft.seatIndex,
                        remainingSec = session.turnTimeRemainingSec,
                        totalSec = session.turnTimeTotalSec,
                        avatarBitmap = null,
                        avatarStyle = seatTopLeft.colorIndex,
                        showShapeMark = settings.colorBlindMarksEnabled,
                    )
                }
                if (seatTopRight != null) {
                    CarromPlayerPod(
                        state = state,
                        seatIndex = seatTopRight.seatIndex,
                        displayName = seatTopRight.name,
                        colorIndex = seatTopRight.colorIndex,
                        isActive = state.currentSeatIndex == seatTopRight.seatIndex,
                        remainingSec = session.turnTimeRemainingSec,
                        totalSec = session.turnTimeTotalSec,
                        avatarBitmap = null,
                        avatarStyle = seatTopRight.colorIndex,
                        showShapeMark = settings.colorBlindMarksEnabled,
                    )
                }
            }
        }

        // Subtle status toast slot
        Box(
            modifier = Modifier.height(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (statusHintText != null) {
                val pillColor = if (state.statusCode == "FOUL" || isPlacementInvalid) SeatCoral else BnGold
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BnSurface,
                    border = BorderStroke(1.dp, pillColor.copy(alpha = 0.65f)),
                ) {
                    Text(
                        text = statusHintText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = BnTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Main Square Carrom Board with Single BoardLayoutMetrics + Single pointerInput
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val sidePx = min(constraints.maxWidth, constraints.maxHeight).toFloat()
            val sideDp = with(androidx.compose.ui.platform.LocalDensity.current) { sidePx.toDp() }

            Canvas(
                modifier = Modifier
                    .size(sideDp)
                    .testTag("carrom_board_canvas")
                    .pointerInput(state.currentSeatIndex, state.lastShotSeq, isHumanTurn, isAnimating, visualRotationQuarterTurns) {
                        if (!isHumanTurn || isAnimating) return@pointerInput
                        val metrics = CarromBoardMetrics(0f, 0f, size.width.toFloat())
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val visDownX = metrics.toNormX(down.position.x)
                            val visDownY = metrics.toNormY(down.position.y)
                            val (canDownX, canDownY) = metrics.visualToCanonical(visDownX, visDownY, visualRotationQuarterTurns)
                            val (curSx, curSy) = CarromGeometry.baselinePoint(activeSide, sliderBaselinePos)

                            val grabbingStriker = CarromHitTester.isTouchingStriker(canDownX, canDownY, curSx, curSy, 0.085)
                            if (grabbingStriker) {
                                isAiming = true
                                aimCancelled = true
                                aimPower = 0.0
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val vx = metrics.toNormX(change.position.x)
                                    val vy = metrics.toNormY(change.position.y)
                                    val (cx, cy) = metrics.visualToCanonical(vx, vy, visualRotationQuarterTurns)
                                    val aim = CarromHitTester.resolvePullBackAim(curSx, curSy, cx, cy)
                                    aimCancelled = aim.isCancelled
                                    aimDirX = aim.dirX
                                    aimDirY = aim.dirY
                                    aimPower = aim.power
                                    change.consume()
                                    if (!change.pressed) {
                                        isAiming = false
                                        if (!aim.isCancelled && !CarromHitTester.isPlacementOverlapping(state.pieces, activeSide, sliderBaselinePos)) {
                                            onShoot(sliderBaselinePos, aim.dirX, aim.dirY, aim.power)
                                        }
                                        break
                                    }
                                }
                            } else {
                                // Slide striker smoothly along active baseline track
                                val startT = CarromHitTester.clampBaselinePos(activeSide, canDownX, canDownY)
                                sliderBaselinePos = startT
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val vx = metrics.toNormX(change.position.x)
                                    val vy = metrics.toNormY(change.position.y)
                                    val (cx, cy) = metrics.visualToCanonical(vx, vy, visualRotationQuarterTurns)
                                    sliderBaselinePos = CarromHitTester.clampBaselinePos(activeSide, cx, cy)
                                    change.consume()
                                    if (!change.pressed) break
                                }
                            }
                        }
                    },
            ) {
                val metrics = CarromBoardMetrics(0f, 0f, size.width)
                drawCarromBoardSurface(metrics, visualRotationQuarterTurns, visualActiveSide)
                drawCarromPieces(
                    metrics = metrics,
                    pieces = renderedPieces,
                    rotationQuarterTurns = visualRotationQuarterTurns,
                    isPlacementInvalid = isPlacementInvalid,
                    activeSeatColor = SeatColors[(state.seats.getOrNull(state.currentSeatIndex)?.colorIndex ?: 0).mod(SeatColors.size)],
                )
                if (isAiming && isHumanTurn) {
                    val (sx, sy) = CarromGeometry.baselinePoint(activeSide, sliderBaselinePos)
                    val (vsx, vsy) = metrics.canonicalToVisual(sx, sy, visualRotationQuarterTurns)
                    val (vdx, vdy) = rotateVector(aimDirX, aimDirY, visualRotationQuarterTurns)
                    drawAimOverlay(
                        metrics = metrics,
                        strikerVisX = vsx,
                        strikerVisY = vsy,
                        dirX = vdx,
                        dirY = vdy,
                        power = aimPower,
                        cancelled = aimCancelled,
                        showExtendedGuide = settings.moveHintsEnabled,
                    )
                }
            }
        }

        // Bottom Baseline Helper Caption
        Text(
            text = if (isHumanTurn) stringResource(R.string.carrom_baseline_hint) else stringResource(R.string.turn_label, currentSeatObj?.name ?: ""),
            style = MaterialTheme.typography.labelMedium,
            color = BnTextSecondary,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        )

        // Bottom Player Pod Row (Local player ALWAYS upright at bottom!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val bottomSeat = state.seats.getOrNull(localSeatIndex) ?: state.seats.firstOrNull()
            if (bottomSeat != null) {
                CarromPlayerPod(
                    state = state,
                    seatIndex = bottomSeat.seatIndex,
                    displayName = bottomSeat.name,
                    colorIndex = bottomSeat.colorIndex,
                    isActive = state.currentSeatIndex == bottomSeat.seatIndex,
                    remainingSec = session.turnTimeRemainingSec,
                    totalSec = session.turnTimeTotalSec,
                    avatarBitmap = if (!isMultiplayer && bottomSeat.seatIndex == 0) avatarBitmap else null,
                    avatarStyle = profile.avatarStyleIndex,
                    showShapeMark = settings.colorBlindMarksEnabled,
                )
            }
            if (state.seats.size > 2) {
                val seatBottomRight = state.seats.getOrNull((localSeatIndex + 3) % 4)
                if (seatBottomRight != null) {
                    CarromPlayerPod(
                        state = state,
                        seatIndex = seatBottomRight.seatIndex,
                        displayName = seatBottomRight.name,
                        colorIndex = seatBottomRight.colorIndex,
                        isActive = state.currentSeatIndex == seatBottomRight.seatIndex,
                        remainingSec = session.turnTimeRemainingSec,
                        totalSec = session.turnTimeTotalSec,
                        avatarBitmap = null,
                        avatarStyle = seatBottomRight.colorIndex,
                        showShapeMark = settings.colorBlindMarksEnabled,
                    )
                }
            } else {
                val ownType = state.ownCoinTypeForSeat(bottomSeat?.seatIndex ?: 0)
                CoinOwnerChip(ownType = ownType)
            }
        }
    }
}

@Composable
private fun CarromPlayerPod(
    state: CarromState,
    seatIndex: Int,
    displayName: String,
    colorIndex: Int,
    isActive: Boolean,
    remainingSec: Int,
    totalSec: Int,
    avatarBitmap: Bitmap?,
    avatarStyle: Int,
    showShapeMark: Boolean,
    modifier: Modifier = Modifier,
) {
    val seatColor = SeatColors[colorIndex.mod(SeatColors.size)]
    val isPoints = state.rules.preset == CarromPreset.OFFICIAL_ICF || state.rules.preset == CarromPreset.FREESTYLE
    val scoreVal = state.scores.getOrElse(seatIndex) { 0 }
    val scoreText = if (isPoints) {
        stringResource(R.string.carrom_score_pts, scoreVal)
    } else {
        stringResource(R.string.carrom_pocketed_count, scoreVal)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CountdownAvatarRing(
            displayName = displayName,
            seatColor = seatColor,
            avatarBitmap = avatarBitmap,
            styleIndex = avatarStyle,
            isActive = isActive,
            remainingSec = if (isActive) remainingSec else 0,
            totalSec = totalSec,
            avatarSize = 36.dp,
        )
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (showShapeMark) {
                    Text(
                        text = SeatShapes[colorIndex.mod(SeatShapes.size)],
                        fontSize = 11.sp,
                        color = seatColor,
                    )
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium),
                    color = if (isActive) BnTextPrimary else BnTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = scoreText,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (isActive) seatColor else BnTextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QueenBadge(state: CarromState) {
    val label = when {
        state.queenCovered -> stringResource(R.string.carrom_queen_covered)
        state.queenPendingSeat != null -> stringResource(R.string.carrom_queen_pending)
        else -> stringResource(R.string.carrom_queen_label)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, CarromQueen.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(modifier = Modifier.size(9.dp).background(CarromQueen, CircleShape))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = BnTextPrimary)
        }
    }
}

@Composable
private fun CoinOwnerChip(ownType: CarromCoinType?) {
    val (color, label) = when (ownType) {
        CarromCoinType.WHITE -> CarromCoinWhite to stringResource(R.string.carrom_white_label)
        CarromCoinType.BLACK -> CarromCoinBlack to stringResource(R.string.carrom_black_label)
        null -> BnGold to stringResource(R.string.carrom_preset_freestyle)
        else -> CarromCoinWhite to ""
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = BnTextSecondary)
        }
    }
}

private fun rotateVector(dx: Double, dy: Double, quarterTurns: Int): Pair<Double, Double> = when (quarterTurns.mod(4)) {
    0 -> Pair(dx, dy)
    1 -> Pair(-dy, dx)
    2 -> Pair(-dx, -dy)
    else -> Pair(dy, -dx)
}

private fun DrawScope.drawCarromBoardSurface(
    metrics: CarromBoardMetrics,
    rotationQuarterTurns: Int,
    visualActiveSide: Int,
) {
    val s = metrics.boardSize
    val minP = (CarromGeometry.BOARD_MIN * s).toFloat()
    val spanP = (CarromGeometry.BOARD_SPAN * s).toFloat()

    // Outer beveled dark-wood frame
    drawRoundRect(
        color = CarromFrame,
        topLeft = Offset.Zero,
        size = Size(s, s),
        cornerRadius = CornerRadius(s * 0.045f, s * 0.045f),
    )
    drawRoundRect(
        color = Color(0xFF473528),
        topLeft = Offset(2f, 2f),
        size = Size(s - 4f, s - 4f),
        cornerRadius = CornerRadius(s * 0.044f, s * 0.044f),
        style = Stroke(width = 3f),
    )

    // Matte warm wood playing surface with subtle radial sheen
    drawRoundRect(
        brush = Brush.radialGradient(
            colors = listOf(CarromTan, CarromWoodInner),
            center = Offset(s * 0.5f, s * 0.48f),
            radius = s * 0.62f,
        ),
        topLeft = Offset(minP, minP),
        size = Size(spanP, spanP),
        cornerRadius = CornerRadius(s * 0.025f, s * 0.025f),
    )

    // Subtle classic diagonal guide arrows toward pockets
    val arrowLen = s * 0.19f
    val pocketOffsets = listOf(
        Pair(Offset(s * 0.15f, s * 0.15f), Offset(s * 0.34f, s * 0.34f)),
        Pair(Offset(s * 0.85f, s * 0.15f), Offset(s * 0.66f, s * 0.34f)),
        Pair(Offset(s * 0.85f, s * 0.85f), Offset(s * 0.66f, s * 0.66f)),
        Pair(Offset(s * 0.15f, s * 0.85f), Offset(s * 0.34f, s * 0.66f)),
    )
    for ((start, end) in pocketOffsets) {
        drawLine(
            color = CarromLineDark.copy(alpha = 0.45f),
            start = start,
            end = end,
            strokeWidth = s * 0.004f,
            cap = StrokeCap.Round,
        )
    }

    // Center Queen ring & compass rose
    val center = Offset(s * 0.5f, s * 0.5f)
    drawCircle(
        color = CarromQueen.copy(alpha = 0.25f),
        radius = (CarromGeometry.COIN_RADIUS * 1.15 * s).toFloat(),
        center = center,
    )
    drawCircle(
        color = CarromLineDark.copy(alpha = 0.65f),
        radius = (CarromGeometry.COIN_RADIUS * 1.15 * s).toFloat(),
        center = center,
        style = Stroke(width = s * 0.004f),
    )
    drawCircle(
        color = CarromLineDark.copy(alpha = 0.45f),
        radius = s * 0.135f,
        center = center,
        style = Stroke(width = s * 0.0045f),
    )
    for (k in 0 until 8) {
        val a = k * (PI / 4.0)
        drawLine(
            color = CarromLineDark.copy(alpha = 0.22f),
            start = Offset((center.x + cos(a) * s * 0.032f).toFloat(), (center.y + sin(a) * s * 0.032f).toFloat()),
            end = Offset((center.x + cos(a) * s * 0.135f).toFloat(), (center.y + sin(a) * s * 0.135f).toFloat()),
            strokeWidth = s * 0.003f,
        )
    }

    // Crisp double-line baselines with subtle red end-circles on all 4 sides
    val sr = (CarromGeometry.STRIKER_RADIUS * 0.92 * s).toFloat()
    for (side in 0 until 4) {
        val isActiveEdge = side == visualActiveSide
        val (p0x, p0y) = CarromGeometry.baselinePoint(side, 0.0)
        val (p1x, p1y) = CarromGeometry.baselinePoint(side, 1.0)
        val o0 = Offset(metrics.toPxX(p0x), metrics.toPxY(p0y))
        val o1 = Offset(metrics.toPxX(p1x), metrics.toPxY(p1y))
        val perpX = if (side == 0 || side == 2) 0f else s * 0.022f
        val perpY = if (side == 0 || side == 2) s * 0.022f else 0f
        val lineAlpha = if (isActiveEdge) 0.78f else 0.42f
        drawLine(CarromLineDark.copy(alpha = lineAlpha), Offset(o0.x - perpX, o0.y - perpY), Offset(o1.x - perpX, o1.y - perpY), strokeWidth = s * 0.004f)
        drawLine(CarromLineDark.copy(alpha = lineAlpha), Offset(o0.x + perpX, o0.y + perpY), Offset(o1.x + perpX, o1.y + perpY), strokeWidth = s * 0.004f)
        drawCircle(color = CarromQueen.copy(alpha = if (isActiveEdge) 0.92f else 0.55f), radius = sr * 0.62f, center = o0)
        drawCircle(color = CarromQueen.copy(alpha = if (isActiveEdge) 0.92f else 0.55f), radius = sr * 0.62f, center = o1)
        drawCircle(color = CarromLineDark.copy(alpha = 0.6f), radius = sr * 0.62f, center = o0, style = Stroke(width = s * 0.003f))
        drawCircle(color = CarromLineDark.copy(alpha = 0.6f), radius = sr * 0.62f, center = o1, style = Stroke(width = s * 0.003f))
    }

    // 4 deep corner pockets
    val pRad = (CarromGeometry.POCKET_RADIUS * s).toFloat()
    for ((px, py) in CarromGeometry.POCKETS) {
        val pc = Offset(metrics.toPxX(px), metrics.toPxY(py))
        drawCircle(color = Color(0xFF3E2D22), radius = pRad * 1.12f, center = pc)
        drawCircle(color = BnBackground, radius = pRad, center = pc)
    }
}

private fun DrawScope.drawCarromPieces(
    metrics: CarromBoardMetrics,
    pieces: List<CarromPiece>,
    rotationQuarterTurns: Int,
    isPlacementInvalid: Boolean,
    activeSeatColor: Color,
) {
    val s = metrics.boardSize
    for (p in pieces) {
        if (p.pocketed) continue
        val (vx, vy) = metrics.canonicalToVisual(p.x, p.y, rotationQuarterTurns)
        val center = Offset(metrics.toPxX(vx), metrics.toPxY(vy))
        val rad = (p.radius * s).toFloat()

        // Soft contact drop shadow
        drawCircle(
            color = Color.Black.copy(alpha = 0.28f),
            radius = rad * 1.02f,
            center = Offset(center.x + rad * 0.14f, center.y + rad * 0.18f),
        )

        val (fillColor, rimColor, innerRing) = when (p.type) {
            CarromCoinType.WHITE -> Triple(CarromCoinWhite, Color(0xFFCBBFA5), Color(0xFFE0D5BC))
            CarromCoinType.BLACK -> Triple(CarromCoinBlack, Color(0xFF424B57), Color(0xFF151A20))
            CarromCoinType.QUEEN -> Triple(CarromQueen, Color(0xFF8E2B2B), Color(0xFFE06E6E))
            CarromCoinType.STRIKER -> Triple(Color(0xFFF6F1E6), if (isPlacementInvalid) SeatCoral else activeSeatColor, BnGold)
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(fillColor.copy(alpha = 0.98f), rimColor),
                center = Offset(center.x - rad * 0.28f, center.y - rad * 0.28f),
                radius = rad * 1.4f,
            ),
            radius = rad,
            center = center,
        )
        drawCircle(
            color = innerRing,
            radius = rad * 0.62f,
            center = center,
            style = Stroke(width = rad * 0.16f),
        )
        drawCircle(
            color = if (p.type == CarromCoinType.STRIKER && isPlacementInvalid) SeatCoral else rimColor,
            radius = rad,
            center = center,
            style = Stroke(width = if (p.type == CarromCoinType.STRIKER) rad * 0.14f else rad * 0.08f),
        )
    }
}

private fun DrawScope.drawAimOverlay(
    metrics: CarromBoardMetrics,
    strikerVisX: Double,
    strikerVisY: Double,
    dirX: Double,
    dirY: Double,
    power: Double,
    cancelled: Boolean,
    showExtendedGuide: Boolean,
) {
    val s = metrics.boardSize
    val sc = Offset(metrics.toPxX(strikerVisX), metrics.toPxY(strikerVisY))
    val cancelRad = (CarromHitTester.CANCEL_RING_NORM * s).toFloat()

    // Cancel ring indicator
    drawCircle(
        color = if (cancelled) SeatCoral.copy(alpha = 0.55f) else BnTextPrimary.copy(alpha = 0.28f),
        radius = cancelRad,
        center = sc,
        style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))),
    )

    if (cancelled) return

    // Power ring
    val pRad = ((CarromGeometry.STRIKER_RADIUS + 0.015 + power * 0.055) * s).toFloat()
    drawCircle(
        color = BnGold.copy(alpha = 0.35f + (power * 0.45f).toFloat()),
        radius = pRad,
        center = sc,
        style = Stroke(width = 4f),
    )

    // Aim guide line (extended dotted when Move hints is ON; minimal short stub when OFF)
    val guideLen = if (showExtendedGuide) (0.14 + power * 0.32) * s else (0.06 + power * 0.05) * s
    val end = Offset((sc.x + dirX * guideLen).toFloat(), (sc.y + dirY * guideLen).toFloat())
    drawLine(
        color = if (showExtendedGuide) BnBackground.copy(alpha = 0.72f) else BnGold.copy(alpha = 0.75f),
        start = sc,
        end = end,
        strokeWidth = if (showExtendedGuide) 4f else 3f,
        cap = StrokeCap.Round,
        pathEffect = if (showExtendedGuide) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null,
    )
    if (showExtendedGuide) {
        drawCircle(color = BnGold, radius = 5f, center = end)
    }
}
