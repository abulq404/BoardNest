package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.example.games.shologuti.SholoBoardMetrics
import com.example.games.shologuti.SholoGutiEngine
import com.example.games.shologuti.SholoGutiHitTester
import com.example.games.shologuti.SholoGutiMove
import com.example.games.shologuti.SholoGutiState
import com.example.games.shologuti.SholoHitResult
import com.example.games.shologuti.SholoTopology
import com.example.ui.components.CountdownAvatarRing
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.TurnToastPill
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatShapes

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
    multiplayerOverlayTop: (@Composable () -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
) {
    val state = session.state
    if (state == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onExitZeroMove() }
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
    val activeColor = SeatColors[state.seats[state.currentSeatIndex].colorIndex.mod(SeatColors.size)]
    val minHitRadiusPx = with(density) { 24.dp.toPx() }
    val padHPx = with(density) { 18.dp.toPx() }
    val padVPx = with(density) { 14.dp.toPx() }

    val pulseTransition = rememberInfiniteTransition(label = "sholo_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "sholo_pulse_scale",
    )

    val textMeasurer = rememberTextMeasurer()
    var canvasWidth by remember { mutableIntStateOf(0) }
    var canvasHeight by remember { mutableIntStateOf(0) }
    var previewNodeId by remember { mutableStateOf<Int?>(null) }

    val latestOnNodeTap by rememberUpdatedState(onNodeTap)
    val latestIsAi by rememberUpdatedState(session.isAiThinking)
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (multiplayerOverlayTop != null) {
            Box(modifier = Modifier.widthIn(max = 520.dp)) {
                multiplayerOverlayTop()
            }
        }
        // Top row: compact opponent corner chip + center toast/hint + floating Pause button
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

        Spacer(modifier = Modifier.height(8.dp))

        // Spacious elevated matte dark bezel wrapping the 37-node Sholo Guti board
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF151E28),
            border = BorderStroke(1.5.dp, Color(0xFF2E3E4E)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 520.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged {
                        canvasWidth = it.width
                        canvasHeight = it.height
                    }
                    .pointerInput(minHitRadiusPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (latestIsAi || !latestIsLocalTurn) return@awaitEachGesture
                            val metrics = SholoBoardMetrics.fromCanvas(
                                width = canvasWidth.toFloat(),
                                height = canvasHeight.toFloat(),
                                minHitRadiusPx = minHitRadiusPx,
                                horizontalPaddingDpPx = padHPx,
                                verticalPaddingDpPx = padVPx,
                                rotate180 = latestRotate180,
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
                    horizontalPaddingDpPx = padHPx,
                    verticalPaddingDpPx = padVPx,
                    rotate180 = rotate180,
                )
                drawSholoBoard(
                    metrics = metrics,
                    state = state,
                    selectedNodeId = session.selectedNodeId,
                    selectedMoves = selectedMoves,
                    previewNodeId = previewNodeId,
                    pulseScale = pulse,
                    moveHints = settings.moveHintsEnabled,
                    colorBlindMarks = settings.colorBlindMarksEnabled,
                    textMeasurer = textMeasurer,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Bottom row: compact user corner chip + End chain action (only when mid optional chain)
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
    isActive: Boolean,
    remainingSec: Int,
    totalSec: Int,
    rotated: Boolean,
    showColorBlindMark: Boolean,
    avatarBitmap: Bitmap?,
    profileStyleIndex: Int,
) {
    val seatColor = SeatColors[seat.colorIndex.mod(SeatColors.size)]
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
                seatColor = seatColor,
                isActive = isActive,
                remainingSec = remainingSec,
                totalSec = totalSec,
                avatarBitmap = avatarBitmap,
                styleIndex = profileStyleIndex,
                avatarSize = 28.dp,
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isActive) BnSurfaceElevated else BnSurface,
                border = BorderStroke(1.dp, if (isActive) seatColor.copy(alpha = 0.7f) else BnBorder),
            ) {
                Text(
                    text = stringResource(R.string.sholo_beads_left, beadsLeft),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = seatColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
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
            modifier = Modifier.widthIn(max = 88.dp),
        )
    }
}

