package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.multiplayer.session.AfkPromptState
import com.example.multiplayer.session.ConnectionStatus
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.PlayerAvatar
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatEmerald

/** Tiny subtle connection status dot for active multiplayer top utility bars. */
@Composable
fun ConnectionStatusDot(
    status: ConnectionStatus,
    modifier: Modifier = Modifier,
) {
    val dotColor = when (status) {
        ConnectionStatus.CONNECTED -> SeatEmerald
        ConnectionStatus.SYNCING -> BnGold
        ConnectionStatus.DISCONNECTED -> SeatCoral
    }
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(dotColor)
            .border(1.dp, BnBackground.copy(alpha = 0.7f), CircleShape)
            .testTag("mp_connection_status_dot"),
    )
}

@Composable
fun WaitingForHostPill(
    visible: Boolean,
    text: String,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(BnSurfaceElevated)
                .border(1.dp, BnGold.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp)
                .testTag("waiting_for_host_pill"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Sync,
                contentDescription = null,
                tint = BnGold,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = BnTextPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun HostSyncDelayedBanner(
    visible: Boolean,
    onRetry: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(BnSurfaceElevated)
                .border(1.dp, BnGold.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("sync_delayed_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.mp_sync_delayed),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = BnTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("sync_delayed_retry_btn"),
                ) {
                    Text(stringResource(R.string.nearby_retry), color = BnGold, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = onLeave,
                    modifier = Modifier.testTag("sync_delayed_leave_btn"),
                ) {
                    Text(stringResource(R.string.mp_leave), color = SeatCoral, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun ReconnectingPill(
    secondsLeft: Int?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = secondsLeft != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val sec = secondsLeft ?: 0
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(BnSurfaceElevated)
                .border(1.dp, BnGold.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .testTag("reconnecting_pill"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = BnGold,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.mp_reconnecting, sec),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = BnTextPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun AfkTakeoverBanner(
    prompt: AfkPromptState?,
    isHost: Boolean,
    onHandToComputer: () -> Unit,
    onWait: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = prompt != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val current = prompt ?: return@AnimatedVisibility
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(BnSurfaceElevated)
                .border(1.dp, SeatCoral.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("afk_takeover_banner"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.SmartToy,
                    contentDescription = null,
                    tint = BnGold,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.mp_afk_banner, current.playerName),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isHost) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onHandToComputer,
                        modifier = Modifier.testTag("afk_handover_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.mp_hand_to_computer),
                            color = BnGold,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(
                        onClick = onWait,
                        modifier = Modifier.testTag("afk_wait_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.mp_wait),
                            color = BnTextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HostDisconnectedDialog(
    visible: Boolean,
    onReturnHome: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onReturnHome,
        containerColor = BnSurface,
        title = {
            Text(
                text = stringResource(R.string.mp_host_disconnected_title),
                color = BnTextPrimary,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.mp_host_disconnected_body),
                color = BnTextSecondary,
            )
        },
        confirmButton = {
            GoldPrimaryButton(
                label = stringResource(R.string.mp_return_home),
                onClick = onReturnHome,
                modifier = Modifier.testTag("host_disconnected_home_button"),
            )
        },
    )
}

@Composable
fun QuickProfileEditDialog(
    visible: Boolean,
    currentName: String,
    avatarBitmap: Bitmap?,
    styleIndex: Int,
    onDismiss: () -> Unit,
    onSaveName: (String) -> Unit,
    onPickPhoto: () -> Unit,
) {
    if (!visible) return
    var draftName by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BnSurface,
        title = {
            Text(
                text = stringResource(R.string.profile_section_title),
                color = BnTextPrimary,
            )
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    PlayerAvatar(
                        displayName = draftName.ifBlank { currentName },
                        ringColor = BnGold,
                        avatarBitmap = avatarBitmap,
                        styleIndex = styleIndex,
                        size = 64.dp,
                        contentDescription = stringResource(R.string.profile_avatar_desc),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = onPickPhoto,
                    modifier = Modifier.testTag("quick_profile_photo_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = BnGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.profile_change_photo),
                        color = BnGold,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 16) draftName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.profile_display_name)) },
                    placeholder = { Text(stringResource(R.string.profile_name_hint)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BnGold,
                        unfocusedBorderColor = BnBorder,
                        focusedTextColor = BnTextPrimary,
                        unfocusedTextColor = BnTextPrimary,
                        focusedContainerColor = BnBackground,
                        unfocusedContainerColor = BnBackground,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_profile_name_input"),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = BnTextSecondary)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = draftName.trim().take(16)
                    if (trimmed.isNotEmpty()) onSaveName(trimmed)
                    onDismiss()
                },
                modifier = Modifier.testTag("quick_profile_save_button"),
            ) {
                Text(stringResource(R.string.save), color = BnGold, fontWeight = FontWeight.Bold)
            }
        },
    )
}
