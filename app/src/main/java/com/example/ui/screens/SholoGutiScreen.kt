package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.app.session.SholoSessionUiState
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.SeatKind
import com.example.data.AppSettings
import com.example.data.PlayerProfile
import com.example.games.shologuti.CaptureTrail
import com.example.games.shologuti.SholoBoardMetrics
import com.example.games.shologuti.SholoGutiEngine
import com.example.games.shologuti.SholoGutiHitTester
import com.example.games.shologuti.SholoGutiMove
import com.example.games.shologuti.SholoGutiState
import com.example.games.shologuti.SholoHitResult
import com.example.games.shologuti.SholoTopology
import com.example.multiplayer.session.ConnectionStatus
import com.example.ui.components.CountdownAvatarRing
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.TurnToastPill
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Warm oak/teak Sholo Guti board palette
private val WoodLight = Color(0xFFCE9E68)
private val WoodMid = Color(0xFFC5935B)
private val WoodDark = Color(0xFFBF8B54)
private val WoodRim = Color(0xFF3E2B19)
private val LineCream = Color(0xFFF6F3EC)
private val IvoryLight = Color(0xFFFAF7F0)
private val IvoryMid = Color(0xFFE6DFD0)
private val IvoryDark = Color(0xFFC2B7A3)
private val ObsidianLight = Color(0xFF424A54)
private val ObsidianMid = Color(0xFF20252C)
private val ObsidianDark = Color(0xFF0D1014)
private val TrailLuminous = Color(0xFF1F9E68)
private val TrailCaptureCross = Color(0xFFD63E34)
private val CenterIndicatorEmerald = Color(0xFF2AB87A)