private fun DrawScope.drawSholoBoard(
    metrics: SholoBoardMetrics,
    state: SholoGutiState,
    selectedNodeId: Int?,
    selectedMoves: List<SholoGutiMove>,
    previewNodeId: Int?,
    pulseScale: Float,
    moveHints: Boolean,
    colorBlindMarks: Boolean,
    textMeasurer: TextMeasurer,
) {
    val lineColor = Color(0xFF4D6073)
    val lineHighlight = Color(0xFF6B8096).copy(alpha = 0.25f)
    val nodeDotColor = Color(0xFF334455)
    val activeColor = SeatColors[state.seats[state.currentSeatIndex].colorIndex.mod(SeatColors.size)]

    // Engraved board graph edges
    SholoTopology.edges.forEach { (a, b) ->
        val (ax, ay) = metrics.nodeCenter(a)
        val (bx, by) = metrics.nodeCenter(b)
        drawLine(
            color = lineHighlight,
            start = Offset(ax, ay + 1.2f),
            end = Offset(bx, by + 1.2f),
            strokeWidth = 3.2f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = lineColor,
            start = Offset(ax, ay),
            end = Offset(bx, by),
            strokeWidth = 3.0f,
            cap = StrokeCap.Round,
        )
    }

    // Subtle last-move trail strictly in the seat color that just moved
    if (state.lastFrom != null && state.lastTo != null) {
        val lastOwner = state.board.getOrNull(state.lastTo)?.takeIf { it >= 0 }
        val trailColor = lastOwner?.let { SeatColors[state.seats[it].colorIndex.mod(SeatColors.size)] } ?: activeColor
        val (fx, fy) = metrics.nodeCenter(state.lastFrom)
        val (tx, ty) = metrics.nodeCenter(state.lastTo)
        drawLine(
            color = trailColor.copy(alpha = 0.38f),
            start = Offset(fx, fy),
            end = Offset(tx, ty),
            strokeWidth = 8f,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = trailColor.copy(alpha = 0.25f),
            radius = metrics.beadRadius * 1.38f,
            center = Offset(tx, ty),
        )
    }

    // Empty intersection dimples
    SholoTopology.nodes.forEach { node ->
        if (state.board[node.id] == -1) {
            val (nx, ny) = metrics.nodeCenter(node.id)
            drawCircle(color = nodeDotColor, radius = metrics.beadRadius * 0.26f, center = Offset(nx, ny))
        }
    }

    // Legal destination highlights strictly in active player's color
    if (moveHints && selectedMoves.isNotEmpty()) {
        selectedMoves.forEach { move ->
            when (move) {
                is SholoGutiMove.Step -> {
                    val (tx, ty) = metrics.nodeCenter(move.to)
                    val isPreview = previewNodeId == move.to
                    drawCircle(
                        color = activeColor.copy(alpha = if (isPreview) 0.48f else 0.22f),
                        radius = metrics.beadRadius * (if (isPreview) 0.92f else 0.66f),
                        center = Offset(tx, ty),
                    )
                    drawCircle(
                        color = activeColor,
                        radius = metrics.beadRadius * 0.60f,
                        center = Offset(tx, ty),
                        style = Stroke(width = 2.6f),
                    )
                }
                is SholoGutiMove.Capture -> {
                    val (ox, oy) = metrics.nodeCenter(move.over)
                    drawCircle(
                        color = activeColor.copy(alpha = 0.72f),
                        radius = metrics.beadRadius * 1.24f,
                        center = Offset(ox, oy),
                        style = Stroke(width = 2.6f),
                    )
                    val (tx, ty) = metrics.nodeCenter(move.to)
                    val isPreview = previewNodeId == move.to
                    drawCircle(
                        color = activeColor.copy(alpha = if (isPreview) 0.56f else 0.30f),
                        radius = metrics.beadRadius * (if (isPreview) 1.05f else 0.85f * pulseScale),
                        center = Offset(tx, ty),
                    )
                    drawCircle(
                        color = activeColor,
                        radius = metrics.beadRadius * 0.78f,
                        center = Offset(tx, ty),
                        style = Stroke(width = 3.2f),
                    )
                }
                SholoGutiMove.EndChain -> Unit
            }
        }
    }

    // Radial-lit glossy beads with contact shadows
    SholoTopology.nodes.forEach { node ->
        val occ = state.board[node.id]
        if (occ < 0) return@forEach
        val seat = state.seats.getOrNull(occ) ?: return@forEach
        val beadColor = SeatColors[seat.colorIndex.mod(SeatColors.size)]
        val (nx, ny) = metrics.nodeCenter(node.id)
        val center = Offset(nx, ny)
        val r = metrics.beadRadius
        val isSelected = selectedNodeId == node.id
        val isPreview = previewNodeId == node.id

        if (isSelected || isPreview) {
            drawCircle(
                color = beadColor.copy(alpha = 0.32f),
                radius = r * (if (isSelected) 1.44f * pulseScale else 1.28f),
                center = center,
            )
            drawCircle(
                color = beadColor,
                radius = r * 1.28f,
                center = center,
                style = Stroke(width = 3.0f),
            )
        }

        // Ground contact shadow
        drawOval(
            color = Color.Black.copy(alpha = 0.48f),
            topLeft = Offset(center.x - r * 0.92f, center.y - r * 0.40f + 3.5f),
            size = Size(r * 1.84f, r * 1.5f),
        )
        // Dark rim
        drawCircle(color = Color(0xFF0E151C), radius = r + 2.2f, center = center)
        // Radial-lit glossy bead sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    blendBead(Color.White, beadColor, 0.36f),
                    beadColor,
                    blendBead(Color.Black, beadColor, 0.30f),
                ),
                center = Offset(center.x - r * 0.28f, center.y - r * 0.30f),
                radius = r * 1.38f,
            ),
            radius = r,
            center = center,
        )
        // Specular glint
        drawCircle(
            color = Color.White.copy(alpha = 0.34f),
            radius = r * 0.24f,
            center = Offset(center.x - r * 0.30f, center.y - r * 0.30f),
        )

        if (colorBlindMarks) {
            val shape = SeatShapes[seat.colorIndex.mod(SeatShapes.size)]
            val layout = textMeasurer.measure(
                text = shape,
                style = TextStyle(color = BnBackground, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
            )
        }
    }
}

private fun blendBead(fg: Color, bg: Color, alpha: Float): Color {
    val inv = 1f - alpha
    return Color(
        red = fg.red * alpha + bg.red * inv,
        green = fg.green * alpha + bg.green * inv,
        blue = fg.blue * alpha + bg.blue * inv,
        alpha = 1f,
    )
}
