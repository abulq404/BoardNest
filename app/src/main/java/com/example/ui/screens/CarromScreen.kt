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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import com.example.games.carrom.CarromPieceSnapshot
import com.example.games.carrom.CarromPlaybackEvent
import com.example.games.carrom.CarromPlaybackEventType
import com.example.games.carrom.CarromPreset
import com.example.games.carrom.CarromShotFrame
import com.example.games.carrom.CarromState
import com.example.multiplayer.session.ConnectionStatus
import com.example.ui.components.CountdownAvatarRing
import com.example.ui.components.SettingsGearButton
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private val CarromCoinWhite = Color(0xFFF2ECDC)
private val CarromCoinBlack = Color(0xFF222931)
private val CarromWoodInner = Color(0xFFCFA878)
private val CarromLineDark = Color(0xFF4A3628)
private val PowerLowGreen = Color(0xFF4FA883)
private val PowerMidGold = Color(0xFFE2BE78)
private val PowerHighCoral = Color(0xFFD96B59)

private data class RenderedCarromPiece(
    val piece: CarromPiece,
    val scale: Float = 1f,
    val alpha: Float = 1f,
)

private data class CollisionPreview(
    val impactNormX: Double,
    val impactNormY: Double,
    val hitCoinNormX: Double? = null,
    val hitCoinNormY: Double? = null,
    val deflectDirX: Double = 0.0,
    val deflectDirY: Double = 0.0,
)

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
    connectionStatus: ConnectionStatus? = null,
    multiplayerOverlayTop: (@Composable () -> Unit)? = null,
    onPlaybackFinished: () -> Unit = {},
    onPlayClink: (Float) -> Unit = {},
    onPlayPocket: () -> Unit = {},
) {
    val state = session.state ?: return

    BackHandler {
        if (session.movesMade == 0) onExitZeroMove() else onPause()
    }

    // Rotate board locally so local player's baseline is ALWAYS anchored at Bottom (side 0)
    val localBaseSide = state.baselineSideForSeat(localSeatIndex)
    val visualRotationQuarterTurns = (4 - localBaseSide).mod(4)

    val activePlayback = session.activePlayback
    val currentSeatObj = state.seats.getOrNull(state.currentSeatIndex)
    val activeSide = state.baselineSideForSeat(state.currentSeatIndex)
    val visualActiveSide = (activeSide + visualRotationQuarterTurns).mod(4)

    // Striker accent color stays locked to shooter for the ENTIRE playback + 320ms settle pause
    val lockedStrikerSeat = session.lockedShooterSeat ?: state.currentSeatIndex
    val lockedStrikerColor = SeatColors[(state.seats.getOrNull(lockedStrikerSeat)?.colorIndex ?: lockedStrikerSeat).mod(SeatColors.size)]

    val turnKey = if (isMultiplayer) {
        "${state.currentSeatIndex}_${state.lastShotSeq}"
    } else {
        "${state.currentSeatIndex}_${state.turnNumber}_${state.lastShotSeq}"
    }

    var sliderBaselinePos by remember(turnKey) { mutableDoubleStateOf(0.5) }
    var isAiming by remember(turnKey) { mutableStateOf(false) }
    var aimDirX by remember(turnKey) { mutableDoubleStateOf(0.0) }
    var aimDirY by remember(turnKey) { mutableDoubleStateOf(-1.0) }
    var aimPower by remember(turnKey) { mutableDoubleStateOf(0.0) }
    var aimCancelled by remember(turnKey) { mutableStateOf(false) }
    var pullNormX by remember(turnKey) { mutableDoubleStateOf(0.5) }
    var pullNormY by remember(turnKey) { mutableDoubleStateOf(0.8) }

    // Frame-interpolated playback snapshots (supports 60/90/120 Hz smoothly via withFrameNanos)
    var interpolatedSnapshots by remember { mutableStateOf<Map<Int, CarromPieceSnapshot>?>(null) }
    var mpReplaying by remember { mutableStateOf(false) }
    var lastPlayedMpSeq by remember { mutableStateOf(state.lastShotSeq) }

    val latestOnPlaybackFinished by rememberUpdatedState(onPlaybackFinished)
    val latestOnPlayClink by rememberUpdatedState(onPlayClink)
    val latestOnPlayPocket by rememberUpdatedState(onPlayPocket)

    // Offline authoritative playback driven by session.activePlayback
    LaunchedEffect(activePlayback) {
        val pb = activePlayback ?: run {
            interpolatedSnapshots = null
            return@LaunchedEffect
        }
        val frames = pb.frames
        if (frames.isEmpty()) {
            latestOnPlaybackFinished()
            return@LaunchedEffect
        }
        val events = pb.events.sortedBy { it.frameIndex }
        var nextEventIdx = 0
        val startNanos = withFrameNanos { it }
        val durationSec = frames.last().timeSec.coerceAtLeast(pb.durationSec).coerceAtLeast(0.05)

        while (true) {
            val nowNanos = withFrameNanos { it }
            val elapsedSec = ((nowNanos - startNanos) / 1_000_000_000.0).coerceAtLeast(0.0)
            val (frameIdx, snapshotMap) = interpolateFramesAtTime(frames, elapsedSec)
            interpolatedSnapshots = snapshotMap

            while (nextEventIdx < events.size && events[nextEventIdx].frameIndex <= frameIdx) {
                dispatchPlaybackEvent(events[nextEventIdx], latestOnPlayClink, latestOnPlayPocket)
                nextEventIdx++
            }

            if (elapsedSec >= durationSec) {
                while (nextEventIdx < events.size) {
                    dispatchPlaybackEvent(events[nextEventIdx], latestOnPlayClink, latestOnPlayPocket)
                    nextEventIdx++
                }
                interpolatedSnapshots = frames.last().pieces.associateBy { it.id }
                break
            }
        }
        latestOnPlaybackFinished()
    }

    // Multiplayer fallback replay over state.lastShot.frames
    LaunchedEffect(isMultiplayer, state.lastShotSeq) {
        if (!isMultiplayer) return@LaunchedEffect
        if (state.lastShotSeq <= lastPlayedMpSeq) return@LaunchedEffect
        lastPlayedMpSeq = state.lastShotSeq
        val summary = state.lastShot ?: return@LaunchedEffect
        val frames = summary.frames
        if (frames.isEmpty()) return@LaunchedEffect
        mpReplaying = true
        val events = summary.playbackEvents.sortedBy { it.frameIndex }
        var nextEventIdx = 0
        val hasTimestamps = frames.last().timeSec > 0.0
        val totalDuration = if (hasTimestamps) frames.last().timeSec else frames.size * (1.0 / 60.0)
        val startNanos = withFrameNanos { it }

        while (true) {
            val nowNanos = withFrameNanos { it }
            val elapsedSec = ((nowNanos - startNanos) / 1_000_000_000.0).coerceAtLeast(0.0)
            val (frameIdx, snapshotMap) = if (hasTimestamps) {
                interpolateFramesAtTime(frames, elapsedSec)
            } else {
                val idx = ((elapsedSec * 60.0).toInt()).coerceIn(0, frames.lastIndex)
                idx to frames[idx].pieces.associateBy { it.id }
            }
            interpolatedSnapshots = snapshotMap

            while (nextEventIdx < events.size && events[nextEventIdx].frameIndex <= frameIdx) {
                dispatchPlaybackEvent(events[nextEventIdx], latestOnPlayClink, latestOnPlayPocket)
                nextEventIdx++
            }

            if (elapsedSec >= totalDuration) {
                interpolatedSnapshots = null
                mpReplaying = false
                break
            }
        }
    }

    val isPlayingBack = activePlayback != null || session.isAnimatingShot || mpReplaying
    val isHumanTurn = session.outcome == null &&
        !session.isAiThinking &&
        !isPlayingBack &&
        if (isMultiplayer) state.currentSeatIndex == localSeatIndex
        else currentSeatObj?.kind == SeatKind.HUMAN

    val isInteractive = isHumanTurn && !isPlayingBack

    val renderedPieces = remember(state.pieces, interpolatedSnapshots, sliderBaselinePos, isInteractive, session.aiAimPreview, activeSide) {
        val snapMap = interpolatedSnapshots
        val aiPreview = session.aiAimPreview
        when {
            snapMap != null -> {
                state.pieces.map { p ->
                    val s = snapMap[p.id]
                    if (s != null) {
                        val drawPiece = p.copy(
                            x = s.x,
                            y = s.y,
                            pocketed = if (s.pocketed && s.scale <= 0.01 && s.alpha <= 0.01) true else false,
                        )
                        RenderedCarromPiece(
                            piece = drawPiece,
                            scale = s.scale.toFloat().coerceIn(0f, 1.05f),
                            alpha = s.alpha.toFloat().coerceIn(0f, 1f),
                        )
                    } else {
                        RenderedCarromPiece(p)
                    }
                }
            }
            aiPreview != null -> {
                val (sx, sy) = CarromGeometry.baselinePoint(activeSide, aiPreview.baselinePos)
                state.pieces.map { p ->
                    if (p.type == CarromCoinType.STRIKER) RenderedCarromPiece(p.copy(x = sx, y = sy, pocketed = false))
                    else RenderedCarromPiece(p)
                }
            }
            isInteractive -> {
                val (sx, sy) = CarromGeometry.baselinePoint(activeSide, sliderBaselinePos)
                state.pieces.map { p ->
                    if (p.type == CarromCoinType.STRIKER) RenderedCarromPiece(p.copy(x = sx, y = sy, pocketed = false))
                    else RenderedCarromPiece(p)
                }
            }
            else -> state.pieces.map { RenderedCarromPiece(it) }
        }
    }

    val isPlacementInvalid = isInteractive &&
        CarromHitTester.isPlacementOverlapping(state.pieces, activeSide, sliderBaselinePos)

    val topSeatIndex = if (state.seats.size <= 2) (if (localSeatIndex == 0) 1 else 0) else (localSeatIndex + 2) % state.seats.size
    val shouldRotateTopPod = !isMultiplayer && session.mode == MatchMode.PASS_AND_PLAY && settings.faceToFaceEnabled && state.seats.size == 2
    val showTopSlider = shouldRotateTopPod && activeSide == 2

    val statusHintText = when {
        session.toastMessageKey == "TIME_UP_AUTO_MOVE" -> stringResource(R.string.time_up_auto_move)
        session.isAiThinking && session.aiAimPreview == null -> stringResource(R.string.thinking)
        state.statusCode == "QUEEN_COVERED" -> stringResource(R.string.carrom_queen_covered)
        state.statusCode == "QUEEN_PENDING" -> stringResource(R.string.carrom_cover_queen)
        state.statusCode == "QUEEN_RETURNED" -> stringResource(R.string.carrom_queen_returned)
        state.statusCode == "FOUL" -> stringResource(R.string.carrom_foul_returned)
        isPlacementInvalid -> stringResource(R.string.carrom_overlap_warning)
        isAiming && aimCancelled -> stringResource(R.string.carrom_release_cancelled)
        else -> null
    }

    val latestBaselinePos by rememberUpdatedState(sliderBaselinePos)
    val latestPieces by rememberUpdatedState(state.pieces)
    val latestActiveSide by rememberUpdatedState(activeSide)
    val latestRot by rememberUpdatedState(visualRotationQuarterTurns)
    val latestOnShoot by rememberUpdatedState(onShoot)
    val density = LocalDensity.current
    val strikerHitRadiusPx = with(density) { 60.dp.toPx() }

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
            if (isMultiplayer && connectionStatus != null) {
                ConnectionStatusDot(status = connectionStatus)
                Spacer(modifier = Modifier.width(6.dp))
            }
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
                        isActive = lockedStrikerSeat == topSeat.seatIndex,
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
                val seatTopLeft = state.seats.getOrNull((localSeatIndex + 1) % 4)
                val seatTopRight = state.seats.getOrNull((localSeatIndex + 2) % 4)
                if (seatTopLeft != null) {
                    CarromPlayerPod(
                        state = state,
                        seatIndex = seatTopLeft.seatIndex,
                        displayName = seatTopLeft.name,
                        colorIndex = seatTopLeft.colorIndex,
                        isActive = lockedStrikerSeat == seatTopLeft.seatIndex,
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
                        isActive = lockedStrikerSeat == seatTopRight.seatIndex,
                        remainingSec = session.turnTimeRemainingSec,
                        totalSec = session.turnTimeTotalSec,
                        avatarBitmap = null,
                        avatarStyle = seatTopRight.colorIndex,
                        showShapeMark = settings.colorBlindMarksEnabled,
                    )
                }
            }
        }

        // Top mirrored baseline slider for 2P Pass & Play face-to-face mode
        if (showTopSlider) {
            CarromBaselineSliderBar(
                value = sliderBaselinePos,
                enabled = isInteractive,
                isInvalid = isPlacementInvalid,
                accentColor = lockedStrikerColor,
                turnKey = turnKey,
                onValueChange = { sliderBaselinePos = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp)
                    .rotate(180f)
                    .testTag("carrom_baseline_slider_top"),
            )
        } else {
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
        }

        // Main Square Carrom Board — Dedicated Striker Pull-Back Aim Area (Conflict-Free!)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val sidePx = min(constraints.maxWidth, constraints.maxHeight).toFloat()
            val sideDp = with(density) { sidePx.toDp() }

            Canvas(
                modifier = Modifier
                    .size(sideDp)
                    .testTag("carrom_board_canvas")
                    .pointerInput(turnKey, isInteractive) {
                        if (!isInteractive) return@pointerInput
                        val metrics = CarromBoardMetrics(0f, 0f, size.width.toFloat())
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val curSide = latestActiveSide
                            val curRot = latestRot
                            val curBase = latestBaselinePos
                            val (curSx, curSy) = CarromGeometry.baselinePoint(curSide, curBase)
                            val (visSx, visSy) = metrics.canonicalToVisual(curSx, curSy, curRot)
                            val sxPx = metrics.toPxX(visSx)
                            val syPx = metrics.toPxY(visSy)

                            // Strictly capture drag ONLY when pressing within generous 60dp radius around striker
                            if (hypot(down.position.x - sxPx, down.position.y - syPx) > strikerHitRadiusPx) {
                                return@awaitEachGesture
                            }

                            isAiming = true
                            aimCancelled = true
                            aimPower = 0.0
                            pullNormX = visSx
                            pullNormY = visSy
                            down.consume()

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val vx = metrics.toNormX(change.position.x)
                                val vy = metrics.toNormY(change.position.y)
                                val (cx, cy) = metrics.visualToCanonical(vx, vy, curRot)
                                val pullX = cx - curSx
                                val pullY = cy - curSy
                                val dist = hypot(pullX, pullY)

                                val (vPullX, vPullY) = if (dist > CarromHitTester.MAX_PULL_NORM) {
                                    val clampedScale = CarromHitTester.MAX_PULL_NORM / dist
                                    val clampedCanX = curSx + pullX * clampedScale
                                    val clampedCanY = curSy + pullY * clampedScale
                                    metrics.canonicalToVisual(clampedCanX, clampedCanY, curRot)
                                } else {
                                    Pair(vx, vy)
                                }
                                pullNormX = vPullX
                                pullNormY = vPullY

                                if (dist <= CarromHitTester.CANCEL_RING_NORM) {
                                    aimCancelled = true
                                    aimPower = 0.0
                                } else {
                                    val rawNorm = ((dist - CarromHitTester.CANCEL_RING_NORM) / (CarromHitTester.MAX_PULL_NORM - CarromHitTester.CANCEL_RING_NORM)).coerceIn(0.0, 1.0)
                                    val curvedPower = rawNorm.pow(1.45).coerceIn(0.05, 1.0)
                                    aimCancelled = false
                                    aimDirX = -pullX / dist
                                    aimDirY = -pullY / dist
                                    aimPower = curvedPower
                                }
                                change.consume()

                                if (!change.pressed) {
                                    val shouldFire = !aimCancelled && !CarromHitTester.isPlacementOverlapping(latestPieces, curSide, curBase)
                                    val fireDx = aimDirX
                                    val fireDy = aimDirY
                                    val firePower = aimPower
                                    isAiming = false
                                    if (shouldFire) {
                                        latestOnShoot(curBase, fireDx, fireDy, firePower)
                                    }
                                    break
                                }
                            }
                        }
                    },
            ) {
                val metrics = CarromBoardMetrics(0f, 0f, size.width)
                drawCarromBoardSurface(metrics, visualActiveSide)
                drawCarromPieces(
                    metrics = metrics,
                    pieces = renderedPieces,
                    rotationQuarterTurns = visualRotationQuarterTurns,
                    isPlacementInvalid = isPlacementInvalid,
                    activeSeatColor = lockedStrikerColor,
                )

                val aiPreview = session.aiAimPreview
                if (aiPreview != null && !isPlayingBack) {
                    val (sx, sy) = CarromGeometry.baselinePoint(activeSide, aiPreview.baselinePos)
                    val (vsx, vsy) = metrics.canonicalToVisual(sx, sy, visualRotationQuarterTurns)
                    val (vdx, vdy) = rotateVector(aiPreview.dirX, aiPreview.dirY, visualRotationQuarterTurns)
                    drawAiPreviewOverlay(
                        metrics = metrics,
                        strikerVisX = vsx,
                        strikerVisY = vsy,
                        dirX = vdx,
                        dirY = vdy,
                        power = aiPreview.power,
                        seatColor = lockedStrikerColor,
                    )
                }

                if (isAiming && isInteractive) {
                    val (sx, sy) = CarromGeometry.baselinePoint(activeSide, sliderBaselinePos)
                    val (vsx, vsy) = metrics.canonicalToVisual(sx, sy, visualRotationQuarterTurns)
                    val (vdx, vdy) = rotateVector(aimDirX, aimDirY, visualRotationQuarterTurns)
                    val preview = if (!aimCancelled && settings.moveHintsEnabled) {
                        computeFirstCollision(
                            pieces = state.pieces,
                            startX = sx,
                            startY = sy,
                            dirX = aimDirX,
                            dirY = aimDirY,
                        )?.let { hit ->
                            val (vix, viy) = metrics.canonicalToVisual(hit.impactNormX, hit.impactNormY, visualRotationQuarterTurns)
                            val vCoin = if (hit.hitCoinNormX != null && hit.hitCoinNormY != null) {
                                metrics.canonicalToVisual(hit.hitCoinNormX, hit.hitCoinNormY, visualRotationQuarterTurns)
                            } else null
                            val (vdflX, vdflY) = rotateVector(hit.deflectDirX, hit.deflectDirY, visualRotationQuarterTurns)
                            CollisionPreview(vix, viy, vCoin?.first, vCoin?.second, vdflX, vdflY)
                        }
                    } else null

                    drawAimOverlay(
                        metrics = metrics,
                        strikerVisX = vsx,
                        strikerVisY = vsy,
                        pullVisX = pullNormX,
                        pullVisY = pullNormY,
                        dirX = vdx,
                        dirY = vdy,
                        power = aimPower,
                        cancelled = aimCancelled,
                        showExtendedGuide = settings.moveHintsEnabled,
                        collisionPreview = preview,
                    )
                }
            }
        }

        // Dedicated 54dp Baseline Positioning Slider Bar (tucked cleanly beneath the board!)
        if (!showTopSlider) {
            CarromBaselineSliderBar(
                value = sliderBaselinePos,
                enabled = isInteractive,
                isInvalid = isPlacementInvalid,
                accentColor = lockedStrikerColor,
                turnKey = turnKey,
                onValueChange = { sliderBaselinePos = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp)
                    .testTag("carrom_baseline_slider"),
            )
        } else {
            Box(modifier = Modifier.height(26.dp), contentAlignment = Alignment.Center) {
                if (statusHintText != null) {
                    val pillColor = if (state.statusCode == "FOUL" || isPlacementInvalid) SeatCoral else BnGold
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BnSurface,
                        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.65f)),
                        modifier = Modifier.rotate(180f),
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
        }

        // Bottom Baseline Helper Caption
        Text(
            text = if (isInteractive) stringResource(R.string.carrom_baseline_hint) else stringResource(R.string.turn_label, currentSeatObj?.name ?: ""),
            style = MaterialTheme.typography.labelMedium,
            color = BnTextSecondary,
            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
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
                    isActive = lockedStrikerSeat == bottomSeat.seatIndex,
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
                        isActive = lockedStrikerSeat == seatBottomRight.seatIndex,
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
private fun CarromBaselineSliderBar(
    value: Double,
    enabled: Boolean,
    isInvalid: Boolean,
    accentColor: Color,
    turnKey: String,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val clampedValue = value.coerceIn(0.0, 1.0).toFloat()

    Box(
        modifier = modifier
            .height(54.dp)
            .pointerInput(turnKey, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture
                    val insetPx = with(this) { 20.dp.toPx() }
                    val trackSpan = (size.width - insetPx * 2f).coerceAtLeast(1f)
                    latestOnValueChange(((down.position.x - insetPx) / trackSpan).toDouble().coerceIn(0.0, 1.0))
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        latestOnValueChange(((change.position.x - insetPx) / trackSpan).toDouble().coerceIn(0.0, 1.0))
                        change.consume()
                        if (!change.pressed) break
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 20.dp.toPx()
            val trackY = size.height / 2f
            val trackW = (size.width - inset * 2f).coerceAtLeast(1f)
            val trackH = 12.dp.toPx()

            // Recessed groove pill
            drawRoundRect(
                color = if (enabled) Color(0xFF1A2430) else Color(0xFF141B24),
                topLeft = Offset(inset, trackY - trackH / 2f),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
            drawRoundRect(
                color = if (isInvalid && enabled) SeatCoral.copy(alpha = 0.72f) else BnBorder.copy(alpha = if (enabled) 0.85f else 0.4f),
                topLeft = Offset(inset, trackY - trackH / 2f),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                style = Stroke(width = 1.4.dp.toPx()),
            )

            // Subtle end-cap circles mimicking Carrom baseline red dots
            val endR = 3.2.dp.toPx()
            drawCircle(CarromQueen.copy(alpha = if (enabled) 0.85f else 0.35f), endR, Offset(inset + endR * 1.4f, trackY))
            drawCircle(CarromQueen.copy(alpha = if (enabled) 0.85f else 0.35f), endR, Offset(inset + trackW - endR * 1.4f, trackY))

            // Tactile rounded grip thumb with subtle knurled grooves synced 1:1 with sliderBaselinePos
            val thumbX = inset + clampedValue * trackW
            val thumbHalfW = 15.dp.toPx()
            val thumbHalfH = 13.5.dp.toPx()
            val thumbCorner = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            val thumbOutline = if (isInvalid && enabled) SeatCoral else if (enabled) accentColor else BnBorder

            drawRoundRect(
                color = Color.Black.copy(alpha = 0.42f),
                topLeft = Offset(thumbX - thumbHalfW, trackY - thumbHalfH + 2.dp.toPx()),
                size = Size(thumbHalfW * 2f, thumbHalfH * 2f),
                cornerRadius = thumbCorner,
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFAF5EC), Color(0xFFE6DEC9), Color(0xFFCBBFA5)),
                    startY = trackY - thumbHalfH,
                    endY = trackY + thumbHalfH,
                ),
                topLeft = Offset(thumbX - thumbHalfW, trackY - thumbHalfH),
                size = Size(thumbHalfW * 2f, thumbHalfH * 2f),
                cornerRadius = thumbCorner,
            )
            // Subtle knurled grip grooves across the thumb center
            val grooveH = 6.5.dp.toPx()
            val grooveGap = 4.2.dp.toPx()
            for (g in -1..1) {
                val gx = thumbX + g * grooveGap
                drawLine(
                    color = Color(0xFF7D7260).copy(alpha = if (enabled) 0.55f else 0.25f),
                    start = Offset(gx, trackY - grooveH),
                    end = Offset(gx, trackY + grooveH),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = if (enabled) 0.65f else 0.25f),
                    start = Offset(gx + 0.9.dp.toPx(), trackY - grooveH),
                    end = Offset(gx + 0.9.dp.toPx(), trackY + grooveH),
                    strokeWidth = 0.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawRoundRect(
                color = thumbOutline,
                topLeft = Offset(thumbX - thumbHalfW, trackY - thumbHalfH),
                size = Size(thumbHalfW * 2f, thumbHalfH * 2f),
                cornerRadius = thumbCorner,
                style = Stroke(width = 2.6.dp.toPx()),
            )
        }
    }
}

