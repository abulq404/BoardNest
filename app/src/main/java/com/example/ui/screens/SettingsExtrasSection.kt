package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.engine.GameId
import com.example.data.AchievementEvaluator
import com.example.data.AchievementId
import com.example.data.AppSettings
import com.example.data.AvatarFrameStyle
import com.example.data.BoardThemeId
import com.example.data.ChessPieceSetId
import com.example.data.DiceStyleId
import com.example.data.MatchReplayRecord
import com.example.data.StatsAndRivalry
import com.example.data.StatsState
import com.example.data.ThemeUnlockManager
import com.example.ui.components.GameArtworkIcon
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextDisabled
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary

@Composable
fun AvatarFrameSelector(
    selected: AvatarFrameStyle,
    onSelect: (AvatarFrameStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.avatar_frame_title),
            style = MaterialTheme.typography.labelMedium,
            color = BnTextSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AvatarFrameStyle.entries.forEach { style ->
                val isSelected = style == selected
                val swatchColor = when (style) {
                    AvatarFrameStyle.CLASSIC_GOLD -> Color(0xFFE2BE78)
                    AvatarFrameStyle.SLATE_SILVER -> Color(0xFF9BA7B4)
                    AvatarFrameStyle.SEAT_COLOR -> Color(0xFFE06C65)
                }
                val label = style.displayName
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) BnBackground else BnSurface,
                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) BnGold else BnBorder),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(style) }
                        .testTag("avatar_frame_${style.name.lowercase()}"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .border(2.5.dp, swatchColor, CircleShape),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) BnGold else BnTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VolumeSliderRow(
    volumePercent: Int,
    soundEnabled: Boolean,
    onVolumeChange: (Int) -> Unit,
    onPreviewTick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var localVal by remember(volumePercent) { mutableFloatStateOf(volumePercent.toFloat()) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnBorder),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (soundEnabled) 1f else 0.45f)
            .testTag("setting_volume_slider_card"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = if (soundEnabled) BnGold else BnTextDisabled,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.sound_volume_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = BnTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${localVal.toInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (soundEnabled) BnGold else BnTextSecondary,
                )
            }
            Slider(
                value = localVal,
                onValueChange = {
                    localVal = it
                    onVolumeChange(it.toInt())
                },
                onValueChangeFinished = {
                    if (soundEnabled) onPreviewTick()
                },
                enabled = soundEnabled,
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = BnGold,
                    activeTrackColor = BnGold,
                    inactiveTrackColor = BnBorder,
                ),
                modifier = Modifier.testTag("setting_volume_slider"),
            )
        }
    }
}

