package com.example.ui.screens

import android.graphics.Bitmap
import android.provider.Settings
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.data.PlayerProfile
import com.example.multiplayer.session.NearbyPhase
import com.example.multiplayer.session.NearbyUiState
import com.example.multiplayer.transport.DiscoveredRoom
import com.example.multiplayer.transport.NearbyPermissionHelper
import com.example.ui.components.GameArtworkIcon
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SettingsGearButton
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatCoral

@Composable
fun NearbyScreen(
    gameId: GameId,
    matchMode: MatchMode,
    state: NearbyUiState,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onBack: () -> Unit,
    onStartScan: () -> Unit,
    onHostRoom: () -> Unit,
    onJoinRoom: (DiscoveredRoom) -> Unit,
    onCancelConnect: () -> Unit,
    onOpenDebugPreviewLobby: () -> Unit,
    onUpdateProfileName: (String) -> Unit,
    onPhotoPicked: (android.net.Uri) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    var showProfileDialog by remember { mutableStateOf(false) }
    var askedOnce by remember { mutableStateOf(false) }
    var missingPermissions by remember {
        mutableStateOf(NearbyPermissionHelper.missingPermissions(context, matchMode))
    }
    var permissionDeniedForever by remember { mutableStateOf(false) }
    var radioOff by remember { mutableStateOf(false) }

    val animScale = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        } catch (_: Throwable) {
            1f
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onPhotoPicked(uri) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        askedOnce = true
        val stillMissing = NearbyPermissionHelper.missingPermissions(context, matchMode)
        missingPermissions = stillMissing
        if (stillMissing.isEmpty()) {
            permissionDeniedForever = false
            val radioOn = if (matchMode == MatchMode.BLUETOOTH) {
                NearbyPermissionHelper.isBluetoothEnabled(context)
            } else {
                NearbyPermissionHelper.isWifiEnabled(context)
            }
            radioOff = !radioOn
            if (radioOn) onStartScan()
        } else if (results.values.any { !it }) {
            permissionDeniedForever = true
        }
    }

    LaunchedEffect(matchMode, gameId) {
        val missing = NearbyPermissionHelper.missingPermissions(context, matchMode)
        missingPermissions = missing
        if (missing.isEmpty()) {
            val radioOn = if (matchMode == MatchMode.BLUETOOTH) {
                NearbyPermissionHelper.isBluetoothEnabled(context)
            } else {
                NearbyPermissionHelper.isWifiEnabled(context)
            }
            radioOff = !radioOn
            if (radioOn && state.phase == NearbyPhase.IDLE) {
                onStartScan()
            }
        }
    }

    BackHandler(onBack = onBack)

    val subtitle = if (matchMode == MatchMode.BLUETOOTH) {
        stringResource(R.string.nearby_subtitle_bt)
    } else {
        stringResource(R.string.nearby_subtitle_wifi)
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
                .weight(1f)
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenHeader(
                title = stringResource(R.string.nearby_title),
                onBack = onBack,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GameArtworkIcon(gameId = gameId, size = 34.dp)
                        SettingsGearButton(
                            onClick = onOpenSettings,
                            tag = "nearby_settings_icon_button",
                        )
                    }
                },
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = BnTextSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Tappable local profile chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BnSurface)
                    .border(1.dp, BnBorder, RoundedCornerShape(14.dp))
                    .clickable { showProfileDialog = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("nearby_profile_chip"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerAvatar(
                    displayName = profile.safeDisplayName(),
                    ringColor = SeatColors.getOrElse(profile.preferredColorIndex.mod(SeatColors.size)) { BnGold },
                    avatarBitmap = avatarBitmap,
                    styleIndex = profile.avatarStyleIndex,
                    size = 38.dp,
                    contentDescription = stringResource(R.string.profile_avatar_desc),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = profile.safeDisplayName(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.edit_name_title),
                    tint = BnTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            if (state.usingLocalWifiFallback) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BnSurfaceElevated)
                        .border(1.dp, BnGold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = BnGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.nearby_local_wifi_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = BnTextPrimary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            when {
                missingPermissions.isNotEmpty() -> {
                    NearbyStateCard(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.nearby_permission_title),
                        body = stringResource(
                            if (permissionDeniedForever && askedOnce) {
                                R.string.nearby_permission_denied_body
                            } else {
                                R.string.nearby_permission_body
                            }
                        ),
                        actionLabel = stringResource(
                            if (permissionDeniedForever && askedOnce) {
                                R.string.nearby_open_settings
                            } else {
                                R.string.nearby_allow
                            }
                        ),
                        onAction = {
                            if (permissionDeniedForever && askedOnce) {
                                context.startActivity(NearbyPermissionHelper.openAppSettingsIntent(context))
                            } else {
                                permLauncher.launch(missingPermissions.toTypedArray())
                            }
                        },
                    )
                }

                radioOff -> {
                    val isBt = matchMode == MatchMode.BLUETOOTH
                    NearbyStateCard(
                        icon = if (isBt) Icons.Rounded.BluetoothDisabled else Icons.Rounded.WifiOff,
                        title = stringResource(if (isBt) R.string.nearby_bt_off_title else R.string.nearby_wifi_off_title),
                        body = stringResource(if (isBt) R.string.nearby_bt_off_body else R.string.nearby_wifi_off_body),
                        actionLabel = stringResource(if (isBt) R.string.nearby_turn_on_bt else R.string.nearby_turn_on_wifi),
                        onAction = {
                            val intent = if (isBt) {
                                NearbyPermissionHelper.openBluetoothSettingsIntent()
                            } else {
                                NearbyPermissionHelper.openWifiSettingsIntent()
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    )
                }

                state.phase == NearbyPhase.CONNECTING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(BnSurface)
                            .border(1.dp, BnGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            color = BnGold,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(
                                R.string.nearby_connecting,
                                state.connectingRoom?.hostName ?: stringResource(R.string.nearby_title),
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = BnTextPrimary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            onClick = onCancelConnect,
                            modifier = Modifier.testTag("nearby_cancel_connect"),
                        ) {
                            Text(stringResource(R.string.cancel), color = BnGold)
                        }
                    }
                }

                else -> {
                    // Concentric animated radar matching the BoardNest mockup
                    RadarGraphic(animate = animScale > 0f && state.phase == NearbyPhase.SCANNING)
                    Spacer(modifier = Modifier.height(10.dp))

                    if (state.errorMessage != null) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SeatCoral,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }

                    if (state.rooms.isNotEmpty()) {
                        state.rooms.forEach { room ->
                            DiscoveredRoomCard(
                                room = room,
                                onJoin = { onJoinRoom(room) },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    } else if (state.scanTimedOut || state.phase == NearbyPhase.EMPTY_SCAN) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(BnSurface)
                                .border(1.dp, BnBorder, RoundedCornerShape(16.dp))
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.nearby_empty_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = BnTextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.nearby_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = BnTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            TextButton(
                                onClick = onStartScan,
                                modifier = Modifier.testTag("nearby_scan_again"),
                            ) {
                                Text(stringResource(R.string.nearby_scan_again), color = BnGold)
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.nearby_scanning),
                            style = MaterialTheme.typography.bodyMedium,
                            color = BnTextSecondary,
                        )
                    }
                }
            }

            if (BuildConfig.DEBUG && !state.playServicesAvailable) {
                Spacer(modifier = Modifier.height(14.dp))
                TextButton(
                    onClick = onOpenDebugPreviewLobby,
                    modifier = Modifier.testTag("nearby_preview_lobby"),
                ) {
                    Text(
                        text = stringResource(R.string.nearby_preview_lobby),
                        color = BnTextSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Column(modifier = Modifier.widthIn(max = 520.dp)) {
            GoldOutlinedButton(
                label = stringResource(R.string.nearby_host_game),
                onClick = {
                    if (missingPermissions.isNotEmpty()) {
                        permLauncher.launch(missingPermissions.toTypedArray())
                    } else {
                        onHostRoom()
                    }
                },
                modifier = Modifier.testTag("nearby_host_button"),
            )
        }
    }

    QuickProfileEditDialog(
        visible = showProfileDialog,
        currentName = profile.safeDisplayName(),
        avatarBitmap = avatarBitmap,
        styleIndex = profile.avatarStyleIndex,
        onDismiss = { showProfileDialog = false },
        onSaveName = onUpdateProfileName,
        onPickPhoto = {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
    )
}

@Composable
private fun RadarGraphic(animate: Boolean) {
    val pulse = if (animate) {
        val transition = rememberInfiniteTransition(label = "radar")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "radar_pulse",
        ).value
    } else {
        0.5f
    }

    Canvas(
        modifier = Modifier
            .size(164.dp)
            .testTag("nearby_radar"),
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f - 6f

        val ringRadii = listOf(0.32f, 0.56f, 0.78f, 1.0f)
        ringRadii.forEach { frac ->
            drawCircle(
                color = BnBorder,
                radius = maxR * frac,
                center = center,
                style = Stroke(width = 2f),
            )
        }

        if (animate) {
            val activeR = maxR * (0.18f + 0.82f * pulse)
            drawCircle(
                color = BnGold.copy(alpha = (1f - pulse) * 0.55f),
                radius = activeR,
                center = center,
                style = Stroke(width = 3.5f),
            )
        }

        drawCircle(
            color = BnGold.copy(alpha = 0.20f),
            radius = maxR * 0.19f,
            center = center,
        )
        drawCircle(
            color = BnGold,
            radius = maxR * 0.085f,
            center = center,
        )
    }
}

@Composable
private fun DiscoveredRoomCard(
    room: DiscoveredRoom,
    onJoin: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(BnSurface)
            .border(1.dp, BnBorder, shape)
            .clickable(onClick = onJoin)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("room_card_${room.roomCode}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(
            displayName = room.hostName,
            ringColor = SeatColors.getOrElse(room.hostColorIndex.mod(SeatColors.size)) { BnGold },
            styleIndex = room.hostAvatarStyle,
            size = 40.dp,
            contentDescription = room.hostName,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = room.hostName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = BnTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.nearby_room_label, room.roomCode),
                style = MaterialTheme.typography.bodySmall,
                color = BnTextSecondary,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.nearby_join),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = BnGold,
        )
    }
}

@Composable
private fun NearbyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BnSurface)
            .border(1.dp, BnBorder, RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BnGold,
            modifier = Modifier.size(34.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = BnTextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = BnTextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        GoldPrimaryButton(
            label = actionLabel,
            onClick = onAction,
            modifier = Modifier.testTag("nearby_state_action"),
        )
    }
}