private fun interpolateFramesAtTime(
    frames: List<CarromShotFrame>,
    elapsedSec: Double,
): Pair<Int, Map<Int, CarromPieceSnapshot>> {
    if (frames.size == 1 || elapsedSec <= frames.first().timeSec) {
        return 0 to frames.first().pieces.associateBy { it.id }
    }
    if (elapsedSec >= frames.last().timeSec) {
        return frames.lastIndex to frames.last().pieces.associateBy { it.id }
    }
    var low = 0
    var high = frames.lastIndex - 1
    while (low <= high) {
        val mid = (low + high) ushr 1
        val t0 = frames[mid].timeSec
        val t1 = frames[mid + 1].timeSec
        when {
            elapsedSec < t0 -> high = mid - 1
            elapsedSec > t1 -> low = mid + 1
            else -> {
                val f0 = frames[mid]
                val f1 = frames[mid + 1]
                val span = (t1 - t0).coerceAtLeast(1e-6)
                val alpha = ((elapsedSec - t0) / span).coerceIn(0.0, 1.0)
                val map1 = f1.pieces.associateBy { it.id }
                val blended = HashMap<Int, CarromPieceSnapshot>(f0.pieces.size)
                for (p0 in f0.pieces) {
                    val p1 = map1[p0.id]
                    if (p1 == null) {
                        blended[p0.id] = p0
                    } else if (p1.pocketed != p0.pocketed) {
                        blended[p0.id] = if (alpha >= 0.5) p1 else p0
                    } else {
                        blended[p0.id] = CarromPieceSnapshot(
                            id = p0.id,
                            x = p0.x + (p1.x - p0.x) * alpha,
                            y = p0.y + (p1.y - p0.y) * alpha,
                            pocketed = p1.pocketed,
                            scale = p0.scale + (p1.scale - p0.scale) * alpha,
                            alpha = p0.alpha + (p1.alpha - p0.alpha) * alpha,
                        )
                    }
                }
                return mid to blended
            }
        }
    }
    return frames.lastIndex to frames.last().pieces.associateBy { it.id }
}

