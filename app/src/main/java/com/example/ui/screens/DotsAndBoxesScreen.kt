package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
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
import com.example.app.session.DotsSessionUiState
import com.example.core.engine.SeatKind
import com.example.data.AppSettings
import com.example.data.PlayerProfile
import com.example.games.dots.BoardLayoutMetrics
import com.example.games.dots.BoardPoint
import com.example.games.dots.DotsEdgeMove
import com.example.games.dots.DotsHitTester
import com.example.games.dots.DotsState
import com.example.games.dots.EdgeOrientation
import com.example.games.dots.HitTestResult
import com.example.multiplayer.session.ConnectionStatus
import com.example.ui.components.CountdownAvatarRing
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.TurnToastPill
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.DotsNeutralDot
import com.example.ui.theme.DotsNeutralGuide
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatShapes

/**
 * Single source of truth for player colors.
 * Never introduces a stray accent color (like gold in a 2-player match).
 */
private fun seatColorFor(state: DotsState, seatIndex: Int): Color {
    val seat = state.seats.getOrNull(seatIndex)
        ?: error("Invalid seatIndex $seatIndex for active seat count ${state.seats.size}")
    return SeatColors[seat.colorIndex.mod(SeatColors.size)]
}

@Composable
fun DotsAndBoxesScreen(
    session: DotsSessionUiState,
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onEdgeTapped: (DotsEdgeMove) -> Unit,
    onBlockedEdgeTouch: () -> Unit,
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
        androidx.compose.runtime.LaunchedEffect(Unit) { onExitZeroMove() }
        return
    }
    val view = LocalView.current

    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler {
        if (session.movesMade == 0) {
            onExitZeroMove()
        } else {
            onPause()
        }
    }

    var previewEdge by remember { mutableStateOf<DotsEdgeMove?>(null) }
    val activeSeat = state.seats.getOrNull(state.currentSeatIndex)
    val activeColor = activeSeat?.let { seatColorFor(state, it.seatIndex) } ?: DotsNeutralDot
    val isLocalTurn = !isMultiplayer || state.currentSeatIndex == localSeatIndex
    val isHumanTurn = activeSeat?.kind == SeatKind.HUMAN &&
        isLocalTurn &&
        !session.isAiThinking &&
        session.outcome == null
    val textMeasurer = rememberTextMeasurer()
    val reducedMotion = rememberReducedMotion()
    val claimKey = remember(state.lastClaimedBoxes, state.turnNumber) {
        "${state.turnNumber}_${state.lastClaimedBoxes.joinToString(",")}"
    }
    val boxPopAnim = remember(claimKey) { Animatable(if (reducedMotion || state.lastClaimedBoxes.isEmpty()) 1f else 0f) }
    LaunchedEffect(claimKey, reducedMotion) {
        if (!reducedMotion && state.lastClaimedBoxes.isNotEmpty()) {
            boxPopAnim.snapTo(0f)
            boxPopAnim.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
        } else {
            boxPopAnim.snapTo(1f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Minimal header row with floating Pause button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.game_dots_boxes),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isMultiplayer && connectionStatus != null) {
                        ConnectionStatusDot(status = connectionStatus)
                    }
                    SettingsGearButton(
                        onClick = onOpenSettings,
                        visualSize = 40.dp,
                        iconSize = 19.dp,
                        tag = "dots_settings_icon_button",
                    )
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(BnSurface)
                            .border(1.dp, BnBorder, CircleShape)
                            .testTag("pause_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = stringResource(R.string.pause),
                            tint = BnTextPrimary,
                        )
                    }
                }
            }

            if (multiplayerOverlayTop != null) {
                multiplayerOverlayTop()
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Compact single-row corner cluster fitting 2-4 players effortlessly
            CompactDotsPlayerCluster(
                state = state,
                remainingSec = session.turnTimeRemainingSec,
                totalSec = session.turnTimeTotalSec,
                profile = profile,
                avatarBitmap = avatarBitmap,
                showColorBlindMark = settings.colorBlindMarksEnabled,
                localSeatIndex = localSeatIndex,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier.height(30.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    session.toastMessageKey != null -> {
                        TurnToastPill(
                            toastMessageKey = session.toastMessageKey,
                            accentColor = activeColor,
                        )
                    }
                    session.bonusBannerVisible -> {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            Text(
                                text = stringResource(R.string.bonus_turn),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = activeColor,
                            )
                        }
                    }
                    activeSeat != null -> {
                        val label = if (session.isAiThinking) {
                            "${activeSeat.name}: ${stringResource(R.string.thinking)}"
                        } else {
                            stringResource(R.string.turn_label, activeSeat.name)
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = BnTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Spacious elevated matte dark bezel wrapping the Dots & Boxes board
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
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
                            .testTag("dots_board_canvas")
                            .pointerInput(state, isHumanTurn) {
                                if (!isHumanTurn) {
                                    previewEdge = null
                                    return@pointerInput
                                }
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = true,
                                        pass = PointerEventPass.Main,
                                    )
                                    val primaryId = down.id
                                    val metrics = BoardLayoutMetrics.fromCanvas(
                                        width = size.width.toFloat(),
                                        height = size.height.toFloat(),
                                        gridSize = state.size,
                                    )
                                    val startPoint = BoardPoint(down.position.x, down.position.y)
                                    var activePreview: DotsEdgeMove? = null
                                    var blockedTickSent = false

                                    when (val hit = DotsHitTester.hitTest(startPoint, startPoint, metrics, state)) {
                                        is HitTestResult.ValidEdge -> {
                                            activePreview = hit.edge
                                            previewEdge = hit.edge
                                        }
                                        is HitTestResult.BlockedClaimedEdge -> {
                                            activePreview = null
                                            previewEdge = null
                                            blockedTickSent = true
                                            onBlockedEdgeTouch()
                                        }
                                        HitTestResult.None -> {
                                            activePreview = null
                                            previewEdge = null
                                        }
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val primaryChange = event.changes.firstOrNull { it.id == primaryId }
                                        if (primaryChange == null) {
                                            previewEdge = null
                                            break
                                        }

                                        val currentPoint = BoardPoint(primaryChange.position.x, primaryChange.position.y)
                                        val isCancelled = primaryChange.isConsumed && !primaryChange.pressed
                                        if (!primaryChange.pressed) {
                                            val previewAtLift = activePreview
                                            previewEdge = null
                                            if (!isCancelled && previewAtLift != null) {
                                                val releaseHit = DotsHitTester.hitTest(
                                                    startPoint = startPoint,
                                                    currentPoint = currentPoint,
                                                    metrics = metrics,
                                                    state = state,
                                                )
                                                if (releaseHit is HitTestResult.ValidEdge && releaseHit.edge == previewAtLift) {
                                                    onEdgeTapped(previewAtLift)
                                                }
                                            }
                                            break
                                        }

                                        primaryChange.consume()
                                        when (val moveHit = DotsHitTester.hitTest(startPoint, currentPoint, metrics, state)) {
                                            is HitTestResult.ValidEdge -> {
                                                activePreview = moveHit.edge
                                                previewEdge = moveHit.edge
                                            }
                                            is HitTestResult.BlockedClaimedEdge -> {
                                                activePreview = null
                                                previewEdge = null
                                                if (!blockedTickSent) {
                                                    blockedTickSent = true
                                                    onBlockedEdgeTouch()
                                                }
                                            }
                                            HitTestResult.None -> {
                                                activePreview = null
                                                previewEdge = null
                                            }
                                        }
                                    }
                                }
                            },
                    ) {
                        val metrics = BoardLayoutMetrics.fromCanvas(
                            width = size.width,
                            height = size.height,
                            gridSize = state.size,
                        )
                        drawDotsBoard(
                            state = state,
                            metrics = metrics,
                            previewEdge = previewEdge,
                            activeColor = activeColor,
                            showHints = settings.moveHintsEnabled && isHumanTurn,
                            showColorBlindMark = settings.colorBlindMarksEnabled,
                            textMeasurer = textMeasurer,
                            boxClaimProgress = boxPopAnim.value,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.tap_edge_hint),
                style = MaterialTheme.typography.bodySmall,
                color = BnTextSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun CompactDotsPlayerCluster(
    state: DotsState,
    remainingSec: Int,
    totalSec: Int,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    showColorBlindMark: Boolean,
    localSeatIndex: Int = 0,
) {
    val orderedSeats = remember(state.seats, localSeatIndex) {
        if (state.seats.isEmpty()) emptyList()
        else {
            val safeLocal = localSeatIndex.coerceIn(0, state.seats.lastIndex)
            List(state.seats.size) { visual ->
                state.seats[(visual + safeLocal) % state.seats.size]
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
    ) {
        orderedSeats.forEach { seat ->
            val isCurrent = seat.seatIndex == state.currentSeatIndex
            val color = seatColorFor(state, seat.seatIndex)
            val score = state.scores.getOrElse(seat.seatIndex) { 0 }
            val isPrimaryProfileSeat = seat.seatIndex == localSeatIndex && seat.kind == SeatKind.HUMAN

            Column(
                modifier = Modifier
                    .weight(1f)
                    .testTag("score_pill_${seat.seatIndex}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CountdownAvatarRing(
                        displayName = seat.name,
                        seatColor = color,
                        isActive = isCurrent,
                        remainingSec = if (isCurrent) remainingSec else 0,
                        totalSec = if (isCurrent) totalSec else 0,
                        avatarBitmap = if (isPrimaryProfileSeat) avatarBitmap else null,
                        styleIndex = if (isPrimaryProfileSeat) profile.avatarStyleIndex else seat.colorIndex,
                        avatarSize = 26.dp,
                    )
                    Text(
                        text = score.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (isCurrent) color else BnTextPrimary,
                    )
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
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (isCurrent) BnTextPrimary else BnTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 76.dp),
                )
            }
        }
    }
}

private fun DrawScope.drawDotsBoard(
    state: DotsState,
    metrics: BoardLayoutMetrics,
    previewEdge: DotsEdgeMove?,
    activeColor: Color,
    showHints: Boolean,
    showColorBlindMark: Boolean,
    textMeasurer: TextMeasurer,
    boxClaimProgress: Float,
) {
    val cell = metrics.cellSpacing
    val lineStroke = (cell * 0.12f).coerceIn(7f, 15f)
    val guideStroke = (cell * 0.045f).coerceIn(2f, 5f)
    val dotRadius = (cell * 0.105f).coerceIn(6f, 12f)
    val inset = lineStroke * 0.42f

    // 1. Claimed boxes (strict owner color at 22% alpha + pop animation 0.82 -> 1.04 -> 1.0)
    val popScale = when {
        boxClaimProgress >= 0.5f -> 1f + (1f - (boxClaimProgress - 0.5f) / 0.5f) * 0.04f
        else -> 0.82f + (boxClaimProgress / 0.5f) * 0.22f
    }
    for (br in 0 until state.size) {
        for (bc in 0 until state.size) {
            val topLeft = metrics.dotPoint(br, bc)
            val owner = state.boxOwners[state.boxIndex(br, bc)]
            if (owner >= 0) {
                val seat = state.seats[owner]
                val color = seatColorFor(state, owner)
                val isRecent = state.boxIndex(br, bc) in state.lastClaimedBoxes
                val scale = if (isRecent && boxClaimProgress < 0.999f) popScale else 1f
                val boxSize = cell - inset * 2f
                val scaledSize = boxSize * scale
                val offsetDelta = (boxSize - scaledSize) / 2f
                drawRoundRect(
                    color = color.copy(alpha = if (isRecent) 0.34f else 0.22f),
                    topLeft = Offset(topLeft.x + inset + offsetDelta, topLeft.y + inset + offsetDelta),
                    size = Size(scaledSize, scaledSize),
                    cornerRadius = CornerRadius(cell * 0.10f, cell * 0.10f),
                )
                val mark = if (showColorBlindMark) {
                    SeatShapes[seat.colorIndex.mod(SeatShapes.size)]
                } else {
                    seat.name.firstOrNull()?.uppercaseChar()?.toString() ?: ""
                }
                if (mark.isNotEmpty()) {
                    val textLayout = textMeasurer.measure(
                        text = mark,
                        style = TextStyle(
                            color = color,
                            fontSize = (cell * 0.30f).toSp(),
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    drawText(
                        textLayoutResult = textLayout,
                        topLeft = Offset(
                            topLeft.x + (cell - textLayout.size.width) / 2f,
                            topLeft.y + (cell - textLayout.size.height) / 2f,
                        ),
                    )
                }
            } else if (showHints && state.boxSidesClaimed(br, bc) == 3) {
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.08f),
                    topLeft = Offset(topLeft.x + inset, topLeft.y + inset),
                    size = Size(cell - inset * 2f, cell - inset * 2f),
                    cornerRadius = CornerRadius(cell * 0.10f, cell * 0.10f),
                )
            }
        }
    }

    // 2. Neutral unclaimed faint guide lines
    for (r in 0..state.size) {
        for (c in 0 until state.size) {
            if (state.horizontalOwners[state.hIndex(r, c)] < 0) {
                val (a, b) = metrics.edgeEndpoints(DotsEdgeMove(EdgeOrientation.HORIZONTAL, r, c))
                drawLine(
                    color = DotsNeutralGuide,
                    start = Offset(a.x, a.y),
                    end = Offset(b.x, b.y),
                    strokeWidth = guideStroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
    for (r in 0 until state.size) {
        for (c in 0..state.size) {
            if (state.verticalOwners[state.vIndex(r, c)] < 0) {
                val (a, b) = metrics.edgeEndpoints(DotsEdgeMove(EdgeOrientation.VERTICAL, r, c))
                drawLine(
                    color = DotsNeutralGuide,
                    start = Offset(a.x, a.y),
                    end = Offset(b.x, b.y),
                    strokeWidth = guideStroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }

    // 3. Preview line strictly in active player's color at 45% alpha
    if (previewEdge != null) {
        val (a, b) = metrics.edgeEndpoints(previewEdge)
        drawLine(
            color = activeColor.copy(alpha = 0.45f),
            start = Offset(a.x, a.y),
            end = Offset(b.x, b.y),
            strokeWidth = lineStroke * 1.15f,
            cap = StrokeCap.Round,
        )
    }

    // 4. Claimed horizontal & vertical edges — STRICT owner color, matte-enamel rounded stroke
    for (r in 0..state.size) {
        for (c in 0 until state.size) {
            val owner = state.horizontalOwners[state.hIndex(r, c)]
            if (owner >= 0) {
                drawClaimedEdge(
                    edge = DotsEdgeMove(EdgeOrientation.HORIZONTAL, r, c),
                    owner = owner,
                    state = state,
                    metrics = metrics,
                    lineStroke = lineStroke,
                )
            }
        }
    }
    for (r in 0 until state.size) {
        for (c in 0..state.size) {
            val owner = state.verticalOwners[state.vIndex(r, c)]
            if (owner >= 0) {
                drawClaimedEdge(
                    edge = DotsEdgeMove(EdgeOrientation.VERTICAL, r, c),
                    owner = owner,
                    state = state,
                    metrics = metrics,
                    lineStroke = lineStroke,
                )
            }
        }
    }

    // 5. Neutral slate dots on top
    for (r in 0..state.size) {
        for (c in 0..state.size) {
            val dot = metrics.dotPoint(r, c)
            drawCircle(
                color = DotsNeutralDot,
                radius = dotRadius,
                center = Offset(dot.x, dot.y),
            )
        }
    }

    // 6. Floating "+1" badge rising & fading strictly in owning seat color
    if (boxClaimProgress < 0.99f && state.lastClaimedBoxes.isNotEmpty()) {
        val floatAlpha = (1f - boxClaimProgress).coerceIn(0f, 1f)
        val risePx = cell * 0.42f * boxClaimProgress
        for (boxIdx in state.lastClaimedBoxes) {
            val br = boxIdx / state.size
            val bc = boxIdx % state.size
            val owner = state.boxOwners.getOrNull(boxIdx) ?: continue
            if (owner < 0) continue
            val ownerColor = seatColorFor(state, owner)
            val topLeft = metrics.dotPoint(br, bc)
            val badgeLayout = textMeasurer.measure(
                text = "+1",
                style = TextStyle(
                    color = ownerColor.copy(alpha = floatAlpha),
                    fontSize = (cell * 0.24f).coerceIn(12f, 22f).toSp(),
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            drawText(
                textLayoutResult = badgeLayout,
                topLeft = Offset(
                    topLeft.x + (cell - badgeLayout.size.width) / 2f,
                    topLeft.y + cell * 0.16f - risePx,
                ),
            )
        }
    }
}

private fun DrawScope.drawClaimedEdge(
    edge: DotsEdgeMove,
    owner: Int,
    state: DotsState,
    metrics: BoardLayoutMetrics,
    lineStroke: Float,
) {
    val isLast = state.lastEdge == edge
    val ownerColor = seatColorFor(state, owner)
    val darkerRim = Color(
        red = (ownerColor.red * 0.58f).coerceIn(0f, 1f),
        green = (ownerColor.green * 0.58f).coerceIn(0f, 1f),
        blue = (ownerColor.blue * 0.58f).coerceIn(0f, 1f),
        alpha = 1f,
    )
    val (a, b) = metrics.edgeEndpoints(edge)
    val baseW = if (isLast) lineStroke * 1.18f else lineStroke
    val isHoriz = edge.orientation == EdgeOrientation.HORIZONTAL
    val sheenOffset = if (isHoriz) Offset(0f, -baseW * 0.22f) else Offset(-baseW * 0.22f, 0f)

    if (isLast) {
        drawLine(
            color = ownerColor.copy(alpha = 0.28f),
            start = Offset(a.x, a.y),
            end = Offset(b.x, b.y),
            strokeWidth = lineStroke * 2.0f,
            cap = StrokeCap.Round,
        )
    }
    // Darker outer matte-enamel border
    drawLine(
        color = darkerRim,
        start = Offset(a.x, a.y),
        end = Offset(b.x, b.y),
        strokeWidth = baseW * 1.24f,
        cap = StrokeCap.Round,
    )
    // Saturated seat color core
    drawLine(
        color = ownerColor,
        start = Offset(a.x, a.y),
        end = Offset(b.x, b.y),
        strokeWidth = baseW * 0.96f,
        cap = StrokeCap.Round,
    )
    // Subtle top/left specular sheen
    drawLine(
        color = Color.White.copy(alpha = 0.22f),
        start = Offset(a.x + sheenOffset.x, a.y + sheenOffset.y),
        end = Offset(b.x + sheenOffset.x, b.y + sheenOffset.y),
        strokeWidth = (baseW * 0.24f).coerceAtLeast(1.5f),
        cap = StrokeCap.Round,
    )
}
