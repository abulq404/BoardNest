package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.app.session.ActiveResultSummary
import com.example.core.engine.GameId
import com.example.data.AppSettings
import com.example.data.AvatarFrameStyle
import com.example.data.BoardThemeId
import com.example.data.ChessPieceSetId
import com.example.data.DiceStyleId
import com.example.data.MatchReplayRecord
import com.example.data.PlayerProfile
import com.example.data.StatsState
import com.example.ui.components.BnCardGradient
import com.example.ui.components.GameArtworkIcon
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MiniRulesDemo
import com.example.ui.components.OptionIconTile
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.StatBadgeCard
import com.example.ui.components.cardTopHighlight
import com.example.ui.components.rememberReducedMotion
import kotlin.math.sin
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PausedScreen(
    activeGameId: GameId?,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onSaveAndExit: () -> Unit,
    onExitWithoutSaving: () -> Unit,
    isMultiplayer: Boolean = false,
    onLeaveMultiplayer: (() -> Unit)? = null,
    onChessResign: (() -> Unit)? = null,
    onChessOfferDraw: (() -> Unit)? = null,
    batterySaverEnabled: Boolean = false,
) {
    var showRules by remember { mutableStateOf(false) }
    var showRestartConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showLeaveModal by remember { mutableStateOf(false) }

    BackHandler {
        when {
            showLeaveModal -> showLeaveModal = false
            showDiscardConfirm -> showDiscardConfirm = false
            showRestartConfirm -> showRestartConfirm = false
            showRules -> showRules = false
            else -> showLeaveModal = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.paused),
                style = MaterialTheme.typography.headlineMedium,
                color = BnTextPrimary,
            )
            if (isMultiplayer) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.mp_match_stays_live),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BnGold,
                )
            }
            Spacer(modifier = Modifier.height(30.dp))

            GoldPrimaryButton(
                label = stringResource(R.string.resume),
                onClick = onResume,
                modifier = Modifier.testTag("pause_resume_button"),
            )
            Spacer(modifier = Modifier.height(14.dp))

            GoldOutlinedButton(
                label = stringResource(R.string.how_to_play),
                onClick = { showRules = true },
                modifier = Modifier.testTag("pause_rules_button"),
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (activeGameId == GameId.CHESS && onChessOfferDraw != null && onChessResign != null) {
                GoldOutlinedButton(
                    label = stringResource(R.string.chess_offer_draw),
                    onClick = {
                        onChessOfferDraw()
                        onResume()
                    },
                    modifier = Modifier.testTag("pause_chess_draw_button"),
                )
                Spacer(modifier = Modifier.height(14.dp))
                GoldOutlinedButton(
                    label = stringResource(R.string.chess_resign),
                    onClick = {
                        onChessResign()
                    },
                    modifier = Modifier.testTag("pause_chess_resign_button"),
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            if (isMultiplayer) {
                GoldOutlinedButton(
                    label = stringResource(R.string.mp_leave_match),
                    onClick = { showDiscardConfirm = true },
                    modifier = Modifier.testTag("pause_leave_mp_button"),
                )
            } else {
                GoldOutlinedButton(
                    label = stringResource(R.string.restart),
                    onClick = { showRestartConfirm = true },
                    modifier = Modifier.testTag("pause_restart_button"),
                )
                Spacer(modifier = Modifier.height(14.dp))

                GoldOutlinedButton(
                    label = stringResource(R.string.save_and_exit),
                    onClick = onSaveAndExit,
                    modifier = Modifier.testTag("pause_save_exit_button"),
                )
                Spacer(modifier = Modifier.height(14.dp))

                GoldOutlinedButton(
                    label = stringResource(R.string.exit_without_saving),
                    onClick = { showDiscardConfirm = true },
                    modifier = Modifier.testTag("pause_discard_exit_button"),
                )
            }
        }
    }

    if (showRules) {
        ModalBottomSheet(
            onDismissRequest = { showRules = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BnSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                val (titleRes, rules) = when (activeGameId) {
                    GameId.LUDO -> R.string.ludo_rules_title to listOf(
                        R.string.ludo_rules_1,
                        R.string.ludo_rules_2,
                        R.string.ludo_rules_3,
                        R.string.ludo_rules_4,
                    )
                    GameId.SHOLO_GUTI -> R.string.sholo_rules_title to listOf(
                        R.string.sholo_rules_1,
                        R.string.sholo_rules_2,
                        R.string.sholo_rules_3,
                        R.string.sholo_rules_4,
                    )
                    GameId.CARROM -> R.string.carrom_rules_title to listOf(
                        R.string.carrom_rules_1,
                        R.string.carrom_rules_2,
                        R.string.carrom_rules_3,
                        R.string.carrom_rules_4,
                    )
                    GameId.CHESS -> R.string.chess_rules_title to listOf(
                        R.string.chess_rules_1,
                        R.string.chess_rules_2,
                        R.string.chess_rules_3,
                        R.string.chess_rules_4,
                    )
                    GameId.TIC_TAC_TOE -> R.string.ttt_rules_title to listOf(
                        R.string.ttt_rules_1,
                        R.string.ttt_rules_2,
                        R.string.ttt_rules_3,
                        R.string.ttt_rules_4,
                    )
                    else -> R.string.dots_rules_title to listOf(
                        R.string.dots_rules_1,
                        R.string.dots_rules_2,
                        R.string.dots_rules_3,
                        R.string.dots_rules_4,
                    )
                }
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleLarge,
                    color = BnGold,
                )
                Spacer(modifier = Modifier.height(12.dp))
                MiniRulesDemo(
                    gameId = activeGameId ?: GameId.DOTS_AND_BOXES,
                    batterySaverEnabled = batterySaverEnabled,
                )
                Spacer(modifier = Modifier.height(12.dp))
                rules.forEachIndexed { idx, res ->
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = BnGold,
                            modifier = Modifier.width(24.dp),
                        )
                        Text(
                            text = stringResource(res),
                            style = MaterialTheme.typography.bodyLarge,
                            color = BnTextPrimary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                GoldPrimaryButton(
                    label = stringResource(R.string.close),
                    onClick = { showRules = false },
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showRestartConfirm) {
        AlertDialog(
            onDismissRequest = { showRestartConfirm = false },
            containerColor = BnSurface,
            title = { Text(stringResource(R.string.restart_confirm_title), color = BnTextPrimary) },
            text = { Text(stringResource(R.string.restart_confirm_body), color = BnTextSecondary) },
            dismissButton = {
                TextButton(onClick = { showRestartConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = BnTextSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestartConfirm = false
                        onRestart()
                    },
                ) {
                    Text(stringResource(R.string.restart), color = SeatCoral)
                }
            },
        )
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            containerColor = BnSurface,
            title = {
                Text(
                    stringResource(if (isMultiplayer) R.string.mp_leave_match_confirm_title else R.string.discard_match_title),
                    color = BnTextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(if (isMultiplayer) R.string.mp_leave_match_confirm_body else R.string.discard_match_body),
                    color = BnTextSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(stringResource(R.string.cancel), color = BnTextSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirm = false
                        if (isMultiplayer && onLeaveMultiplayer != null) {
                            onLeaveMultiplayer()
                        } else {
                            onExitWithoutSaving()
                        }
                    },
                    modifier = Modifier.testTag("confirm_discard_exit_button"),
                ) {
                    Text(stringResource(if (isMultiplayer) R.string.lobby_leave_confirm else R.string.exit), color = SeatCoral)
                }
            },
        )
    }

    if (showLeaveModal) {
        AlertDialog(
            onDismissRequest = { showLeaveModal = false },
            containerColor = BnSurface,
            title = { Text(stringResource(R.string.leave_match_title), color = BnTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.leave_match_body), color = BnTextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    GoldPrimaryButton(
                        label = stringResource(R.string.save_and_exit),
                        onClick = {
                            showLeaveModal = false
                            onSaveAndExit()
                        },
                        modifier = Modifier.testTag("leave_modal_save_exit"),
                    )
                    GoldOutlinedButton(
                        label = stringResource(R.string.exit_without_saving),
                        onClick = {
                            showLeaveModal = false
                            onExitWithoutSaving()
                        },
                        modifier = Modifier.testTag("leave_modal_discard_exit"),
                    )
                    GoldOutlinedButton(
                        label = stringResource(R.string.keep_playing),
                        onClick = {
                            showLeaveModal = false
                            onResume()
                        },
                        modifier = Modifier.testTag("leave_modal_keep_playing"),
                    )
                }
            },
            confirmButton = {},
        )
    }
}

data class ResultStandingEntry(
    val seatIndex: Int,
    val name: String,
    val colorIndex: Int,
    val sortScore: Int,
    val scoreKind: String,
    val scoreValue: Int,
    val isWinner: Boolean,
    val isLocalUser: Boolean,
)

@Composable
fun ResultScreen(
    summary: ActiveResultSummary?,
    stats: StatsState,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onRematch: () -> Unit,
    onHome: () -> Unit,
    standings: List<ResultStandingEntry> = emptyList(),
    isMultiplayer: Boolean = false,
    fairDiceVerifiedCount: Int = 0,
    fairDiceMismatch: Boolean = false,
    rematchLabelOverride: String? = null,
    rematchEnabled: Boolean = true,
    rematchNote: String? = null,
    onOpenSettings: () -> Unit = {},
    winReasonText: String? = null,
    seriesText: String? = null,
    isSeriesChampion: Boolean = false,
    rivalryText: String? = null,
    unlockedAchievementTitles: List<String> = emptyList(),
    batterySaverEnabled: Boolean = false,
    onViewBoard: (() -> Unit)? = null,
    onReplay: (() -> Unit)? = null,
    onShareResult: (() -> Unit)? = null,
) {
    val reducedMotion = rememberReducedMotion() || batterySaverEnabled
    val winnerColor = summary?.let { SeatColors[it.winnerColorIndex.mod(SeatColors.size)] } ?: BnGold
    val isDraw = summary == null || summary.outcome.isDraw

    val title = when {
        isDraw -> stringResource(R.string.match_draw)
        summary.humanWon -> stringResource(R.string.you_won)
        else -> stringResource(R.string.you_lost, summary.winnerName)
    }

    val primaryLabel = when (summary?.primaryStatLabelKey) {
        "captures" -> stringResource(R.string.sholo_captures_stat)
        "points" -> stringResource(R.string.carrom_stat_points)
        "pocketed" -> stringResource(R.string.carrom_stat_pocketed)
        "moves" -> stringResource(R.string.chess_stat_moves)
        "score" -> stringResource(R.string.ttt_stat_score)
        else -> stringResource(R.string.stat_boxes)
    }

    val sparkleProgress = if (!reducedMotion && !isDraw) {
        val transition = rememberInfiniteTransition(label = "result_sparkles")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sparkle_t",
        ).value
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground),
    ) {
        // Subtle golden & soft ivory sparkle celebration behind winner card
        if (!reducedMotion && !isDraw) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sparks = 22
                for (i in 0 until sparks) {
                    val phase = (sparkleProgress + i * 0.137f) % 1f
                    val xFrac = ((i * 37 + 19) % 100) / 100f
                    val yFrac = (phase * 0.78f) + ((i * 11) % 18) / 100f
                    val alpha = (sin(phase * Math.PI).toFloat() * 0.55f).coerceIn(0f, 0.55f)
                    val radius = (2.2f + (i % 3) * 1.4f).dp.toPx()
                    val color = if (i % 3 == 0) Color(0xFFF6F1E3) else BnGold
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = radius,
                        center = Offset(size.width * xFrac, size.height * yFrac),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onShareResult != null) {
                    androidx.compose.material3.IconButton(
                        onClick = onShareResult,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("result_share_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF141D26))
                                .border(1.dp, Color(0xFF26323E), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_result),
                                tint = BnGold,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                SettingsGearButton(
                    onClick = onOpenSettings,
                    tag = "result_settings_icon_button",
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (summary != null) {
                    GameArtworkIcon(gameId = summary.gameId, size = 38.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                }
                PlayerAvatar(
                    displayName = summary?.winnerName?.ifBlank { profile.safeDisplayName() } ?: profile.safeDisplayName(),
                    ringColor = winnerColor,
                    avatarBitmap = if (summary?.winnerSeatIndex == 0 && summary.humanWon) avatarBitmap else null,
                    styleIndex = if (summary?.winnerSeatIndex == 0) profile.avatarStyleIndex else (summary?.winnerColorIndex ?: 0),
                    size = 78.dp,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall,
                    color = BnGold,
                    textAlign = TextAlign.Center,
                )
                if (!winReasonText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = winReasonText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("result_win_reason"),
                    )
                }
                if (isSeriesChampion) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = BnGold.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, BnGold.copy(alpha = 0.75f)),
                    ) {
                        Text(
                            text = stringResource(R.string.series_champion),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = BnGold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        )
                    }
                }
                if (!seriesText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = seriesText,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = BnTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
                if (!rivalryText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = rivalryText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = BnTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("result_rivalry_line"),
                    )
                }
                if (unlockedAchievementTitles.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = BnSurface,
                        border = BorderStroke(1.dp, BnGold.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("result_achievement_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = BnGold, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Unlocked: ${unlockedAchievementTitles.joinToString(", ")}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = BnGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatBadgeCard(
                        label = primaryLabel,
                        value = summary?.primaryStatValue ?: "0",
                        modifier = Modifier.weight(1f),
                    )
                    StatBadgeCard(
                        label = stringResource(R.string.stat_turns),
                        value = summary?.secondaryStatValue ?: "0",
                        modifier = Modifier.weight(1f),
                    )
                    if (summary?.boardLabel != null) {
                        StatBadgeCard(
                            label = stringResource(R.string.stat_board),
                            value = summary.boardLabel,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Ranked leaderboard card (no slash fractions!)
                if (standings.size >= 2) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(BnCardGradient)
                            .cardTopHighlight(16.dp)
                            .border(1.dp, BnBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("result_leaderboard_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.result_leaderboard_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = BnTextSecondary,
                        )
                        standings.forEachIndexed { idx, entry ->
                            val rankRes = when (idx) {
                                0 -> R.string.result_rank_1
                                1 -> R.string.result_rank_2
                                2 -> R.string.result_rank_3
                                else -> R.string.result_rank_4
                            }
                            val scoreText = when (entry.scoreKind) {
                                "boxes" -> stringResource(R.string.result_boxes_score, entry.scoreValue)
                                "captures" -> stringResource(R.string.result_captures_score, entry.scoreValue)
                                "home" -> stringResource(R.string.result_home_score, entry.scoreValue)
                                "points" -> stringResource(R.string.result_points_score, entry.scoreValue)
                                "pocketed" -> stringResource(R.string.result_pocketed_score, entry.scoreValue)
                                "moves" -> stringResource(R.string.result_moves_score, entry.scoreValue)
                                "score" -> entry.scoreValue.toString()
                                else -> entry.scoreValue.toString()
                            }
                            val seatColor = SeatColors.getOrElse(entry.colorIndex.mod(SeatColors.size)) { BnGold }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (entry.isWinner) BnGold.copy(alpha = 0.08f) else Color.Transparent
                                    )
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(rankRes),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (entry.isWinner) BnGold else BnTextSecondary,
                                    modifier = Modifier.width(34.dp),
                                )
                                PlayerAvatar(
                                    displayName = entry.name,
                                    ringColor = seatColor,
                                    avatarBitmap = if (entry.isLocalUser) avatarBitmap else null,
                                    styleIndex = if (entry.isLocalUser) profile.avatarStyleIndex else entry.colorIndex,
                                    size = 30.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (entry.isWinner) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = BnTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (entry.scoreKind == "moves") {
                                        when {
                                            isDraw -> stringResource(R.string.result_draw_badge)
                                            entry.isWinner -> stringResource(R.string.result_winner_badge)
                                            else -> scoreText
                                        }
                                    } else {
                                        scoreText
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (entry.isWinner) BnGold else BnTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Ludo Fair dice verified shield card
                val showFairDice = (summary?.gameId == GameId.LUDO) &&
                    (fairDiceMismatch || fairDiceVerifiedCount > 0 || (summary.verifiedRolls ?: 0) > 0)
                if (showFairDice) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val badgeColor = if (fairDiceMismatch) SeatCoral else SeatEmerald
                    val count = maxOf(fairDiceVerifiedCount, summary.verifiedRolls ?: 0)
                    val badgeTitle = if (fairDiceMismatch) {
                        stringResource(R.string.mp_roll_check_failed)
                    } else {
                        stringResource(R.string.mp_fair_dice_verified)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BnSurface,
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().testTag("result_fair_dice_card"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (fairDiceMismatch) {
                                    badgeTitle
                                } else {
                                    badgeTitle + " · " + stringResource(R.string.ludo_verified_rolls, count)
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = badgeColor,
                            )
                        }
                    }
                }

                if (summary?.gameId == GameId.DOTS_AND_BOXES && stats.bestDotsScore > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${stringResource(R.string.stat_best_score)}: ${stats.bestDotsScore}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = BnTextSecondary,
                    )
                }

                if (isMultiplayer && rematchNote != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = rematchNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnGold,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.widthIn(max = 420.dp)) {
                if (onViewBoard != null || onReplay != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (onViewBoard != null) {
                            GoldOutlinedButton(
                                label = stringResource(R.string.view_board),
                                onClick = onViewBoard,
                                modifier = Modifier.weight(1f).testTag("result_view_board_button"),
                            )
                        }
                        if (onReplay != null) {
                            GoldOutlinedButton(
                                label = stringResource(R.string.replay_button),
                                onClick = onReplay,
                                modifier = Modifier.weight(1f).testTag("result_replay_button"),
                            )
                        }
                    }
                }
                GoldPrimaryButton(
                    label = rematchLabelOverride ?: stringResource(R.string.rematch),
                    enabled = rematchEnabled,
                    onClick = onRematch,
                    modifier = Modifier.testTag("result_rematch_button"),
                )
                Spacer(modifier = Modifier.height(12.dp))
                GoldOutlinedButton(
                    label = stringResource(R.string.home),
                    onClick = onHome,
                    modifier = Modifier.testTag("result_home_button"),
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    profileError: String?,
    onBack: () -> Unit,
    onUpdateProfileName: (String) -> Unit,
    onPhotoPicked: (android.net.Uri) -> Unit,
    onRemovePhoto: () -> Unit,
    onCycleAvatarStyle: () -> Unit,
    onClearProfileError: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleVibration: () -> Unit,
    onToggleFaceToFace: () -> Unit,
    onToggleMoveHints: () -> Unit,
    onToggleColorBlind: () -> Unit,
    isLiveMultiplayer: Boolean = false,
    stats: StatsState = StatsState(),
    replays: List<MatchReplayRecord> = emptyList(),
    onSelectFrameStyle: (AvatarFrameStyle) -> Unit = {},
    onVolumeChange: (Int) -> Unit = {},
    onPreviewVolumeTick: () -> Unit = {},
    onToggleBatterySaver: () -> Unit = {},
    onSelectBoardTheme: (BoardThemeId) -> Unit = {},
    onSelectDiceStyle: (DiceStyleId) -> Unit = {},
    onSelectChessPieceSet: (ChessPieceSetId) -> Unit = {},
    onOpenReplay: (MatchReplayRecord) -> Unit = {},
) {
    val onLabel = stringResource(R.string.state_on)
    val offLabel = stringResource(R.string.state_off)
    val focusManager = LocalFocusManager.current

    var draftName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var nameSavedFlash by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onPhotoPicked(uri)
        }
    }

    BackHandler(onBack = onBack)

    LaunchedEffect(nameSavedFlash) {
        if (nameSavedFlash) {
            kotlinx.coroutines.delay(1400L)
            nameSavedFlash = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            ScreenHeader(
                title = stringResource(R.string.settings),
                onBack = onBack,
            )

            if (isLiveMultiplayer) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BnSurface,
                    border = BorderStroke(1.dp, BnGold.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .testTag("settings_live_match_banner"),
                ) {
                    Text(
                        text = stringResource(R.string.settings_match_stays_live),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnGold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            // Player Profile Card (offline-safe Photo Picker + editable display name)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = BnSurface,
                border = BorderStroke(1.dp, BnBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.profile_section_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = BnGold,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    onClearProfileError()
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("profile_avatar_picker"),
                        ) {
                            PlayerAvatar(
                                displayName = draftName.ifBlank { profile.safeDisplayName() },
                                ringColor = SeatColors[profile.preferredColorIndex.mod(SeatColors.size)],
                                avatarBitmap = avatarBitmap,
                                styleIndex = profile.avatarStyleIndex,
                                frameStyle = profile.frameStyle,
                                size = 64.dp,
                                contentDescription = stringResource(R.string.profile_avatar_desc),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(BnGold)
                                    .border(2.dp, BnSurface, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.profile_edit_avatar_desc),
                                    tint = BnBackground,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = draftName,
                                onValueChange = { draftName = it.take(16) },
                                singleLine = true,
                                label = { Text(stringResource(R.string.profile_display_name)) },
                                placeholder = { Text(stringResource(R.string.profile_name_hint)) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        onUpdateProfileName(draftName)
                                        nameSavedFlash = true
                                        focusManager.clearFocus()
                                    },
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = BnTextPrimary,
                                    unfocusedTextColor = BnTextPrimary,
                                    focusedBorderColor = BnGold,
                                    unfocusedBorderColor = BnBorder,
                                    focusedLabelColor = BnGold,
                                    unfocusedLabelColor = BnTextSecondary,
                                    cursorColor = BnGold,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_name_input"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                onClearProfileError()
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("profile_change_photo_button"),
                        ) {
                            Text(stringResource(R.string.profile_change_photo), color = BnGold)
                        }

                        if (avatarBitmap != null) {
                            TextButton(
                                onClick = onRemovePhoto,
                                modifier = Modifier.testTag("profile_remove_photo_button"),
                            ) {
                                Text(stringResource(R.string.profile_remove_photo), color = SeatCoral)
                            }
                        } else {
                            TextButton(
                                onClick = onCycleAvatarStyle,
                                modifier = Modifier.testTag("profile_style_button"),
                            ) {
                                Text(stringResource(R.string.profile_avatar_style), color = BnTextSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        TextButton(
                            enabled = draftName.trim().isNotEmpty(),
                            onClick = {
                                onUpdateProfileName(draftName)
                                nameSavedFlash = true
                                focusManager.clearFocus()
                            },
                            modifier = Modifier.testTag("profile_save_name_button"),
                        ) {
                            Text(
                                text = if (nameSavedFlash) stringResource(R.string.profile_saved) else stringResource(R.string.save),
                                color = if (draftName.trim().isNotEmpty()) BnGold else BnTextSecondary,
                            )
                        }
                    }

                    if (profileError != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = profileError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SeatCoral,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    AvatarFrameSelector(
                        selected = profile.frameStyle,
                        onSelect = onSelectFrameStyle,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            SettingToggleRow(
                icon = if (settings.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                title = stringResource(R.string.setting_sound),
                value = if (settings.soundEnabled) onLabel else offLabel,
                active = settings.soundEnabled,
                onClick = onToggleSound,
                modifier = Modifier.testTag("setting_sound"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            VolumeSliderRow(
                volumePercent = settings.volumePercent,
                soundEnabled = settings.soundEnabled,
                onVolumeChange = onVolumeChange,
                onPreviewTick = onPreviewVolumeTick,
            )
            Spacer(modifier = Modifier.height(12.dp))

            SettingToggleRow(
                icon = Icons.Rounded.Vibration,
                title = stringResource(R.string.setting_vibration),
                value = if (settings.vibrationEnabled) onLabel else offLabel,
                active = settings.vibrationEnabled,
                onClick = onToggleVibration,
                modifier = Modifier.testTag("setting_vibration"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            SettingToggleRow(
                icon = Icons.Rounded.SwapVert,
                title = stringResource(R.string.setting_face_to_face),
                value = if (settings.faceToFaceEnabled) onLabel else offLabel,
                active = settings.faceToFaceEnabled,
                onClick = onToggleFaceToFace,
                modifier = Modifier.testTag("setting_face_to_face"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            SettingToggleRow(
                icon = Icons.Rounded.Lightbulb,
                title = stringResource(R.string.setting_move_hints),
                value = if (settings.moveHintsEnabled) onLabel else offLabel,
                active = settings.moveHintsEnabled,
                onClick = onToggleMoveHints,
                modifier = Modifier.testTag("setting_move_hints"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            SettingToggleRow(
                icon = Icons.Rounded.Category,
                title = stringResource(R.string.setting_color_blind),
                value = if (settings.colorBlindMarksEnabled) onLabel else offLabel,
                active = settings.colorBlindMarksEnabled,
                onClick = onToggleColorBlind,
                modifier = Modifier.testTag("setting_color_blind"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            SettingToggleRow(
                icon = Icons.Rounded.BatterySaver,
                title = stringResource(R.string.battery_saver_title),
                value = if (settings.batterySaverEnabled) onLabel else offLabel,
                active = settings.batterySaverEnabled,
                onClick = onToggleBatterySaver,
                modifier = Modifier.testTag("setting_battery_saver"),
            )
            Spacer(modifier = Modifier.height(16.dp))

            ThemesAndStylesSection(
                settings = settings,
                stats = stats,
                onSelectBoardTheme = onSelectBoardTheme,
                onSelectDiceStyle = onSelectDiceStyle,
                onSelectChessPieceSet = onSelectChessPieceSet,
            )
            Spacer(modifier = Modifier.height(16.dp))

            MatchStatsSection(stats = stats)
            Spacer(modifier = Modifier.height(16.dp))

            AchievementsSection(stats = stats)
            Spacer(modifier = Modifier.height(16.dp))

            MatchHistorySection(
                replays = replays,
                onOpenReplay = onOpenReplay,
            )

            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = BnBorder,
            )
            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
                    .testTag("settings_about_section"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.about_section_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = BnTextSecondary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_version_format, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = BnTextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.developer_credit),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        letterSpacing = 0.2.sp,
                    ),
                    color = BnTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("settings_developer_credit"),
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(shape)
            .background(BnSurface)
            .border(1.dp, if (active) BnGold.copy(alpha = 0.35f) else BnBorder, shape)
            .clickable(
                enabled = true,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = BnGold.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OptionIconTile(
            icon = icon,
            selected = active,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = BnTextPrimary,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) BnGold else BnTextSecondary,
        )
    }
}