private fun dispatchPlaybackEvent(
    event: CarromPlaybackEvent,
    onPlayClink: (Float) -> Unit,
    onPlayPocket: () -> Unit,
) {
    when (event.type) {
        CarromPlaybackEventType.COIN_HIT,
        CarromPlaybackEventType.STRIKER_HIT,
        CarromPlaybackEventType.WALL_HIT,
        -> onPlayClink(event.intensity.toFloat().coerceIn(0.2f, 1f))
        CarromPlaybackEventType.POCKET_COIN,
        CarromPlaybackEventType.POCKET_QUEEN,
        CarromPlaybackEventType.POCKET_FOUL,
        -> onPlayPocket()
    }
}

private fun computeFirstCollision(
    pieces: List<CarromPiece>,
    startX: Double,
    startY: Double,
    dirX: Double,
    dirY: Double,
): CollisionPreview? {
    val len = hypot(dirX, dirY)
    if (len < 1e-6) return null
    val ux = dirX / len
    val uy = dirY / len
    val sr = CarromGeometry.STRIKER_RADIUS

    var bestT = Double.POSITIVE_INFINITY
    var hitCoin: CarromPiece? = null

    for (p in pieces) {
        if (p.pocketed || p.type == CarromCoinType.STRIKER) continue
        val ocX = p.x - startX
        val ocY = p.y - startY
        val proj = ocX * ux + ocY * uy
        if (proj <= 0.0) continue
        val perpSq = (ocX * ocX + ocY * ocY) - proj * proj
        val hitDist = sr + p.radius
        val hitDistSq = hitDist * hitDist
        if (perpSq >= hitDistSq) continue
        val thc = sqrt((hitDistSq - perpSq).coerceAtLeast(0.0))
        val tHit = proj - thc
        if (tHit > 0.001 && tHit < bestT) {
            bestT = tHit
            hitCoin = p
        }
    }

    // Cushion wall fallback distance
    val minB = CarromGeometry.BOARD_MIN + sr
    val maxB = CarromGeometry.BOARD_MAX - sr
    var wallT = Double.POSITIVE_INFINITY
    if (ux > 1e-6) wallT = minOf(wallT, (maxB - startX) / ux)
    if (ux < -1e-6) wallT = minOf(wallT, (minB - startX) / ux)
    if (uy > 1e-6) wallT = minOf(wallT, (maxB - startY) / uy)
    if (uy < -1e-6) wallT = minOf(wallT, (minB - startY) / uy)

    val chosenCoin = hitCoin
    if (chosenCoin != null && bestT <= wallT) {
        val ix = startX + ux * bestT
        val iy = startY + uy * bestT
        val nx = chosenCoin.x - ix
        val ny = chosenCoin.y - iy
        val nLen = hypot(nx, ny).coerceAtLeast(1e-6)
        return CollisionPreview(
            impactNormX = ix,
            impactNormY = iy,
            hitCoinNormX = chosenCoin.x,
            hitCoinNormY = chosenCoin.y,
            deflectDirX = nx / nLen,
            deflectDirY = ny / nLen,
        )
    }

    if (wallT.isFinite() && wallT > 0.01) {
        return CollisionPreview(
            impactNormX = startX + ux * wallT,
            impactNormY = startY + uy * wallT,
        )
    }
    return null
}