@Composable
fun ThemesAndStylesSection(
    settings: AppSettings,
    stats: StatsState,
    onSelectBoardTheme: (BoardThemeId) -> Unit,
    onSelectDiceStyle: (DiceStyleId) -> Unit,
    onSelectChessPieceSet: (ChessPieceSetId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalWins = remember(stats) { ThemeUnlockManager.totalWins(stats.records) }
    val ludoWins = remember(stats) { ThemeUnlockManager.winsForGame(stats.records, GameId.LUDO) }
    val chessWins = remember(stats) { ThemeUnlockManager.winsForGame(stats.records, GameId.CHESS) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("themes_and_styles_section"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = BnGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.themes_and_styles_title),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BnGold,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.board_theme_label),
                style = MaterialTheme.typography.labelSmall,
                color = BnTextSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BoardThemeId.entries.forEach { theme ->
                    val unlocked = theme.isUnlocked(totalWins)
                    val selected = settings.boardTheme == theme
                    val swatch = when (theme) {
                        BoardThemeId.CLASSIC_WOOD -> Color(0xFF7B5738)
                        BoardThemeId.ROYAL_NAVY -> Color(0xFF28435E)
                        BoardThemeId.OBSIDIAN_MARBLE -> Color(0xFF2B3036)
                    }
                    UnlockableStyleChip(
                        label = theme.displayName,
                        unlockHint = "Win ${theme.requiredTotalWins} matches to unlock",
                        swatchColor = swatch,
                        selected = selected,
                        unlocked = unlocked,
                        onClick = { if (unlocked) onSelectBoardTheme(theme) },
                        modifier = Modifier.weight(1f).testTag("board_theme_${theme.name.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, tint = BnTextSecondary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.dice_style_label), style = MaterialTheme.typography.labelSmall, color = BnTextSecondary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    DiceStyleId.entries.forEach { dice ->
                        val unlocked = dice.isUnlocked(ludoWins)
                        UnlockableStyleChip(
                            label = dice.displayName,
                            unlockHint = "Win ${dice.requiredLudoWins} Ludo",
                            swatchColor = if (dice == DiceStyleId.MIDNIGHT_GOLD) Color(0xFF1A222B) else Color(0xFFEBE5D8),
                            selected = settings.diceStyle == dice,
                            unlocked = unlocked,
                            onClick = { if (unlocked) onSelectDiceStyle(dice) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("dice_style_${dice.name.lowercase()}"),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = BnTextSecondary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.chess_set_label), style = MaterialTheme.typography.labelSmall, color = BnTextSecondary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    ChessPieceSetId.entries.forEach { set ->
                        val unlocked = set.isUnlocked(chessWins)
                        UnlockableStyleChip(
                            label = set.displayName,
                            unlockHint = "Win ${set.requiredChessWins} Chess",
                            swatchColor = if (set == ChessPieceSetId.MINIMAL) Color(0xFF9BA7B4) else Color(0xFFD9C3A3),
                            selected = settings.chessPieceSet == set,
                            unlocked = unlocked,
                            onClick = { if (unlocked) onSelectChessPieceSet(set) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("chess_set_${set.name.lowercase()}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnlockableStyleChip(
    label: String,
    unlockHint: String,
    swatchColor: Color,
    selected: Boolean,
    unlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BnBackground else BnSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) BnGold else BnBorder,
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (unlocked) 1f else 0.6f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = unlocked, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (unlocked) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(1.dp, BnGold.copy(alpha = if (selected) 0.9f else 0.35f), CircleShape),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = unlockHint,
                    tint = BnTextDisabled,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (selected) BnGold else if (unlocked) BnTextPrimary else BnTextDisabled,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!unlocked) {
                Text(
                    text = unlockHint,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = BnTextDisabled,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MatchStatsSection(
    stats: StatsState,
    modifier: Modifier = Modifier,
) {
    val agg = remember(stats) { StatsAndRivalry.computeAggregate(stats.records) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("match_stats_section"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = BnGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.stats_title),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BnGold,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniStatCell(stringResource(R.string.stats_played), agg.played.toString(), Modifier.weight(1f))
                MiniStatCell(stringResource(R.string.stats_won), agg.won.toString(), Modifier.weight(1f))
                MiniStatCell(stringResource(R.string.stats_lost), agg.lost.toString(), Modifier.weight(1f))
                MiniStatCell(stringResource(R.string.stats_draw), agg.draw.toString(), Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniStatCell(stringResource(R.string.stats_streak), agg.currentStreak.toString(), Modifier.weight(1f))
                MiniStatCell(stringResource(R.string.stats_best_streak), agg.bestStreak.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MiniStatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(BnBackground)
            .border(1.dp, BnBorder, RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = BnTextPrimary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = BnTextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
fun AchievementsSection(
    stats: StatsState,
    modifier: Modifier = Modifier,
) {
    val evaluation = remember(stats) {
        AchievementEvaluator.evaluate(
            records = stats.records,
            previouslyUnlocked = stats.unlockedAchievements,
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("achievements_section"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = BnGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.achievements_title),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BnGold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = evaluation.allRounderProgressLabel(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = BnTextSecondary,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            val badges = AchievementId.entries
            badges.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { badge ->
                        val unlocked = badge in evaluation.unlocked
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (unlocked) BnBackground else BnSurface,
                            border = BorderStroke(1.dp, if (unlocked) BnGold.copy(alpha = 0.65f) else BnBorder),
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (unlocked) 1f else 0.55f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (unlocked) Icons.Rounded.EmojiEvents else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (unlocked) BnGold else BnTextDisabled,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = badge.title,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (unlocked) BnGold else BnTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = badge.description,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = BnTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MatchHistorySection(
    replays: List<MatchReplayRecord>,
    onOpenReplay: (MatchReplayRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (replays.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("match_history_section"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = BnGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.match_history_title),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BnGold,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            replays.forEach { rec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BnBackground)
                        .border(1.dp, BnBorder, RoundedCornerShape(12.dp))
                        .clickable { onOpenReplay(rec) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GameArtworkIcon(gameId = rec.gameId, size = 30.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${rec.player0Name} vs ${rec.player1Name}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BnTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${rec.outcomeSummary} · ${rec.totalMoves} moves",
                            style = MaterialTheme.typography.labelSmall,
                            color = BnTextSecondary,
                            maxLines = 1,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.PlayCircleOutline,
                        contentDescription = stringResource(R.string.replay_button),
                        tint = BnGold,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
