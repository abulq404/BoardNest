package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.multiplayer.session.ActiveReactionBanner
import com.example.multiplayer.session.QuickReaction
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import kotlinx.coroutines.delay

/**
 * #6 Active seat breathing pulsing dot beside player name.
 * Suppressed into a crisp static dot under Battery Saver / reduced motion.
 */
@Composable
fun ActiveTurnDot(
    seatColor: Color,
    isActive: Boolean,
    batterySaverEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (!isActive) return
    val reducedMotion = rememberReducedMotion() || batterySaverEnabled
    val alpha = if (reducedMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "active_turn_dot")
        val a by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot_alpha",
        )
        a
    }
    Box(
        modifier = modifier
            .size(7.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(seatColor),
    )
}

/**
 * #6 Returns an animated glow border alpha for active player pods.
 */
@Composable
fun rememberActivePodGlowAlpha(
    isActive: Boolean,
    batterySaverEnabled: Boolean = false,
): Float {
    if (!isActive) return 0f
    val reducedMotion = rememberReducedMotion() || batterySaverEnabled
    if (reducedMotion) return 0.72f
    val transition = rememberInfiniteTransition(label = "active_pod_glow")
    val alpha by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow_alpha",
    )
    return alpha
}

/**
 * #4 Subtle bottom-edge glow + 1.2s "Your turn" pill when control passes to the local player.
 */
@Composable
fun YourTurnAlertOverlay(
    turnAlertToken: Long,
    accentColor: Color,
    batterySaverEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(turnAlertToken) {
        if (turnAlertToken > 0L) {
            visible = true
            delay(1200L)
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
        exit = fadeOut(tween(240)) + slideOutVertically(tween(240)) { it / 2 },
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (batterySaverEnabled) {
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                    } else {
                        Brush.verticalGradient(
                            listOf(Color.Transparent, accentColor.copy(alpha = 0.16f)),
                        )
                    },
                )
                .padding(bottom = 14.dp, top = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = BnSurfaceElevated,
                border = BorderStroke(1.25.dp, accentColor.copy(alpha = 0.85f)),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("your_turn_alert_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                    Text(
                        text = stringResource(R.string.your_turn_alert),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = BnTextPrimary,
                    )
                }
            }
        }
    }
}

/**
 * #5 Calm "<Name>'s turn" pill shown cleanly during opponent turns.
 */
@Composable
fun CalmOpponentTurnPill(
    opponentName: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = BnSurface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier.testTag("opponent_turn_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.85f)),
            )
            Text(
                text = stringResource(R.string.opponent_turn_pill, opponentName),
                style = MaterialTheme.typography.labelMedium,
                color = BnTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * #9 Monochrome speech-bubble button for the Bluetooth game top bar.
 */
@Composable
fun ReactionButton(
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("bt_reaction_toggle_button"),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (expanded) BnSurfaceElevated else Color(0xFF141D26))
                .border(1.dp, if (expanded) BnGold else Color(0xFF26323E), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ChatBubbleOutline,
                contentDescription = stringResource(R.string.quick_reactions),
                tint = if (expanded) BnGold else Color(0xFF6E7B88),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * #9 Clean 4-chip reaction strip (zero emojis).
 */
@Composable
fun QuickReactionStrip(
    visible: Boolean,
    onSend: (QuickReaction) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + scaleIn(tween(160), initialScale = 0.94f),
        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.94f),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = BnSurfaceElevated,
            border = BorderStroke(1.dp, BnBorder),
            shadowElevation = 6.dp,
            modifier = Modifier.testTag("bt_reaction_strip"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickReaction.entries.forEach { reaction ->
                    val label = reaction.label
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = BnBackground,
                        border = BorderStroke(1.dp, BnBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSend(reaction) }
                            .testTag("reaction_chip_${reaction.name.lowercase()}"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BnTextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * #9 Crisp 2.2s popup bubble showing the sender's quick reaction text (zero emojis).
 */
@Composable
fun ReactionPopupBubble(
    banner: ActiveReactionBanner?,
    senderName: String = "",
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = banner != null,
        enter = fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.85f),
        exit = fadeOut(tween(200)) + scaleOut(tween(180), targetScale = 0.9f),
        modifier = modifier,
    ) {
        if (banner != null) {
            val reactionText = banner.reaction.label
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BnSurfaceElevated,
                border = BorderStroke(1.dp, BnGold.copy(alpha = 0.75f)),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("reaction_popup_bubble"),
            ) {
                Text(
                    text = if (senderName.isNotBlank()) "$senderName: $reactionText" else reactionText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    ),
                    color = BnGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * #7 & #8 Final-board win reveal bottom banner with WinReason + gold "See Result" button.
 */
@Composable
fun FinalBoardWinBanner(
    headline: String,
    winReason: String,
    accentColor: Color,
    onSeeResult: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BnSurfaceElevated,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("final_board_win_banner"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = headline,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = BnGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (winReason.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = winReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = BnTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            GoldPrimaryButton(
                label = stringResource(R.string.see_result),
                onClick = onSeeResult,
                modifier = Modifier.testTag("see_result_button"),
            )
        }
    }
}