private fun powerColorFor(power: Double): Color {
    val p = power.coerceIn(0.0, 1.0).toFloat()
    return if (p < 0.5f) {
        lerp(PowerLowGreen, PowerMidGold, p * 2f)
    } else {
        lerp(PowerMidGold, PowerHighCoral, (p - 0.5f) * 2f)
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
    visualActiveSide: Int,
) {
    val s = metrics.boardSize
    val minP = (CarromGeometry.BOARD_MIN * s).toFloat()
    val spanP = (CarromGeometry.BOARD_SPAN * s).toFloat()

    // Layered dark walnut beveled frame (#24170F -> #3D281A -> #5A3B24)
    val outerCorner = CornerRadius(s * 0.048f, s * 0.048f)
    drawRoundRect(
        color = Color(0xFF24170F),
        topLeft = Offset.Zero,
        size = Size(s, s),
        cornerRadius = outerCorner,
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF5A3B24), Color(0xFF3D281A), Color(0xFF24170F)),
            start = Offset.Zero,
            end = Offset(s, s),
        ),
        topLeft = Offset(s * 0.008f, s * 0.008f),
        size = Size(s * 0.984f, s * 0.984f),
        cornerRadius = CornerRadius(s * 0.044f, s * 0.044f),
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF3D281A), Color(0xFF24170F)),
            start = Offset.Zero,
            end = Offset(s, s),
        ),
        topLeft = Offset(s * 0.022f, s * 0.022f),
        size = Size(s * 0.956f, s * 0.956f),
        cornerRadius = CornerRadius(s * 0.036f, s * 0.036f),
    )
    // Subtle top-left bevel highlight seam
    drawRoundRect(
        color = Color(0xFF7B5639).copy(alpha = 0.42f),
        topLeft = Offset(s * 0.01f, s * 0.01f),
        size = Size(s * 0.98f, s * 0.98f),
        cornerRadius = CornerRadius(s * 0.043f, s * 0.043f),
        style = Stroke(width = 2.2f),
    )

    // Matte warm wood playing surface with subtle radial sheen + inner recess shadow
    val playCorner = CornerRadius(s * 0.026f, s * 0.026f)
    drawRoundRect(
        brush = Brush.radialGradient(
            colors = listOf(CarromTan, CarromWoodInner),
            center = Offset(s * 0.5f, s * 0.48f),
            radius = s * 0.62f,
        ),
        topLeft = Offset(minP, minP),
        size = Size(spanP, spanP),
        cornerRadius = playCorner,
    )
    drawRoundRect(
        color = Color(0xFF24170F).copy(alpha = 0.36f),
        topLeft = Offset(minP, minP),
        size = Size(spanP, spanP),
        cornerRadius = playCorner,
        style = Stroke(width = s * 0.009f),
    )

    // Classic diagonal guide lines toward pockets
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

    // 4 deep corner pockets with inward radial shadows
    val pRad = (CarromGeometry.POCKET_RADIUS * s).toFloat()
    for ((px, py) in CarromGeometry.POCKETS) {
        val pc = Offset(metrics.toPxX(px), metrics.toPxY(py))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF0A0F14), Color(0xFF24170F), Color(0xFF3E281A), Color.Transparent),
                center = pc,
                radius = pRad * 1.42f,
            ),
            radius = pRad * 1.42f,
            center = pc,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF070B0E), Color(0xFF161D24), Color(0xFF2A1C13)),
                center = Offset(pc.x + pRad * 0.14f, pc.y + pRad * 0.14f),
                radius = pRad * 1.15f,
            ),
            radius = pRad,
            center = pc,
        )
        drawCircle(
            color = Color(0xFF5A3B24).copy(alpha = 0.48f),
            radius = pRad * 1.03f,
            center = pc,
            style = Stroke(width = (s * 0.004f).coerceAtLeast(1.2f)),
        )
    }
}