@Composable
fun SholoGutiScreen(
    session: SholoSessionUiState,
    engine: SholoGutiEngine,
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onNodeTap: (Int) -> Boolean,
    onEndChain: () -> Unit,
    onPause: () -> Unit,
    onExitZeroMove: () -> Unit,
    localSeatIndex: Int = 0,
    isMultiplayer: Boolean = false,
    connectionStatus: ConnectionStatus? = null,
    multiplayerOverlayTop: (@Composable () -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
) {
    val state = session.state
    if (state == null) {
        LaunchedEffect(Unit) { onExitZeroMove() }
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    BackHandler {
        if (session.movesMade == 0) onExitZeroMove() else onPause()
    }

    val rotate180 = localSeatIndex == 1
    val bottomSeatIdx = if (rotate180) 1 else 0
    val topSeatIdx = if (rotate180) 0 else 1
    val isFaceToFace = !isMultiplayer && settings.faceToFaceEnabled && session.mode == MatchMode.PASS_AND_PLAY
    val isLocalTurn = !isMultiplayer || state.currentSeatIndex == localSeatIndex
    val bottomSeat = state.seats[bottomSeatIdx]
    val topSeat = state.seats[topSeatIdx]
    val activeColor = if (state.currentSeatIndex == bottomSeatIdx) BnGold else IvoryMid
    val minHitRadiusPx = with(density) { 24.dp.toPx() }
    val maxBeadRadiusPx = with(density) { 28.dp.toPx() }
    val jumpLiftMaxPx = with(density) { 10.dp.toPx() }

    val pulseTransition = rememberInfiniteTransition(label = "sholo_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "sholo_pulse_scale",
    )

    val textMeasurer = rememberTextMeasurer()
    var canvasWidth by remember { mutableIntStateOf(0) }
    var canvasHeight by remember { mutableIntStateOf(0) }
    var previewNodeId by remember { mutableStateOf<Int?>(null) }

    // Animate latest capture segment hop (parabolic lift + progressive luminous trail)
    val trail = state.lastCaptureTrail
    val trailKey = "${trail?.originNode}_${trail?.segments?.size}_${trail?.moverSeatIndex}"
    val jumpAnim = remember(trailKey) { Animatable(1f) }
    LaunchedEffect(trailKey) {
        if (trail != null && trail.segments.isNotEmpty()) {
            jumpAnim.snapTo(0f)
            jumpAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            )
        }
    }

    val latestOnNodeTap by rememberUpdatedState(onNodeTap)
    val latestIsAi by rememberUpdatedState(session.isAiThinking || session.isAnimatingJump)
    val latestIsLocalTurn by rememberUpdatedState(isLocalTurn)
    val latestRotate180 by rememberUpdatedState(rotate180)

    val selectedMoves = remember(state, session.selectedNodeId) {
        val sel = session.selectedNodeId
        if (sel != null) engine.legalMovesFromNode(state, sel) else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (multiplayerOverlayTop != null) {
            Box(modifier = Modifier.widthIn(max = 520.dp)) {
                multiplayerOverlayTop()
            }
        }

        // Dark navy header with opponent pod + status + Settings gear + Pause
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SholoCornerChip(
                seat = topSeat,
                beadsLeft = state.beadsRemaining(topSeatIdx),
                isBottomBead = false,
                isActive = state.currentSeatIndex == topSeatIdx,
                remainingSec = if (state.currentSeatIndex == topSeatIdx) session.turnTimeRemainingSec else 0,
                totalSec = if (state.currentSeatIndex == topSeatIdx) session.turnTimeTotalSec else 0,
                rotated = isFaceToFace,
                showColorBlindMark = settings.colorBlindMarksEnabled,
                avatarBitmap = if (topSeat.seatIndex == 0 && topSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                profileStyleIndex = if (topSeat.seatIndex == 0) profile.avatarStyleIndex else topSeat.colorIndex,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    session.toastMessageKey != null -> {
                        TurnToastPill(
                            toastMessageKey = session.toastMessageKey,
                            accentColor = activeColor,
                        )
                    }
                    session.canEndChain -> {
                        Text(
                            text = stringResource(R.string.sholo_chain_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = activeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    session.isAiThinking -> {
                        Text(
                            text = stringResource(R.string.thinking),
                            style = MaterialTheme.typography.labelSmall,
                            color = activeColor,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isMultiplayer && connectionStatus != null) {
                    ConnectionStatusDot(status = connectionStatus)
                }
                SettingsGearButton(
                    onClick = onOpenSettings,
                    visualSize = 40.dp,
                    iconSize = 19.dp,
                    tag = "sholo_settings_icon_button",
                )
                IconButton(
                    onClick = onPause,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(BnSurface)
                        .border(1.dp, BnBorder, CircleShape)
                        .testTag("sholo_pause_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = stringResource(R.string.pause),
                        tint = BnTextPrimary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tightly fitted warm oak/teak wood-grain board card framed cleanly inside dark navy screen margins
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            contentAlignment = Alignment.Center,
        ) {
            val fitMetrics = SholoBoardMetrics.fromCanvas(
                width = constraints.maxWidth.toFloat(),
                height = constraints.maxHeight.toFloat(),
                minHitRadiusPx = minHitRadiusPx,
                rotate180 = rotate180,
                maxBeadRadiusPx = maxBeadRadiusPx,
            )
            val boardWidthDp = with(density) { fitMetrics.boardVisualWidth.toDp() }
            val boardHeightDp = with(density) { fitMetrics.boardVisualHeight.toDp() }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = WoodMid,
                border = BorderStroke(1.5.dp, WoodRim),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(width = boardWidthDp, height = boardHeightDp)
                    .testTag("sholo_board_card"),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("sholo_board_canvas")
                        .onSizeChanged {
                            canvasWidth = it.width
                            canvasHeight = it.height
                        }
                        .pointerInput(minHitRadiusPx, maxBeadRadiusPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (latestIsAi || !latestIsLocalTurn) return@awaitEachGesture
                                val metrics = SholoBoardMetrics.fromCanvas(
                                    width = canvasWidth.toFloat(),
                                    height = canvasHeight.toFloat(),
                                    minHitRadiusPx = minHitRadiusPx,
                                    rotate180 = latestRotate180,
                                    maxBeadRadiusPx = maxBeadRadiusPx,
                                )
                                val primaryId = down.id
                                val hit = SholoGutiHitTester.hitTestNode(down.position.x, down.position.y, metrics)
                                if (hit is SholoHitResult.Node) {
                                    previewNodeId = hit.nodeId
                                    down.consume()
                                    var candidate: Int? = hit.nodeId
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == primaryId } ?: break
                                        if (!change.pressed) {
                                            if (candidate != null) {
                                                latestOnNodeTap(candidate)
                                            }
                                            previewNodeId = null
                                            break
                                        }
                                        val reHit = SholoGutiHitTester.hitTestNode(change.position.x, change.position.y, metrics)
                                        candidate = if (reHit is SholoHitResult.Node && reHit.nodeId == hit.nodeId) hit.nodeId else null
                                        previewNodeId = candidate
                                    }
                                }
                            }
                        },
                ) {
                    val metrics = SholoBoardMetrics.fromCanvas(
                        width = size.width,
                        height = size.height,
                        minHitRadiusPx = minHitRadiusPx,
                        rotate180 = rotate180,
                        maxBeadRadiusPx = maxBeadRadiusPx,
                    )
                    drawLightWoodSholoBoard(
                        metrics = metrics,
                        state = state,
                        bottomSeatIdx = bottomSeatIdx,
                        selectedNodeId = session.selectedNodeId,
                        selectedMoves = selectedMoves,
                        previewNodeId = previewNodeId,
                        pulseScale = pulse,
                        moveHints = settings.moveHintsEnabled,
                        colorBlindMarks = settings.colorBlindMarksEnabled,
                        textMeasurer = textMeasurer,
                        captureTrail = trail,
                        latestJumpProgress = jumpAnim.value,
                        jumpLiftMaxPx = jumpLiftMaxPx,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom row: local user chip + End chain button (when mid optional capture chain)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SholoCornerChip(
                seat = bottomSeat,
                beadsLeft = state.beadsRemaining(bottomSeatIdx),
                isBottomBead = true,
                isActive = state.currentSeatIndex == bottomSeatIdx,
                remainingSec = if (state.currentSeatIndex == bottomSeatIdx) session.turnTimeRemainingSec else 0,
                totalSec = if (state.currentSeatIndex == bottomSeatIdx) session.turnTimeTotalSec else 0,
                rotated = false,
                showColorBlindMark = settings.colorBlindMarksEnabled,
                avatarBitmap = if (bottomSeat.seatIndex == 0 && bottomSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                profileStyleIndex = if (bottomSeat.seatIndex == 0) profile.avatarStyleIndex else bottomSeat.colorIndex,
            )

            if (session.canEndChain) {
                GoldPrimaryButton(
                    label = stringResource(R.string.sholo_end_chain),
                    onClick = onEndChain,
                    modifier = Modifier
                        .widthIn(min = 140.dp, max = 200.dp)
                        .testTag("sholo_end_chain_button"),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun SholoCornerChip(
    seat: PlayerSeat,
    beadsLeft: Int,
    isBottomBead: Boolean,
    isActive: Boolean,
    remainingSec: Int,
    totalSec: Int,
    rotated: Boolean,
    showColorBlindMark: Boolean,
    avatarBitmap: Bitmap?,
    profileStyleIndex: Int,
) {
    val accent = if (isBottomBead) BnGold else IvoryMid
    Column(
        modifier = Modifier
            .graphicsLayer { rotationZ = if (rotated) 180f else 0f }
            .testTag("sholo_seat_pill_${seat.seatIndex}"),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CountdownAvatarRing(
                displayName = seat.name,
                seatColor = accent,
                isActive = isActive,
                remainingSec = remainingSec,
                totalSec = totalSec,
                avatarBitmap = avatarBitmap,
                styleIndex = profileStyleIndex,
                avatarSize = 26.dp,
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isActive) BnSurfaceElevated else BnSurface,
                border = BorderStroke(1.dp, if (isActive) accent.copy(alpha = 0.72f) else BnBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    // Tiny bead swatch dot matching board obsidian vs pearl ivory
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isBottomBead) ObsidianMid else IvoryLight)
                            .border(1.dp, if (isBottomBead) Color(0xFF8C97A4) else Color(0xFF5D5346), CircleShape)
                            .padding(5.dp),
                    )
                    Text(
                        text = stringResource(R.string.sholo_beads_left, beadsLeft),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = accent,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        val mark = if (showColorBlindMark) (if (isBottomBead) "● " else "◆ ") else ""
        Text(
            text = "$mark${seat.name}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (isActive) BnTextPrimary else BnTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 104.dp),
        )
    }
}

private fun DrawScope.drawLightWoodSholoBoard(
    metrics: SholoBoardMetrics,
    state: SholoGutiState,
    bottomSeatIdx: Int,
    selectedNodeId: Int?,
    selectedMoves: List<SholoGutiMove>,
    previewNodeId: Int?,
    pulseScale: Float,
    moveHints: Boolean,
    colorBlindMarks: Boolean,
    textMeasurer: TextMeasurer,
    captureTrail: CaptureTrail?,
    latestJumpProgress: Float,
    jumpLiftMaxPx: Float,
) {
    // 1. Warm oak/teak gradient + subtle low-alpha procedural Bezier wood-grain lines
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(WoodLight, WoodMid, WoodDark),
        ),
        size = size,
    )
    val grainColor = Color(0xFF6B421E).copy(alpha = 0.085f)
    val grainHighlight = Color(0xFFFFE6C2).copy(alpha = 0.06f)
    val waveCount = 18
    for (i in 0 until waveCount) {
        val xBase = (size.width / waveCount) * i + (i % 3) * 4f
        val p = Path().apply {
            moveTo(xBase, 0f)
            val sway1 = sin(i * 1.3f) * 14f
            val sway2 = cos(i * 0.9f) * 16f
            cubicTo(
                xBase + sway1,
                size.height * 0.33f,
                xBase - sway2,
                size.height * 0.66f,
                xBase + sway1 * 0.6f,
                size.height,
            )
        }
        drawPath(
            path = p,
            color = if (i % 2 == 0) grainColor else grainHighlight,
            style = Stroke(width = 1.6.dp.toPx()),
        )
    }

    // Layered beveled oak frame edge + faint inner cream highlight
    val insetOuter = 2.dp.toPx()
    drawRect(
        color = Color(0xFF2D1E10).copy(alpha = 0.50f),
        topLeft = Offset(insetOuter, insetOuter),
        size = Size(size.width - insetOuter * 2f, size.height - insetOuter * 2f),
        style = Stroke(width = 3.dp.toPx()),
    )
    val insetInner = 5.5.dp.toPx()
    drawRect(
        color = Color(0xFFFFE6C2).copy(alpha = 0.22f),
        topLeft = Offset(insetInner, insetInner),
        size = Size(size.width - insetInner * 2f, size.height - insetInner * 2f),
        style = Stroke(width = 1.dp.toPx()),
    )

    // 2. Razor-sharp cream-white topology lines (#F6F3EC, 3.dp) w/ subtle drop shadow
    val lineStroke = 3.dp.toPx()
    val shadowOffset = 1.3.dp.toPx()
    SholoTopology.edges.forEach { (a, b) ->
        val (ax, ay) = metrics.nodeCenter(a)
        val (bx, by) = metrics.nodeCenter(b)
        drawLine(
            color = Color.Black.copy(alpha = 0.22f),
            start = Offset(ax, ay + shadowOffset),
            end = Offset(bx, by + shadowOffset),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = LineCream,
            start = Offset(ax, ay),
            end = Offset(bx, by),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round,
        )
    }

    // 3. Match-start subtle emerald/white empty-node ring indicator at center (4,2)
    val centerId = SholoTopology.nodeIdAt(4, 2)
    if (centerId != null && state.board[centerId] == -1) {
        val (cx, cy) = metrics.nodeCenter(centerId)
        val isEarly = state.history.isEmpty()
        drawCircle(
            color = if (isEarly) CenterIndicatorEmerald.copy(alpha = 0.28f * pulseScale) else Color.White.copy(alpha = 0.14f),
            radius = metrics.beadRadius * (if (isEarly) 1.02f else 0.56f),
            center = Offset(cx, cy),
        )
        drawCircle(
            color = if (isEarly) CenterIndicatorEmerald else LineCream.copy(alpha = 0.85f),
            radius = metrics.beadRadius * (if (isEarly) 0.72f else 0.36f),
            center = Offset(cx, cy),
            style = Stroke(width = if (isEarly) 2.6.dp.toPx() else 2.dp.toPx()),
        )
    }

    // Subtle node anchor dots for other empty points
    SholoTopology.nodes.forEach { node ->
        if (node.id != centerId && state.board[node.id] == -1) {
            val (nx, ny) = metrics.nodeCenter(node.id)
            drawCircle(
                color = Color(0xFF4A2E14).copy(alpha = 0.36f),
                radius = metrics.beadRadius * 0.20f,
                center = Offset(nx, ny),
            )
            drawCircle(
                color = LineCream,
                radius = metrics.beadRadius * 0.12f,
                center = Offset(nx, ny),
            )
        }
    }

    // 4. Persistent luminous animated capture trail pattern overlay
    val isMoverCurrent = captureTrail != null && captureTrail.moverSeatIndex == state.currentSeatIndex
    val trailAlpha = when {
        captureTrail == null -> 0f
        isMoverCurrent || state.activeChainNodeId != null -> 0.86f
        else -> 0.52f
    }
    if (captureTrail != null && captureTrail.segments.isNotEmpty()) {
        drawCaptureTrailOverlay(
            metrics = metrics,
            trail = captureTrail,
            alpha = trailAlpha,
            latestJumpProgress = latestJumpProgress,
            textMeasurer = textMeasurer,
        )
    } else if (state.lastFrom != null && state.lastTo != null) {
        // Gentle non-capture last-step line
        val (fx, fy) = metrics.nodeCenter(state.lastFrom)
        val (tx, ty) = metrics.nodeCenter(state.lastTo)
        drawLine(
            color = TrailLuminous.copy(alpha = 0.42f),
            start = Offset(fx, fy),
            end = Offset(tx, ty),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    // 5. Legal move hints + dotted preview guide lines for next available jump(s) when Move hints is ON
    val activeAccent = if (state.currentSeatIndex == bottomSeatIdx) BnGold else Color.White
    if (moveHints && selectedMoves.isNotEmpty()) {
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()), 0f)
        selectedMoves.forEach { move ->
            when (move) {
                is SholoGutiMove.Step -> {
                    val (tx, ty) = metrics.nodeCenter(move.to)
                    val isPreview = previewNodeId == move.to
                    drawCircle(
                        color = activeAccent.copy(alpha = if (isPreview) 0.55f else 0.28f),
                        radius = metrics.beadRadius * (if (isPreview) 0.90f else 0.64f),
                        center = Offset(tx, ty),
                    )
                    drawCircle(
                        color = activeAccent,
                        radius = metrics.beadRadius * 0.62f,
                        center = Offset(tx, ty),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
                is SholoGutiMove.Capture -> {
                    val (fx, fy) = metrics.nodeCenter(move.from)
                    val (ox, oy) = metrics.nodeCenter(move.over)
                    val (tx, ty) = metrics.nodeCenter(move.to)
                    drawLine(
                        color = Color.White.copy(alpha = 0.78f),
                        start = Offset(fx, fy),
                        end = Offset(tx, ty),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = dashEffect,
                    )
                    drawCircle(
                        color = TrailCaptureCross.copy(alpha = 0.85f),
                        radius = metrics.beadRadius * 1.24f,
                        center = Offset(ox, oy),
                        style = Stroke(width = 2.8.dp.toPx()),
                    )
                    val isPreview = previewNodeId == move.to
                    drawCircle(
                        color = TrailLuminous.copy(alpha = if (isPreview) 0.58f else 0.34f),
                        radius = metrics.beadRadius * (if (isPreview) 1.04f else 0.85f * pulseScale),
                        center = Offset(tx, ty),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = metrics.beadRadius * 0.80f,
                        center = Offset(tx, ty),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
                SholoGutiMove.EndChain -> Unit
            }
        }
    }

    // 6. Glossy 3D bevelled disc beads (Obsidian Black vs Pearl White/Ivory)
    val latestSeg = captureTrail?.segments?.lastOrNull()
    val animatingLandingNode = if (latestSeg != null && latestJumpProgress < 0.999f) latestSeg.to else -1

    SholoTopology.nodes.forEach { node ->
        val occ = state.board[node.id]
        if (occ < 0) return@forEach
        val isBottomPiece = occ == bottomSeatIdx
        val (nx, ny) = metrics.nodeCenter(node.id)
        val r = metrics.beadRadius
        val isSelected = selectedNodeId == node.id
        val isPreview = previewNodeId == node.id

        var center = Offset(nx, ny)
        var liftPx = 0f
        if (node.id == animatingLandingNode && latestSeg != null) {
            val (fx, fy) = metrics.nodeCenter(latestSeg.from)
            center = Offset(fx + (nx - fx) * latestJumpProgress, fy + (ny - fy) * latestJumpProgress)
            liftPx = sin(PI * latestJumpProgress).toFloat() * jumpLiftMaxPx
        }

        drawDiscBead(
            center = center,
            radius = r,
            isObsidian = isBottomPiece,
            isSelected = isSelected,
            isPreview = isPreview,
            pulseScale = pulseScale,
            liftPx = liftPx,
            colorBlindMark = if (colorBlindMarks) (if (isBottomPiece) "●" else "◆") else null,
            textMeasurer = textMeasurer,
        )
    }
}

private fun DrawScope.drawCaptureTrailOverlay(
    metrics: SholoBoardMetrics,
    trail: CaptureTrail,
    alpha: Float,
    latestJumpProgress: Float,
    textMeasurer: TextMeasurer,
) {
    val lineWidth = 4.5.dp.toPx()
    val lastIdx = trail.segments.lastIndex

    // Hollow origin Start ring
    val (origX, origY) = metrics.nodeCenter(trail.originNode)
    drawCircle(
        color = TrailLuminous.copy(alpha = alpha),
        radius = metrics.beadRadius * 0.56f,
        center = Offset(origX, origY),
        style = Stroke(width = 3.dp.toPx()),
    )
    drawCircle(
        color = Color.White.copy(alpha = alpha * 0.88f),
        radius = metrics.beadRadius * 0.34f,
        center = Offset(origX, origY),
        style = Stroke(width = 1.6.dp.toPx()),
    )

    trail.segments.forEachIndexed { idx, seg ->
        val segProgress = if (idx == lastIdx) latestJumpProgress.coerceIn(0f, 1f) else 1f
        val (fx, fy) = metrics.nodeCenter(seg.from)
        val (tx, ty) = metrics.nodeCenter(seg.to)
        val (cx, cy) = metrics.nodeCenter(seg.captured)

        val curX = fx + (tx - fx) * segProgress
        val curY = fy + (ty - fy) * segProgress

        // Luminous rounded path line with subtle white inner highlight
        drawLine(
            color = TrailLuminous.copy(alpha = alpha),
            start = Offset(fx, fy),
            end = Offset(curX, curY),
            strokeWidth = lineWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = alpha * 0.45f),
            start = Offset(fx, fy),
            end = Offset(curX, curY),
            strokeWidth = lineWidth * 0.36f,
            cap = StrokeCap.Round,
        )

        // Directional chevron arrowheads along each segment
        if (segProgress >= 0.42f) {
            val angle = atan2(ty - fy, tx - fx)
            val mid1 = Offset(fx + (tx - fx) * 0.30f, fy + (ty - fy) * 0.30f)
            drawTrailChevron(mid1, angle, 6.5.dp.toPx(), Color.White.copy(alpha = alpha))
        }
        if (segProgress >= 0.82f) {
            val angle = atan2(ty - fy, tx - fx)
            val mid2 = Offset(fx + (tx - fx) * 0.72f, fy + (ty - fy) * 0.72f)
            drawTrailChevron(mid2, angle, 6.5.dp.toPx(), Color.White.copy(alpha = alpha))
        }

        // Fading ghost bead outline + diagonal strike (×) at each captured node
        if (segProgress >= 0.48f) {
            val cr = metrics.beadRadius * 0.68f
            drawCircle(
                color = Color.White.copy(alpha = alpha * 0.40f),
                radius = cr,
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx()),
            )
            val cross = cr * 0.62f
            drawLine(
                color = TrailCaptureCross.copy(alpha = alpha),
                start = Offset(cx - cross, cy - cross),
                end = Offset(cx + cross, cy + cross),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = TrailCaptureCross.copy(alpha = alpha),
                start = Offset(cx + cross, cy - cross),
                end = Offset(cx - cross, cy + cross),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Tiny numbered step dots (1, 2, 3…) for multi-jump chains, clamped cleanly inside board bounds
        if (trail.segments.size >= 2 && segProgress >= 0.90f) {
            val badgeR = (metrics.beadRadius * 0.36f).coerceIn(6.dp.toPx(), 8.5.dp.toPx())
            val edgePad = badgeR + 3.dp.toPx()
            val signX = if (tx + metrics.beadRadius * 1.4f > size.width) -1f else 1f
            val signY = if (ty - metrics.beadRadius * 1.4f < 0f) 1f else -1f
            val badgeCenter = Offset(
                (tx + signX * metrics.beadRadius * 0.62f).coerceIn(edgePad, (size.width - edgePad).coerceAtLeast(edgePad)),
                (ty + signY * metrics.beadRadius * 0.62f).coerceIn(edgePad, (size.height - edgePad).coerceAtLeast(edgePad)),
            )
            drawCircle(
                color = TrailLuminous.copy(alpha = alpha),
                radius = badgeR,
                center = badgeCenter,
            )
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = badgeR,
                center = badgeCenter,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            val num = textMeasurer.measure(
                text = (idx + 1).toString(),
                style = TextStyle(color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold),
            )
            drawText(
                num,
                topLeft = Offset(badgeCenter.x - num.size.width / 2f, badgeCenter.y - num.size.height / 2f),
            )
        }
    }
}

private fun DrawScope.drawTrailChevron(center: Offset, angleRad: Float, sizePx: Float, color: Color) {
    val back = angleRad + PI.toFloat()
    val spread = 0.58f
    val p1 = Offset(center.x + cos(back + spread) * sizePx, center.y + sin(back + spread) * sizePx)
    val p2 = Offset(center.x + cos(back - spread) * sizePx, center.y + sin(back - spread) * sizePx)
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(center.x, center.y)
        lineTo(p2.x, p2.y)
    }
    drawPath(path, color = color, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawDiscBead(
    center: Offset,
    radius: Float,
    isObsidian: Boolean,
    isSelected: Boolean,
    isPreview: Boolean,
    pulseScale: Float,
    liftPx: Float,
    colorBlindMark: String?,
    textMeasurer: TextMeasurer,
) {
    val beadScale = if (isSelected) 1.12f else 1f
    val visualR = radius * beadScale
    val selectLift = if (isSelected) 3.5.dp.toPx() else 0f
    val drawCenter = Offset(center.x, center.y - liftPx - selectLift)

    // Soft ground contact shadow that deepens when selected and shrinks when jumping
    val shadowScale = ((1f - liftPx / 52f) * (if (isSelected) 1.14f else 1f)).coerceIn(0.6f, 1.18f)
    val shadowAlpha = if (isSelected) 0.44f else 0.34f * (1f - liftPx / 52f).coerceIn(0.55f, 1f)
    drawOval(
        color = Color.Black.copy(alpha = shadowAlpha),
        topLeft = Offset(
            center.x - radius * 0.90f * shadowScale,
            center.y - radius * 0.46f + (if (isSelected) 4.5.dp.toPx() else 2.5.dp.toPx()),
        ),
        size = Size(radius * 1.80f * shadowScale, radius * 1.50f * shadowScale),
    )

    if (isSelected || isPreview) {
        val ringCol = if (isObsidian) BnGold else Color.White
        drawCircle(
            color = ringCol.copy(alpha = 0.30f),
            radius = visualR * (if (isSelected) 1.26f * pulseScale else 1.24f),
            center = drawCenter,
        )
        drawCircle(
            color = ringCol,
            radius = visualR * 1.18f,
            center = drawCenter,
            style = Stroke(width = 2.6.dp.toPx()),
        )
    }

    // Outer bevel rim
    val rimColor = if (isObsidian) Color(0xFF0A0D11) else Color(0xFF7D7161)
    drawCircle(color = rimColor, radius = visualR * 1.03f, center = drawCenter)

    // Radial-lit glossy 3D bevelled disc body
    val bodyBrush = if (isObsidian) {
        Brush.radialGradient(
            colors = listOf(ObsidianLight, ObsidianMid, ObsidianDark),
            center = Offset(drawCenter.x - visualR * 0.28f, drawCenter.y - visualR * 0.30f),
            radius = visualR * 1.45f,
        )
    } else {
        Brush.radialGradient(
            colors = listOf(IvoryLight, IvoryMid, IvoryDark),
            center = Offset(drawCenter.x - visualR * 0.28f, drawCenter.y - visualR * 0.30f),
            radius = visualR * 1.45f,
        )
    }
    drawCircle(brush = bodyBrush, radius = visualR, center = drawCenter)

    // Concentric metallic inner groove ring
    drawCircle(
        color = if (isObsidian) Color.White.copy(alpha = 0.28f) else Color(0xFF5A4E40).copy(alpha = 0.35f),
        radius = radius * 0.78f,
        center = drawCenter,
        style = Stroke(width = (radius * 0.08f).coerceAtLeast(1.2f)),
    )

    // Original symmetrical diamond-compass / lotus emblem (zero fleur-de-lis copy)
    val emblemColor = if (isObsidian) Color.White.copy(alpha = 0.90f) else Color(0xFF2B313A).copy(alpha = 0.88f)
    val er = radius * 0.44f
    val diamond = Path().apply {
        moveTo(drawCenter.x, drawCenter.y - er)
        lineTo(drawCenter.x + er * 0.62f, drawCenter.y)
        lineTo(drawCenter.x, drawCenter.y + er)
        lineTo(drawCenter.x - er * 0.62f, drawCenter.y)
        close()
    }
    val crossDiamond = Path().apply {
        moveTo(drawCenter.x - er, drawCenter.y)
        lineTo(drawCenter.x, drawCenter.y - er * 0.62f)
        lineTo(drawCenter.x + er, drawCenter.y)
        lineTo(drawCenter.x, drawCenter.y + er * 0.62f)
        close()
    }
    drawPath(diamond, color = emblemColor)
    drawPath(crossDiamond, color = emblemColor)
    drawCircle(
        color = if (isObsidian) ObsidianMid else IvoryLight,
        radius = radius * 0.14f,
        center = drawCenter,
    )

    // Crisp specular glint
    drawCircle(
        color = Color.White.copy(alpha = if (isObsidian) 0.26f else 0.48f),
        radius = radius * 0.22f,
        center = Offset(drawCenter.x - radius * 0.32f, drawCenter.y - radius * 0.32f),
    )

    if (colorBlindMark != null) {
        val markLayout = textMeasurer.measure(
            text = colorBlindMark,
            style = TextStyle(
                color = if (isObsidian) BnGold else Color(0xFF1F2730),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        drawText(
            markLayout,
            topLeft = Offset(drawCenter.x - markLayout.size.width / 2f, drawCenter.y + radius * 0.36f),
        )
    }
}
