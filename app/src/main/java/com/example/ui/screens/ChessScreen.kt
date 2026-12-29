package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.app.session.ChessSessionUiState
import com.example.core.engine.MatchMode
import com.example.core.engine.SeatKind
import com.example.data.AppSettings
import com.example.data.PlayerProfile
import com.example.games.chess.ChessBoardMetrics
import com.example.games.chess.ChessColor
import com.example.games.chess.ChessEngine
import com.example.games.chess.ChessPieceType
import com.example.games.chess.ChessRulesHelper
import com.example.games.chess.ChessSquares
import com.example.games.chess.ChessState
import com.example.multiplayer.session.ConnectionStatus
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.TurnToastPill
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.ChessDark
import com.example.ui.theme.ChessLight
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatEmerald
import kotlin.math.min

@Composable
fun ChessScreen(
    session: ChessSessionUiState,
    engine: ChessEngine,
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onSquareTap: (Int?) -> Boolean,
    onDragMove: (from: Int, to: Int) -> Boolean,
    onSelectPromotion: (ChessPieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onRespondDraw: (accept: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onPause: () -> Unit,
    onExitZeroMove: () -> Unit,
    localSeatIndex: Int = 0,
    isMultiplayer: Boolean = false,
    connectionStatus: ConnectionStatus? = null,
    selectedSquareOverride: Int? = null,
    pendingPromotionOverride: Pair<Int, Int>? = null,
    multiplayerOverlayTop: (@Composable () -> Unit)? = null,
) {
    val state = session.state ?: return

    BackHandler {
        if (session.movesMade == 0) onExitZeroMove() else onPause()
    }

    val effectiveSelected = selectedSquareOverride ?: session.selectedSquare
    val flipForBlack = localSeatIndex == 1
    val bottomColor = if (flipForBlack) ChessColor.BLACK else ChessColor.WHITE
    val topColor = bottomColor.opposite()
    val shouldRotateTop = !isMultiplayer && session.mode == MatchMode.PASS_AND_PLAY && settings.faceToFaceEnabled

    val currentSeatObj = state.seats.getOrNull(state.currentSeatIndex)
    val isHumanTurn = session.outcome == null &&
        !session.isAiThinking &&
        if (isMultiplayer) state.currentSeatIndex == localSeatIndex
        else currentSeatObj?.kind == SeatKind.HUMAN

    val legalTargets = remember(state, effectiveSelected) {
        if (effectiveSelected != null) {
            engine.legalMovesFrom(state, effectiveSelected).map { it.to }.toSet()
        } else emptySet()
    }

    var dragFromSquare by remember { mutableStateOf<Int?>(null) }
    var dragFingerOffset by remember { mutableStateOf(Offset.Zero) }

    val matBalanceWhite = remember(state.board) { state.materialBalanceForWhite() }
    val bottomAdv = if (bottomColor == ChessColor.WHITE) matBalanceWhite else -matBalanceWhite
    val topAdv = -bottomAdv

    val pendingPromo = pendingPromotionOverride ?: if (session.pendingPromotionFrom != null && session.pendingPromotionTo != null) {
        Pair(session.pendingPromotionFrom, session.pendingPromotionTo)
    } else null

    val checkKingSquare = remember(state.board, state.sideToMove, state.inCheck) {
        if (state.inCheck) ChessRulesHelper.findKing(state.board, state.sideToMove) else -1
    }

    val reducedMotion = rememberReducedMotion()
    val checkPulse = if (checkKingSquare >= 0 && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "chess_check_pulse")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.90f,
            animationSpec = infiniteRepeatable(tween(760), RepeatMode.Reverse),
            label = "check_pulse_alpha",
        ).value
    } else 0.72f

    // Smooth piece glide tracking (last move + castling rook + captured piece shrink-fade)
    var prevBoard by remember { mutableStateOf(state.board) }
    var animCapturedPiece by remember { mutableStateOf<com.example.games.chess.ChessPiece?>(null) }
    var animCapturedSq by remember { mutableStateOf(-1) }
    var animRookFrom by remember { mutableStateOf(-1) }
    var animRookTo by remember { mutableStateOf(-1) }
    val moveKey = "${state.fullMoveNumber}_${state.lastFrom}_${state.lastTo}_${state.sideToMove}"
    val glideAnim = remember(moveKey) { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(moveKey, reducedMotion) {
        val from = state.lastFrom
        val to = state.lastTo
        if (!reducedMotion && from != null && to != null && from != to) {
            val captured = prevBoard.getOrNull(to)
            val movedPiece = state.board.getOrNull(to)
            animCapturedPiece = if (captured != null && captured.color != movedPiece?.color) captured else null
            animCapturedSq = if (animCapturedPiece != null) to else -1
            // Detect castling (King moved 2 files horizontally on same rank)
            if (movedPiece?.type == ChessPieceType.KING &&
                ChessSquares.rank(from) == ChessSquares.rank(to) &&
                kotlin.math.abs(ChessSquares.file(to) - ChessSquares.file(from)) == 2
            ) {
                val r = ChessSquares.rank(from)
                if (ChessSquares.file(to) == 6) {
                    animRookFrom = ChessSquares.index(r, 7)
                    animRookTo = ChessSquares.index(r, 5)
                } else {
                    animRookFrom = ChessSquares.index(r, 0)
                    animRookTo = ChessSquares.index(r, 3)
                }
            } else {
                animRookFrom = -1
                animRookTo = -1
            }
            glideAnim.snapTo(0f)
            glideAnim.animateTo(1f, animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
            animCapturedPiece = null
            animCapturedSq = -1
            animRookFrom = -1
            animRookTo = -1
        } else {
            glideAnim.snapTo(1f)
            animCapturedPiece = null
            animCapturedSq = -1
            animRookFrom = -1
            animRookTo = -1
        }
        prevBoard = state.board
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Slim 48dp top utility bar (cleanly ABOVE top player bar & board)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.game_chess),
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
                tag = "chess_settings_icon_button",
            )
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onPause,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chess_pause_button"),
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

        // Draw offer banner when opponent offers a draw
        val drawOfferer = state.drawOfferedBySeat
        if (drawOfferer != null && (if (isMultiplayer) drawOfferer != localSeatIndex else true)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BnSurface,
                border = BorderStroke(1.dp, BnGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.chess_draw_offered, state.seats.getOrNull(drawOfferer)?.name ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = BnTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRespondDraw(true) }) {
                        Text(stringResource(R.string.chess_accept), color = SeatEmerald)
                    }
                    TextButton(onClick = { onRespondDraw(false) }) {
                        Text(stringResource(R.string.chess_decline), color = SeatCoral)
                    }
                }
            }
        }

        // Opponent sleek single-row player bar directly above rank 8
        ChessPlayerBar(
            seatName = state.seats.getOrNull(topColor.seatIndex)?.name ?: if (topColor == ChessColor.WHITE) "White" else "Black",
            color = topColor,
            isActive = state.sideToMove == topColor && session.outcome == null,
            clockMs = state.clockMsFor(topColor),
            isTimed = state.rules.isTimed,
            capturedPieces = if (topColor == ChessColor.WHITE) state.capturedByWhite else state.capturedByBlack,
            materialAdvantage = topAdv,
            avatarBitmap = if (!isMultiplayer && topColor.seatIndex == 0) avatarBitmap else null,
            avatarStyle = topColor.seatIndex,
            showColorBlindMark = settings.colorBlindMarksEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .rotate(if (shouldRotateTop) 180f else 0f),
        )

        // Check / thinking status pill
        Box(
            modifier = Modifier.height(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            val pill: Pair<String, Color>? = when {
                session.isAiThinking -> stringResource(R.string.thinking) to BnGold
                state.inCheck && session.outcome == null -> stringResource(R.string.chess_check) to SeatCoral
                else -> null
            }
            if (pill != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BnSurface,
                    border = BorderStroke(1.dp, pill.second.copy(alpha = 0.65f)),
                ) {
                    Text(
                        text = pill.first,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = BnTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // Main Chess Board with Single ChessBoardMetrics + Single pointerInput
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val density = LocalDensity.current
            val sidePx = min(constraints.maxWidth, constraints.maxHeight).toFloat()
            val sideDp = with(density) { sidePx.toDp() }

            Canvas(
                modifier = Modifier
                    .size(sideDp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.5.dp, BnBorder, RoundedCornerShape(8.dp))
                    .testTag("chess_board_canvas")
                    .pointerInput(state, effectiveSelected, isHumanTurn, flipForBlack) {
                        if (!isHumanTurn) return@pointerInput
                        val metrics = ChessBoardMetrics(0f, 0f, size.width.toFloat(), flipForBlack)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downSq = metrics.pixelToSquare(down.position.x, down.position.y)
                            val piece = downSq?.let { state.board.getOrNull(it) }
                            val canDrag = piece != null && piece.color == state.sideToMove
                            var dragged = false
                            if (canDrag) {
                                dragFromSquare = downSq
                                dragFingerOffset = down.position
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val moveDist = (change.position - down.position).getDistance()
                                if (canDrag && moveDist > 14f) {
                                    dragged = true
                                    dragFingerOffset = change.position
                                }
                                change.consume()
                                if (!change.pressed) {
                                    val upSq = metrics.pixelToSquare(change.position.x, change.position.y)
                                    dragFromSquare = null
                                    if (dragged && downSq != null && upSq != null && upSq != downSq) {
                                        onDragMove(downSq, upSq)
                                    } else {
                                        onSquareTap(upSq)
                                    }
                                    break
                                }
                            }
                        }
                    },
            ) {
                val metrics = ChessBoardMetrics(0f, 0f, size.width, flipForBlack)
                val sqSize = metrics.squareSize

                // 1. Draw 64 board squares + highlights
                for (sq in 0 until 64) {
                    val (left, top) = metrics.squareTopLeft(sq)
                    val isDark = ChessSquares.isDarkSquare(sq)
                    drawRect(
                        color = if (isDark) ChessDark else ChessLight,
                        topLeft = Offset(left, top),
                        size = Size(sqSize, sqSize),
                    )
                    if (sq == state.lastFrom || sq == state.lastTo) {
                        drawRect(
                            color = BnGold.copy(alpha = 0.28f),
                            topLeft = Offset(left, top),
                            size = Size(sqSize, sqSize),
                        )
                    }
                    if (sq == effectiveSelected) {
                        drawRect(
                            color = BnGold.copy(alpha = 0.36f),
                            topLeft = Offset(left, top),
                            size = Size(sqSize, sqSize),
                        )
                        drawRect(
                            color = BnGold,
                            topLeft = Offset(left + 2f, top + 2f),
                            size = Size(sqSize - 4f, sqSize - 4f),
                            style = Stroke(width = 3f),
                        )
                    }
                    if (sq == checkKingSquare) {
                        drawRect(
                            color = SeatCoral.copy(alpha = 0.28f + checkPulse * 0.28f),
                            topLeft = Offset(left, top),
                            size = Size(sqSize, sqSize),
                        )
                        drawCircle(
                            color = SeatCoral.copy(alpha = checkPulse),
                            radius = sqSize * (0.40f + checkPulse * 0.08f),
                            center = Offset(left + sqSize / 2f, top + sqSize / 2f),
                            style = Stroke(width = sqSize * 0.075f),
                        )
                    }
                }

                // 1b. Crisp edge coordinate labels (a-h, 1-8) respecting flipForBlack
                val coordTextSize = (sqSize * 0.22f).coerceAtLeast(10f)
                val rankPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textSize = coordTextSize
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                    textAlign = android.graphics.Paint.Align.LEFT
                }
                val filePaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textSize = coordTextSize
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                    textAlign = android.graphics.Paint.Align.RIGHT
                }
                val lightCoord = ChessLight.copy(alpha = 0.88f).toArgb()
                val darkCoord = ChessDark.copy(alpha = 0.88f).toArgb()
                for (i in 0 until 8) {
                    val rankFile = if (flipForBlack) 7 else 0
                    val rankVal = if (flipForBlack) i else 7 - i
                    val rSq = ChessSquares.index(rankVal, rankFile)
                    val (rLeft, rTop) = metrics.squareTopLeft(rSq)
                    rankPaint.color = if (ChessSquares.isDarkSquare(rSq)) lightCoord else darkCoord
                    drawContext.canvas.nativeCanvas.drawText(
                        (rankVal + 1).toString(),
                        rLeft + sqSize * 0.08f,
                        rTop + coordTextSize * 1.05f,
                        rankPaint,
                    )

                    val fileVal = if (flipForBlack) 7 - i else i
                    val fileRank = if (flipForBlack) 7 else 0
                    val fSq = ChessSquares.index(fileRank, fileVal)
                    val (fLeft, fTop) = metrics.squareTopLeft(fSq)
                    filePaint.color = if (ChessSquares.isDarkSquare(fSq)) lightCoord else darkCoord
                    drawContext.canvas.nativeCanvas.drawText(
                        ('a' + fileVal).toString(),
                        fLeft + sqSize * 0.92f,
                        fTop + sqSize * 0.93f,
                        filePaint,
                    )
                }

                // 2. Legal move indicators strictly when Move hints is ON
                if (settings.moveHintsEnabled) {
                    for (targetSq in legalTargets) {
                        val (cx, cy) = metrics.squareCenter(targetSq)
                        val occupied = state.board.getOrNull(targetSq) != null
                        if (occupied) {
                            drawCircle(
                                color = BnGold.copy(alpha = 0.85f),
                                radius = sqSize * 0.43f,
                                center = Offset(cx, cy),
                                style = Stroke(width = sqSize * 0.08f),
                            )
                        } else {
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.26f),
                                radius = sqSize * 0.14f,
                                center = Offset(cx, cy),
                            )
                        }
                    }
                }

                // 3. Stationary & gliding vector Staunton pieces
                val glideT = glideAnim.value
                val isGliding = glideT < 0.999f && state.lastFrom != null && state.lastTo != null
                if (isGliding && animCapturedPiece != null && animCapturedSq >= 0) {
                    val (cx, cy) = metrics.squareCenter(animCapturedSq)
                    val shrink = (1f - glideT).coerceIn(0f, 1f)
                    if (shrink > 0.08f) {
                        drawChessPieceVector(
                            type = animCapturedPiece!!.type,
                            color = animCapturedPiece!!.color,
                            center = Offset(cx, cy),
                            sizePx = sqSize * 0.88f * shrink,
                            drawShadow = false,
                        )
                    }
                }
                for (sq in 0 until 64) {
                    if (sq == dragFromSquare) continue
                    val p = state.board[sq] ?: continue
                    val (endX, endY) = metrics.squareCenter(sq)
                    val drawCenter = when {
                        isGliding && sq == state.lastTo && state.lastFrom != null -> {
                            val (sx, sy) = metrics.squareCenter(state.lastFrom)
                            Offset(sx + (endX - sx) * glideT, sy + (endY - sy) * glideT)
                        }
                        isGliding && sq == animRookTo && animRookFrom >= 0 -> {
                            val (sx, sy) = metrics.squareCenter(animRookFrom)
                            Offset(sx + (endX - sx) * glideT, sy + (endY - sy) * glideT)
                        }
                        else -> Offset(endX, endY)
                    }
                    drawChessPieceVector(
                        type = p.type,
                        color = p.color,
                        center = drawCenter,
                        sizePx = sqSize * 0.88f,
                    )
                }

                // 4. Drag preview piece following finger smoothly
                val dragSq = dragFromSquare
                if (dragSq != null) {
                    val p = state.board.getOrNull(dragSq)
                    if (p != null) {
                        drawChessPieceVector(
                            type = p.type,
                            color = p.color,
                            center = dragFingerOffset,
                            sizePx = sqSize * 1.05f,
                            drawShadow = true,
                        )
                    }
                }
            }
        }

        // Local Player sleek single-row bar directly below rank 1
        ChessPlayerBar(
            seatName = state.seats.getOrNull(bottomColor.seatIndex)?.name ?: profile.safeDisplayName(),
            color = bottomColor,
            isActive = state.sideToMove == bottomColor && session.outcome == null,
            clockMs = state.clockMsFor(bottomColor),
            isTimed = state.rules.isTimed,
            capturedPieces = if (bottomColor == ChessColor.WHITE) state.capturedByWhite else state.capturedByBlack,
            materialAdvantage = bottomAdv,
            avatarBitmap = if (!isMultiplayer && bottomColor.seatIndex == 0) avatarBitmap else null,
            avatarStyle = profile.avatarStyleIndex,
            showColorBlindMark = settings.colorBlindMarksEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }

    // Sleek centered dark-navy & muted-gold glass-style promotion modal (vector Q/R/B/N)
    if (pendingPromo != null) {
        Dialog(onDismissRequest = onDismissPromotion) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xE616202B))
                    .border(1.dp, BnGold.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.chess_promote_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BnGold,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    listOf(
                        ChessPieceType.QUEEN,
                        ChessPieceType.ROOK,
                        ChessPieceType.BISHOP,
                        ChessPieceType.KNIGHT,
                    ).forEach { pType ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0E151C).copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, BnGold.copy(alpha = 0.50f)),
                            modifier = Modifier
                                .size(62.dp)
                                .clickable { onSelectPromotion(pType) }
                                .testTag("promote_${pType.name.lowercase()}"),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(7.dp)) {
                                drawChessPieceVector(
                                    type = pType,
                                    color = state.sideToMove,
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    sizePx = min(size.width, size.height),
                                    drawShadow = false,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                TextButton(onClick = onDismissPromotion) {
                    Text(stringResource(R.string.cancel), color = BnTextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ChessPlayerBar(
    seatName: String,
    color: ChessColor,
    isActive: Boolean,
    clockMs: Long,
    isTimed: Boolean,
    capturedPieces: List<ChessPieceType>,
    materialAdvantage: Int,
    avatarBitmap: Bitmap?,
    avatarStyle: Int,
    showColorBlindMark: Boolean,
    modifier: Modifier = Modifier,
) {
    val ringColor = if (isActive) BnGold else BnBorder
    val totalSec = (clockMs / 1000L).coerceAtLeast(0L)
    val clockText = if (isTimed) {
        "%d:%02d".format(totalSec / 60L, totalSec % 60L)
    } else {
        stringResource(R.string.chess_clock_untimed)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PlayerAvatar(
            displayName = seatName,
            ringColor = ringColor,
            avatarBitmap = avatarBitmap,
            styleIndex = avatarStyle,
            size = 36.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showColorBlindMark) {
                    Text(
                        text = if (color == ChessColor.WHITE) "●" else "◆",
                        fontSize = 11.sp,
                        color = if (color == ChessColor.WHITE) Color(0xFFF3EFE6) else BnTextSecondary,
                    )
                }
                Text(
                    text = seatName,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium),
                    color = if (isActive) BnTextPrimary else BnTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.height(18.dp),
            ) {
                capturedPieces.take(8).forEach { capType ->
                    Canvas(modifier = Modifier.size(14.dp)) {
                        drawChessPieceVector(
                            type = capType,
                            color = color.opposite(),
                            center = Offset(size.width / 2f, size.height / 2f),
                            sizePx = size.width,
                            drawShadow = false,
                        )
                    }
                }
                if (materialAdvantage > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "+$materialAdvantage",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = BnGold,
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isActive) BnSurface else BnBackground,
            border = BorderStroke(1.dp, if (isActive && isTimed && totalSec <= 30) SeatCoral else if (isActive) BnGold else BnBorder),
        ) {
            Text(
                text = clockText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (isActive && isTimed && totalSec <= 30) SeatCoral else if (isActive) BnTextPrimary else BnTextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}