private fun DrawScope.drawCarromPieces(
    metrics: CarromBoardMetrics,
    pieces: List<RenderedCarromPiece>,
    rotationQuarterTurns: Int,
    isPlacementInvalid: Boolean,
    activeSeatColor: Color,
) {
    val s = metrics.boardSize
    for (rp in pieces) {
        val p = rp.piece
        if (p.pocketed || rp.alpha <= 0.01f || rp.scale <= 0.01f) continue
        val (vx, vy) = metrics.canonicalToVisual(p.x, p.y, rotationQuarterTurns)
        val center = Offset(metrics.toPxX(vx), metrics.toPxY(vy))
        val rad = (p.radius * s).toFloat() * rp.scale
        val alpha = rp.alpha

        // Soft contact drop shadow
        drawCircle(
            color = Color.Black.copy(alpha = 0.28f * alpha),
            radius = rad * 1.02f,
            center = Offset(center.x + rad * 0.14f, center.y + rad * 0.18f),
        )

        val (fillColor, rimColor, innerRing) = when (p.type) {
            CarromCoinType.WHITE -> Triple(CarromCoinWhite, Color(0xFFCBBFA5), Color(0xFFE0D5BC))
            CarromCoinType.BLACK -> Triple(CarromCoinBlack, Color(0xFF424B57), Color(0xFF151A20))
            CarromCoinType.QUEEN -> Triple(CarromQueen, Color(0xFF8E2B2B), Color(0xFFE06E6E))
            CarromCoinType.STRIKER -> Triple(
                Color(0xFFF6F1E6),
                if (isPlacementInvalid) SeatCoral else activeSeatColor,
                BnGold,
            )
        }

        // Subtle spin-shrink sink cue as pocketed coins spiral down
        val isSinking = rp.scale < 0.99f
        val spinAngle = if (isSinking) ((1f - rp.scale) * 720f * (Math.PI / 180.0)) else 0.0
        val hlOffsetX = (-cos(spinAngle + Math.PI * 0.25) * rad * 0.28).toFloat()
        val hlOffsetY = (-sin(spinAngle + Math.PI * 0.25) * rad * 0.28).toFloat()

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(fillColor.copy(alpha = 0.98f * alpha), rimColor.copy(alpha = alpha)),
                center = Offset(center.x + hlOffsetX, center.y + hlOffsetY),
                radius = rad * 1.4f,
            ),
            radius = rad,
            center = center,
        )
        drawCircle(
            color = innerRing.copy(alpha = alpha),
            radius = rad * 0.62f,
            center = center,
            style = Stroke(width = (rad * 0.16f).coerceAtLeast(1f)),
        )
        if (isSinking) {
            // Rotating radial notch gives unmistakable spin-down perception into pocket
            val nx = center.x + (cos(spinAngle) * rad * 0.62).toFloat()
            val ny = center.y + (sin(spinAngle) * rad * 0.62).toFloat()
            drawCircle(
                color = fillColor.copy(alpha = alpha * 0.85f),
                radius = (rad * 0.14f).coerceAtLeast(1f),
                center = Offset(nx, ny),
            )
        }
        drawCircle(
            color = (if (p.type == CarromCoinType.STRIKER && isPlacementInvalid) SeatCoral else rimColor).copy(alpha = alpha),
            radius = rad,
            center = center,
            style = Stroke(width = (if (p.type == CarromCoinType.STRIKER) rad * 0.14f else rad * 0.08f).coerceAtLeast(1f)),
        )
    }
}

