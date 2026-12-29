package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.GameId
import com.example.data.BoardThemeId
import com.example.data.ChessPieceSetId
import com.example.data.MatchReplayRecord
import com.example.data.ReplayController
import com.example.games.chess.ChessState
import com.example.games.shologuti.SholoGutiState
import com.example.games.shologuti.SholoTopology
import com.example.ui.components.GameArtworkIcon
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SettingsGearButton
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatCoral
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

private val replayJson = Json { ignoreUnknownKeys = true }

@Composable
fun ReplayScreen(
    record: MatchReplayRecord,
    boardTheme: BoardThemeId = BoardThemeId.CLASSIC_WOOD,
    chessPieceSet: ChessPieceSetId = ChessPieceSetId.STAUNTON,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val controller = remember(record.replayId) { ReplayController(record) }
    var currentIndex by remember(record.replayId) { mutableIntStateOf(0) }
    var isPlaying by remember(record.replayId) { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    LaunchedEffect(isPlaying, currentIndex) {
        if (isPlaying) {
            delay(1000L)
            if (controller.stepForward()) {
                currentIndex = controller.currentIndex
            } else {
                isPlaying = false
            }
        }
    }

    val currentFrame = record.frames.getOrNull(currentIndex)
    val decodedChess = remember(currentFrame?.stateJson, record.gameId) {
        if (record.gameId == GameId.CHESS && currentFrame != null) {
            runCatching { replayJson.decodeFromString(ChessState.serializer(), currentFrame.stateJson) }.getOrNull()
        } else null
    }
    val decodedSholo = remember(currentFrame?.stateJson, record.gameId) {
        if (record.gameId == GameId.SHOLO_GUTI && currentFrame != null) {
            runCatching { replayJson.decodeFromString(SholoGutiState.serializer(), currentFrame.stateJson) }.getOrNull()
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 540.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenHeader(
                title = stringResource(R.string.replay_title),
                onBack = onBack,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GameArtworkIcon(gameId = record.gameId, size = 30.dp)
                        SettingsGearButton(onClick = onOpenSettings, tag = "replay_settings_icon_button")
                    }
                },
            )

            // Match players & outcome summary
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BnSurface,
                border = BorderStroke(1.dp, BnBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = "${record.player0Name} vs ${record.player1Name}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = BnTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (record.winReasonLabel.isNotBlank()) {
                            "${record.outcomeSummary} · ${record.winReasonLabel}"
                        } else record.outcomeSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = BnGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Read-only replay board
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                when (record.gameId) {
                    GameId.CHESS -> {
                        if (decodedChess != null) {
                            ReplayChessBoard(
                                state = decodedChess,
                                boardTheme = boardTheme,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.5.dp, BnBorder, RoundedCornerShape(12.dp)),
                            )
                        }
                    }
                    GameId.SHOLO_GUTI -> {
                        if (decodedSholo != null) {
                            ReplaySholoBoard(
                                state = decodedSholo,
                                boardTheme = boardTheme,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.5.dp, BnBorder, RoundedCornerShape(14.dp)),
                            )
                        }
                    }
                    else -> Unit
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Step label ("Move 12 of 34" — zero slash fractions)
            Text(
                text = "Move $currentIndex of ${controller.maxIndex}",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = BnTextPrimary,
                modifier = Modifier.testTag("replay_move_label"),
            )
            if (!currentFrame?.label.isNullOrBlank()) {
                Text(
                    text = currentFrame!!.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = BnTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Scrubber controls: |<  ◀  ▶/⏸  ▶  >|
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BnSurface,
                border = BorderStroke(1.dp, BnBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            controller.jumpToStart()
                            currentIndex = controller.currentIndex
                            isPlaying = false
                        },
                        enabled = currentIndex > 0,
                        modifier = Modifier.size(48.dp).testTag("replay_start_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FirstPage,
                            contentDescription = "First move",
                            tint = if (currentIndex > 0) BnTextPrimary else BnBorder,
                        )
                    }
                    IconButton(
                        onClick = {
                            isPlaying = false
                            controller.pause()
                            if (controller.stepBackward()) currentIndex = controller.currentIndex
                        },
                        enabled = currentIndex > 0,
                        modifier = Modifier.size(48.dp).testTag("replay_prev_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous move",
                            tint = if (currentIndex > 0) BnTextPrimary else BnBorder,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val nowPlaying = controller.togglePlay()
                            currentIndex = controller.currentIndex
                            isPlaying = nowPlaying
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(BnGold)
                            .testTag("replay_play_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = BnBackground,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            isPlaying = false
                            controller.pause()
                            if (controller.stepForward()) currentIndex = controller.currentIndex
                        },
                        enabled = currentIndex < controller.maxIndex,
                        modifier = Modifier.size(48.dp).testTag("replay_next_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next move",
                            tint = if (currentIndex < controller.maxIndex) BnTextPrimary else BnBorder,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            controller.jumpToEnd()
                            currentIndex = controller.currentIndex
                            isPlaying = false
                        },
                        enabled = currentIndex < controller.maxIndex,
                        modifier = Modifier.size(48.dp).testTag("replay_end_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LastPage,
                            contentDescription = "Last move",
                            tint = if (currentIndex < controller.maxIndex) BnTextPrimary else BnBorder,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ReplayChessBoard(
    state: ChessState,
    boardTheme: BoardThemeId,
    modifier: Modifier = Modifier,
) {
    val (lightSq, darkSq) = when (boardTheme) {
        BoardThemeId.ROYAL_NAVY -> Color(0xFFB5C4D4) to Color(0xFF28435E)
        BoardThemeId.OBSIDIAN_MARBLE -> Color(0xFFBDBFC2) to Color(0xFF2B3036)
        BoardThemeId.CLASSIC_WOOD -> Color(0xFFD9C3A3) to Color(0xFF7B5738)
    }

    Canvas(modifier = modifier) {
        val sq = size.width / 8f
        for (rank in 7 downTo 0) {
            for (file in 0..7) {
                val drawRow = 7 - rank
                val isLight = (rank + file) % 2 != 0
                val sqIdx = rank * 8 + file
                drawRect(
                    color = if (isLight) lightSq else darkSq,
                    topLeft = Offset(file * sq, drawRow * sq),
                    size = Size(sq, sq),
                )
                if (sqIdx == state.lastFrom || sqIdx == state.lastTo) {
                    drawRect(
                        color = BnGold.copy(alpha = 0.28f),
                        topLeft = Offset(file * sq, drawRow * sq),
                        size = Size(sq, sq),
                    )
                }
                val piece = state.board.getOrNull(sqIdx)
                if (piece != null) {
                    drawChessPieceVector(
                        type = piece.type,
                        color = piece.color,
                        center = Offset(file * sq + sq * 0.5f, drawRow * sq + sq * 0.5f),
                        sizePx = sq * 0.86f,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplaySholoBoard(
    state: SholoGutiState,
    boardTheme: BoardThemeId,
    modifier: Modifier = Modifier,
) {
    val (bgTop, bgBot, lineCol) = when (boardTheme) {
        BoardThemeId.ROYAL_NAVY -> Triple(Color(0xFF1A2B3C), Color(0xFF121F2D), Color(0xFF567494))
        BoardThemeId.OBSIDIAN_MARBLE -> Triple(Color(0xFF23282E), Color(0xFF161A1E), Color(0xFF6B737C))
        BoardThemeId.CLASSIC_WOOD -> Triple(Color(0xFF4A3520), Color(0xFF332314), Color(0xFF9C784E))
    }

    Canvas(modifier = modifier) {
        drawRect(Brush.verticalGradient(listOf(bgTop, bgBot)))
        val pad = minOf(size.width, size.height) * 0.11f
        val innerW = size.width - pad * 2f
        val innerH = size.height - pad * 2f
        val stepX = innerW / (SholoTopology.GRID_COLS - 1)
        val stepY = innerH / (SholoTopology.GRID_ROWS - 1)
        val cell = minOf(stepX, stepY)
        val gridW = cell * (SholoTopology.GRID_COLS - 1)
        val gridH = cell * (SholoTopology.GRID_ROWS - 1)
        val ox = (size.width - gridW) / 2f
        val oy = (size.height - gridH) / 2f
        val beadR = cell * 0.30f

        fun pt(nodeId: Int): Offset {
            val n = SholoTopology.node(nodeId)
            return Offset(ox + n.col * cell, oy + n.row * cell)
        }

        SholoTopology.edges.forEach { (a, b) ->
            drawLine(lineCol, pt(a), pt(b), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }

        SholoTopology.nodes.forEach { node ->
            val center = pt(node.id)
            drawCircle(lineCol.copy(alpha = 0.65f), radius = 3.dp.toPx(), center = center)
            val owner = state.board.getOrNull(node.id) ?: -1
            if (owner == 0 || owner == 1) {
                val fill = if (owner == 0) BnGold else SeatCoral
                drawCircle(Color.Black.copy(alpha = 0.35f), beadR, Offset(center.x, center.y + 2.dp.toPx()))
                drawCircle(fill, beadR, center)
                drawCircle(Color.White.copy(alpha = 0.45f), beadR * 0.32f, Offset(center.x - beadR * 0.25f, center.y - beadR * 0.25f))
            }
        }
    }
}
