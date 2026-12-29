package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.app.session.TicTacToeSessionUiState
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.SeatKind
import com.example.core.engine.TurnPhase
import com.example.data.AppSettings
import com.example.data.PlayerProfile
import com.example.games.tictactoe.TicTacToeBoardMetrics
import com.example.games.tictactoe.TicTacToeEngine
import com.example.games.tictactoe.TicTacToeVariant
import com.example.multiplayer.session.ConnectionStatus
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatSky
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TttGridLineColor = Color(0xFF344658)
private val TttBoardBgTop = Color(0xFF15202B)
private val TttBoardBgBottom = Color(0xFF0E161E)
private const val TAP_DEBOUNCE_MS = 180L

private fun seatColorForTicTacToe(seatIndex: Int): Color = if (seatIndex == 0) SeatCoral else SeatSky

@Composable
fun TicTacToeScreen(
    session: TicTacToeSessionUiState,
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onCellTap: (Int) -> Unit,
    onBlockedTap: () -> Unit,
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
    val reducedMotion = rememberReducedMotion()

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    BackHandler {
        if (state.turnNumber <= 1 && state.board.all { it == -1 } && !isMultiplayer) {
            onExitZeroMove()
        } else {
            onPause()
        }
    }

    val safeLocalSeat = localSeatIndex.coerceIn(0, 1)
    val bottomSeatIndex = if (isMultiplayer || session.mode == MatchMode.COMPUTER) safeLocalSeat else 0
    val topSeatIndex = 1 - bottomSeatIndex
    val topSeat = state.seats.getOrNull(topSeatIndex)
    val bottomSeat = state.seats.getOrNull(bottomSeatIndex)
    val isFaceToFace = session.mode == MatchMode.PASS_AND_PLAY && settings.faceToFaceEnabled

    val isLocalTurn = state.phase != TurnPhase.FINISHED &&
        !session.isAiThinking &&
        state.currentSeatIndex == (if (isMultiplayer) safeLocalSeat else state.currentSeatIndex) &&
        state.seats.getOrNull(state.currentSeatIndex)?.kind == SeatKind.HUMAN

    val activeColor = seatColorForTicTacToe(state.currentSeatIndex)

    // Smooth draw-on progress for the most recently placed mark (~220ms)
    val markAnim = remember { Animatable(1f) }
    LaunchedEffect(state.lastPlacedCell, state.turnNumber) {
        if (state.lastPlacedCell != null && !reducedMotion) {
            markAnim.snapTo(0f)
            markAnim.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
        } else {
            markAnim.snapTo(1f)
        }
    }

    // Animated strike-through winning line in winner's exact seat color
    val winLineAnim = remember { Animatable(0f) }
    LaunchedEffect(state.winningLine) {
        if (state.winningLine.size == 3) {
            if (reducedMotion) {
                winLineAnim.snapTo(1f)
            } else {
                winLineAnim.snapTo(0f)
                winLineAnim.animateTo(1f, tween(durationMillis = 360, easing = FastOutSlowInEasing))
            }
        } else {
            winLineAnim.snapTo(0f)
        }
    }

    var previewCell by remember { mutableStateOf<Int?>(null) }
    var lastCommitMs by remember { mutableLongStateOf(0L) }

    val statusText = when {
        state.phase == TurnPhase.FINISHED && state.isDraw -> stringResource(R.string.ttt_status_draw)
        state.phase == TurnPhase.FINISHED && state.winnerSeatIndex != null -> {
            val winnerName = state.seats.getOrNull(state.winnerSeatIndex)?.name ?: "Player"
            stringResource(R.string.ttt_status_wins, winnerName)
        }
        state.variant == TicTacToeVariant.TWIST && state.oldestMarkWillVanish(state.currentSeatIndex) != null ->
            stringResource(R.string.ttt_twist_oldest_fades)
        state.currentSeatIndex == safeLocalSeat && isMultiplayer ->
            stringResource(R.string.ttt_your_turn)
        else -> {
            val turnName = state.seats.getOrNull(state.currentSeatIndex)?.name ?: "Player"
            stringResource(R.string.ttt_turn_of, turnName)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Slim top utility bar (Pause + Mode pill + Connection Dot + Settings Gear)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPause,
                modifier = Modifier.testTag("ttt_pause_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(BnSurface)
                        .border(1.dp, BnBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = stringResource(R.string.pause),
                        tint = BnTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(BnSurface)
                    .border(1.dp, BnBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(
                        if (state.variant == TicTacToeVariant.TWIST) R.string.ttt_variant_twist
                        else R.string.ttt_variant_classic
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isMultiplayer && connectionStatus != null) {
                    ConnectionStatusDot(status = connectionStatus)
                    Spacer(modifier = Modifier.width(4.dp))
                }
                SettingsGearButton(
                    onClick = onOpenSettings,
                    visualSize = 40.dp,
                    iconSize = 19.dp,
                    tag = "ttt_settings_icon_button",
                )
            }
        }

        multiplayerOverlayTop?.invoke()

        // Top Player Pod (rotated 180 only when Pass & Play Face-to-face is ON)
        if (topSeat != null) {
            TicTacToePlayerPod(
                seat = topSeat,
                symbol = if (topSeatIndex == 0) "X" else "O",
                accentColor = seatColorForTicTacToe(topSeatIndex),
                score = state.scores.getOrElse(topSeatIndex) { 0 },
                isActive = state.phase != TurnPhase.FINISHED && state.currentSeatIndex == topSeatIndex,
                remainingSec = if (state.currentSeatIndex == topSeatIndex) session.turnTimeRemainingSec else 0,
                totalSec = TicTacToeEngine.TURN_DURATION_SECONDS,
                avatarBitmap = if (topSeatIndex == 0 && topSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                profileStyleIndex = profile.avatarStyleIndex,
                colorBlindMarks = settings.colorBlindMarksEnabled,
                rotated = isFaceToFace,
                modifier = Modifier.widthIn(max = 520.dp),
            )
        }

        // Centered Rounded Beveled Hash Grid
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(BnSurfaceElevated)
                    .border(
                        1.dp,
                        if (state.phase == TurnPhase.FINISHED && state.isDraw) BnBorder else activeColor.copy(alpha = 0.55f),
                        RoundedCornerShape(999.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                if (state.phase != TurnPhase.FINISHED || !state.isDraw) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.winnerSeatIndex != null) seatColorForTicTacToe(state.winnerSeatIndex)
                                else activeColor
                            ),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val twistExpiringCell = if (state.variant == TicTacToeVariant.TWIST && state.phase != TurnPhase.FINISHED) {
                state.oldestMarkWillVanish(state.currentSeatIndex)
            } else null
            val otherExpiringCell = if (state.variant == TicTacToeVariant.TWIST && state.phase != TurnPhase.FINISHED) {
                state.oldestMarkWillVanish(1 - state.currentSeatIndex)
            } else null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(listOf(TttBoardBgTop, TttBoardBgBottom))
                    )
                    .border(1.5.dp, TttGridLineColor.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                    .testTag("ttt_board"),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.board, isLocalTurn, state.phase, lastCommitMs) {
                            val boardPaddingPx = 22.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val metrics = TicTacToeBoardMetrics.fromCanvas(
                                    size.width.toFloat(),
                                    size.height.toFloat(),
                                    boardPaddingPx,
                                )
                                if (!isLocalTurn) {
                                    waitForUpOrCancellation()
                                    onBlockedTap()
                                    return@awaitEachGesture
                                }
                                val downCell = metrics.hitTestCell(
                                    down.position.x,
                                    down.position.y,
                                    state.board,
                                    requireEmpty = true,
                                )
                                if (downCell == null) {
                                    previewCell = null
                                    waitForUpOrCancellation()
                                    onBlockedTap()
                                    return@awaitEachGesture
                                }
                                previewCell = downCell
                                val up = waitForUpOrCancellation()
                                val releasedCell = up?.let {
                                    metrics.hitTestCell(it.position.x, it.position.y, state.board, requireEmpty = true)
                                }
                                previewCell = null
                                val now = SystemClock.uptimeMillis()
                                if (releasedCell != null && releasedCell == downCell && now - lastCommitMs >= TAP_DEBOUNCE_MS) {
                                    lastCommitMs = now
                                    onCellTap(releasedCell)
                                }
                            }
                        },
                ) {
                    val boardPaddingPx = 22.dp.toPx()
                    val metrics = TicTacToeBoardMetrics.fromCanvas(size.width, size.height, boardPaddingPx)
                    val cell = metrics.cellSize

                    // Subtle inner cell surface shading
                    val strokeWidth = (cell * 0.055f).coerceIn(3.5.dp.toPx(), 6.dp.toPx())
                    // Rounded beveled hash grid lines (#344658)
                    for (i in 1..2) {
                        val x = metrics.boardLeft + i * cell
                        drawLine(
                            color = Color.Black.copy(alpha = 0.45f),
                            start = Offset(x, metrics.boardTop + 2.dp.toPx()),
                            end = Offset(x, metrics.boardBottom + 2.dp.toPx()),
                            strokeWidth = strokeWidth + 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = TttGridLineColor,
                            start = Offset(x, metrics.boardTop),
                            end = Offset(x, metrics.boardBottom),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round,
                        )

                        val y = metrics.boardTop + i * cell
                        drawLine(
                            color = Color.Black.copy(alpha = 0.45f),
                            start = Offset(metrics.boardLeft, y + 2.dp.toPx()),
                            end = Offset(metrics.boardRight, y + 2.dp.toPx()),
                            strokeWidth = strokeWidth + 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = TttGridLineColor,
                            start = Offset(metrics.boardLeft, y),
                            end = Offset(metrics.boardRight, y),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round,
                        )
                    }

                    // Active-seat preview ghost mark while finger is held on an empty cell
                    val hover = previewCell
                    if (hover != null && state.board.getOrNull(hover) == -1 && isLocalTurn) {
                        val cx = metrics.cellCenterX(hover)
                        val cy = metrics.cellCenterY(hover)
                        drawRoundRect(
                            color = activeColor.copy(alpha = 0.10f),
                            topLeft = Offset(metrics.cellLeft(hover) + 6.dp.toPx(), metrics.cellTop(hover) + 6.dp.toPx()),
                            size = Size(cell - 12.dp.toPx(), cell - 12.dp.toPx()),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        )
                        if (state.currentSeatIndex == 0) {
                            drawMarkX(cx, cy, cell * 0.27f, activeColor, alpha = 0.40f, progress = 1f)
                        } else {
                            drawMarkO(cx, cy, cell * 0.27f, activeColor, alpha = 0.40f, progress = 1f)
                        }
                    }

                    // Draw placed X (Coral #D96B59) and O (Sky #5C9AD2) marks
                    for (idx in 0 until 9) {
                        val owner = state.board[idx]
                        if (owner == -1) continue
                        val cx = metrics.cellCenterX(idx)
                        val cy = metrics.cellCenterY(idx)
                        val color = seatColorForTicTacToe(owner)
                        val isExpiring = idx == twistExpiringCell || idx == otherExpiringCell
                        val alpha = if (isExpiring) 0.42f else 1f
                        val progress = if (idx == state.lastPlacedCell) markAnim.value else 1f

                        if (isExpiring) {
                            drawCircle(
                                color = color.copy(alpha = 0.55f),
                                radius = cell * 0.37f,
                                center = Offset(cx, cy),
                                style = Stroke(
                                    width = 1.6.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                                ),
                            )
                        }

                        if (owner == 0) {
                            drawMarkX(cx, cy, cell * 0.27f, color, alpha = alpha, progress = progress)
                        } else {
                            drawMarkO(cx, cy, cell * 0.27f, color, alpha = alpha, progress = progress)
                        }
                    }

                    // Animated strike-through winning line in the exact winner's seat color
                    if (state.winningLine.size == 3 && winLineAnim.value > 0f && state.winnerSeatIndex != null) {
                        val winColor = seatColorForTicTacToe(state.winnerSeatIndex)
                        val startIdx = state.winningLine.first()
                        val endIdx = state.winningLine.last()
                        val p1 = Offset(metrics.cellCenterX(startIdx), metrics.cellCenterY(startIdx))
                        val p2 = Offset(metrics.cellCenterX(endIdx), metrics.cellCenterY(endIdx))
                        val cur = Offset(
                            p1.x + (p2.x - p1.x) * winLineAnim.value,
                            p1.y + (p2.y - p1.y) * winLineAnim.value,
                        )
                        drawLine(
                            color = winColor.copy(alpha = 0.32f),
                            start = p1,
                            end = cur,
                            strokeWidth = 18.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = winColor,
                            start = p1,
                            end = cur,
                            strokeWidth = 7.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        // Bottom Player Pod (ALWAYS anchored upright 0°)
        if (bottomSeat != null) {
            TicTacToePlayerPod(
                seat = bottomSeat,
                symbol = if (bottomSeatIndex == 0) "X" else "O",
                accentColor = seatColorForTicTacToe(bottomSeatIndex),
                score = state.scores.getOrElse(bottomSeatIndex) { 0 },
                isActive = state.phase != TurnPhase.FINISHED && state.currentSeatIndex == bottomSeatIndex,
                remainingSec = if (state.currentSeatIndex == bottomSeatIndex) session.turnTimeRemainingSec else 0,
                totalSec = TicTacToeEngine.TURN_DURATION_SECONDS,
                avatarBitmap = if (bottomSeatIndex == 0 && bottomSeat.kind == SeatKind.HUMAN) avatarBitmap else null,
                profileStyleIndex = profile.avatarStyleIndex,
                colorBlindMarks = settings.colorBlindMarksEnabled,
                rotated = false,
                modifier = Modifier.widthIn(max = 520.dp),
            )
        }
    }
}

private fun DrawScope.drawMarkX(
    cx: Float,
    cy: Float,
    r: Float,
    color: Color,
    alpha: Float,
    progress: Float,
) {
    val strokeW = (r * 0.28f).coerceAtLeast(6.dp.toPx())
    val glowW = strokeW * 1.9f
    val p1 = progress.coerceIn(0f, 0.5f) * 2f
    val p2 = ((progress - 0.5f).coerceIn(0f, 0.5f)) * 2f

    if (p1 > 0f) {
        val start = Offset(cx - r, cy - r)
        val end = Offset(start.x + 2 * r * p1, start.y + 2 * r * p1)
        drawLine(color.copy(alpha = alpha * 0.20f), start, end, glowW, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = alpha), start, end, strokeW, cap = StrokeCap.Round)
    }
    if (p2 > 0f) {
        val start = Offset(cx + r, cy - r)
        val end = Offset(start.x - 2 * r * p2, start.y + 2 * r * p2)
        drawLine(color.copy(alpha = alpha * 0.20f), start, end, glowW, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = alpha), start, end, strokeW, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawMarkO(
    cx: Float,
    cy: Float,
    r: Float,
    color: Color,
    alpha: Float,
    progress: Float,
) {
    val strokeW = (r * 0.26f).coerceAtLeast(6.dp.toPx())
    val glowW = strokeW * 1.85f
    val sweep = 360f * progress.coerceIn(0f, 1f)
    if (sweep <= 0f) return
    val topLeft = Offset(cx - r, cy - r)
    val arcSize = Size(r * 2f, r * 2f)
    drawArc(
        color = color.copy(alpha = alpha * 0.20f),
        startAngle = -90f,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = glowW, cap = StrokeCap.Round),
    )
    drawArc(
        color = color.copy(alpha = alpha),
        startAngle = -90f,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeW, cap = StrokeCap.Round),
    )
}

@Composable
private fun TicTacToePlayerPod(
    seat: PlayerSeat,
    symbol: String,
    accentColor: Color,
    score: Int,
    isActive: Boolean,
    remainingSec: Int,
    totalSec: Int,
    avatarBitmap: Bitmap?,
    profileStyleIndex: Int,
    colorBlindMarks: Boolean,
    rotated: Boolean,
    modifier: Modifier = Modifier,
) {
    val fraction = if (isActive && totalSec > 0) (remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .rotate(if (rotated) 180f else 0f)
            .clip(RoundedCornerShape(16.dp))
            .background(BnSurface)
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) accentColor else BnBorder,
                shape = RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(46.dp)) {
            if (isActive && totalSec > 0) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = accentColor.copy(alpha = 0.22f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            PlayerAvatar(
                displayName = seat.name,
                ringColor = accentColor,
                avatarBitmap = avatarBitmap,
                styleIndex = profileStyleIndex,
                size = 38.dp,
                contentDescription = seat.name,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = seat.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (colorBlindMarks) (if (seat.seatIndex == 0) "●" else "▲") else symbol,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                )
            }
            Text(
                text = if (isActive) {
                    stringResource(R.string.ttt_seconds_left, remainingSec)
                } else {
                    if (seat.seatIndex == 0) "X" else "O"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (isActive) accentColor else BnTextSecondary,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(BnSurfaceElevated)
                .border(1.dp, accentColor.copy(alpha = if (isActive) 0.55f else 0.25f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = BnTextPrimary,
            )
        }
    }
}