private fun DrawScope.drawAiPreviewOverlay(
    metrics: CarromBoardMetrics,
    strikerVisX: Double,
    strikerVisY: Double,
    dirX: Double,
    dirY: Double,
    power: Double,
    seatColor: Color,
) {
    val s = metrics.boardSize
    val sc = Offset(metrics.toPxX(strikerVisX), metrics.toPxY(strikerVisY))
    val pRad = ((CarromGeometry.STRIKER_RADIUS + 0.012 + power * 0.03) * s).toFloat()
    drawCircle(
        color = seatColor.copy(alpha = 0.55f),
        radius = pRad,
        center = sc,
        style = Stroke(width = 3.5f),
    )
    val guideLen = (0.12 + power * 0.22) * s
    val end = Offset((sc.x + dirX * guideLen).toFloat(), (sc.y + dirY * guideLen).toFloat())
    drawLine(
        color = seatColor.copy(alpha = 0.68f),
        start = sc,
        end = end,
        strokeWidth = 3.5f,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
    )
    drawCircle(color = seatColor.copy(alpha = 0.85f), radius = 4.5f, center = end)
}

private fun DrawScope.drawAimOverlay(
    metrics: CarromBoardMetrics,
    strikerVisX: Double,
    strikerVisY: Double,
    pullVisX: Double,
    pullVisY: Double,
    dirX: Double,
    dirY: Double,
    power: Double,
    cancelled: Boolean,
    showExtendedGuide: Boolean,
    collisionPreview: CollisionPreview?,
) {
    val s = metrics.boardSize
    val sc = Offset(metrics.toPxX(strikerVisX), metrics.toPxY(strikerVisY))
    val pullPt = Offset(metrics.toPxX(pullVisX), metrics.toPxY(pullVisY))
    val cancelRad = (CarromHitTester.CANCEL_RING_NORM * s).toFloat()

    // Inner cancel ring indicator
    drawCircle(
        color = if (cancelled) SeatCoral.copy(alpha = 0.68f) else BnTextPrimary.copy(alpha = 0.28f),
        radius = cancelRad,
        center = sc,
        style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))),
    )

    if (cancelled) return

    val pColor = powerColorFor(power)

    // Taut pullback cord + handle dot behind striker
    drawLine(
        color = pColor.copy(alpha = 0.88f),
        start = sc,
        end = pullPt,
        strokeWidth = 4.2f,
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = pColor,
        radius = 8.dp.toPx().coerceAtLeast(6f),
        center = pullPt,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.9f),
        radius = 3.5.dp.toPx().coerceAtLeast(2.5f),
        center = pullPt,
    )

    // Graduated power ring transitioning soft green -> gold -> coral
    val pRad = ((CarromGeometry.STRIKER_RADIUS + 0.015 + power * 0.055) * s).toFloat()
    drawCircle(
        color = pColor.copy(alpha = 0.24f),
        radius = pRad,
        center = sc,
        style = Stroke(width = 6f),
    )
    drawArc(
        color = pColor.copy(alpha = 0.95f),
        startAngle = -90f,
        sweepAngle = (360f * power.toFloat()).coerceIn(18f, 360f),
        useCenter = false,
        topLeft = Offset(sc.x - pRad, sc.y - pRad),
        size = Size(pRad * 2f, pRad * 2f),
        style = Stroke(width = 5f, cap = StrokeCap.Round),
    )

    // Forward aim line (first-collision ghost circle when Move hints is ON; short stub when OFF)
    if (showExtendedGuide && collisionPreview != null) {
        val end = Offset(metrics.toPxX(collisionPreview.impactNormX), metrics.toPxY(collisionPreview.impactNormY))
        drawLine(
            color = BnBackground.copy(alpha = 0.78f),
            start = sc,
            end = end,
            strokeWidth = 4f,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f)),
        )
        val ghostRad = (CarromGeometry.STRIKER_RADIUS * s).toFloat()
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = ghostRad,
            center = end,
        )
        drawCircle(
            color = pColor.copy(alpha = 0.92f),
            radius = ghostRad,
            center = end,
            style = Stroke(width = 2.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))),
        )
        if (collisionPreview.hitCoinNormX != null && collisionPreview.hitCoinNormY != null) {
            val coinCenter = Offset(metrics.toPxX(collisionPreview.hitCoinNormX), metrics.toPxY(collisionPreview.hitCoinNormY))
            val deflectEnd = Offset(
                coinCenter.x + (collisionPreview.deflectDirX * s * 0.14).toFloat(),
                coinCenter.y + (collisionPreview.deflectDirY * s * 0.14).toFloat(),
            )
            drawLine(
                color = BnGold.copy(alpha = 0.85f),
                start = coinCenter,
                end = deflectEnd,
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )
            drawCircle(color = BnGold, radius = 4f, center = deflectEnd)
        }
    } else {
        val guideLen = if (showExtendedGuide) (0.14 + power * 0.30) * s else (0.06 + power * 0.06) * s
        val end = Offset((sc.x + dirX * guideLen).toFloat(), (sc.y + dirY * guideLen).toFloat())
        drawLine(
            color = if (showExtendedGuide) BnBackground.copy(alpha = 0.72f) else pColor.copy(alpha = 0.85f),
            start = sc,
            end = end,
            strokeWidth = if (showExtendedGuide) 4f else 3f,
            cap = StrokeCap.Round,
            pathEffect = if (showExtendedGuide) PathEffect.dashPathEffect(floatArrayOf(12f, 9f)) else null,
        )
        if (showExtendedGuide) {
            drawCircle(color = pColor, radius = 5f, center = end)
        }
    }
}
