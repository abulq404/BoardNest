package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.GameId
import com.example.data.PlayerProfile
import com.example.multiplayer.protocol.LobbyRulesDto
import com.example.multiplayer.protocol.LobbySeatDto
import com.example.multiplayer.protocol.SeatRole
import com.example.multiplayer.session.AvatarBitmapDecoder
import com.example.multiplayer.session.LobbyUiState
import com.example.multiplayer.transport.QrCodeUtil
import com.example.ui.components.BnCardGradient
import com.example.ui.components.GameArtworkIcon
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.cardTopHighlight
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatEmerald
import kotlinx.coroutines.delay

@Composable
fun LobbyScreen(
    lobby: LobbyUiState,
    profile: PlayerProfile,
    localAvatarBitmap: Bitmap?,
    onLeaveConfirmed: () -> Unit,
    onAddComputer: () -> Unit,
    onRemoveSeat: (Int) -> Unit,
    onToggleReady: () -> Unit,
    onUpdateRules: (LobbyRulesDto) -> Unit,
    onStartMatch: () -> Unit,
    onUpdateProfileName: (String) -> Unit,
    onPhotoPicked: (android.net.Uri) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onPhotoPicked(uri) }

    BackHandler { showLeaveDialog = true }

    val anyGuestReady = lobby.seats.any { it.role == SeatRole.GUEST && it.isReady }
    val hasOpenSeat = lobby.seats.any { it.role == SeatRole.OPEN }
    val roomHeader = stringResource(R.string.nearby_room_label, lobby.roomCode.ifBlank { "----" })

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
        ) {
            ScreenHeader(
                title = roomHeader,
                onBack = { showLeaveDialog = true },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GameArtworkIcon(gameId = lobby.gameId, size = 34.dp)
                        SettingsGearButton(
                            onClick = onOpenSettings,
                            tag = "lobby_settings_icon_button",
                        )
                    }
                },
            )

            // Seat cards (2 or 4)
            lobby.seats.forEach { seat ->
                val isLocalSeat = seat.peerId == lobby.localPeerId
                LobbySeatCard(
                    seat = seat,
                    isLocalSeat = isLocalSeat,
                    localAvatarBitmap = if (isLocalSeat) localAvatarBitmap else null,
                    canKick = lobby.isHost && !isLocalSeat && seat.role != SeatRole.OPEN && seat.role != SeatRole.HOST,
                    onClick = { if (isLocalSeat) showProfileDialog = true },
                    onRemove = { onRemoveSeat(seat.seatIndex) },
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (lobby.isHost && hasOpenSeat) {
                TextButton(
                    onClick = onAddComputer,
                    modifier = Modifier.testTag("lobby_add_computer"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SmartToy,
                        contentDescription = null,
                        tint = BnGold,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.lobby_add_computer),
                        color = BnGold,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            val deepLink = lobby.joinDeepLinkUri
            if (lobby.isHost && !deepLink.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                HostQrShareCard(
                    deepLinkUri = deepLink,
                    roomCode = lobby.roomCode,
                    secretJoinCode = lobby.secretJoinCode,
                    hostIp = lobby.hostIp,
                )
            } else if (lobby.isHost && lobby.matchMode == com.example.core.engine.MatchMode.BLUETOOTH) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.nearby_bt_host_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = BnGold,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            RulesSection(
                gameId = lobby.gameId,
                rules = lobby.rules,
                editable = lobby.isHost && !anyGuestReady,
                onUpdateRules = onUpdateRules,
            )

            if (lobby.isHost && !lobby.canStart) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.lobby_waiting_for_players),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BnTextSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Column(modifier = Modifier.widthIn(max = 520.dp)) {
            if (lobby.isHost) {
                GoldPrimaryButton(
                    label = stringResource(R.string.start),
                    enabled = lobby.canStart,
                    onClick = onStartMatch,
                    modifier = Modifier.testTag("lobby_start_button"),
                )
            } else {
                if (lobby.isLocalReady) {
                    GoldOutlinedButton(
                        label = stringResource(R.string.lobby_not_ready_btn),
                        onClick = onToggleReady,
                        modifier = Modifier.testTag("lobby_ready_button"),
                    )
                } else {
                    GoldPrimaryButton(
                        label = stringResource(R.string.lobby_ready_btn),
                        onClick = onToggleReady,
                        modifier = Modifier.testTag("lobby_ready_button"),
                    )
                }
            }
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = BnSurface,
            title = { Text(stringResource(R.string.lobby_leave_title), color = BnTextPrimary) },
            text = { Text(stringResource(R.string.lobby_leave_body), color = BnTextSecondary) },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text(stringResource(R.string.cancel), color = BnTextSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveConfirmed()
                    },
                    modifier = Modifier.testTag("lobby_leave_confirm"),
                ) {
                    Text(stringResource(R.string.lobby_leave_confirm), color = SeatCoral)
                }
            },
        )
    }

    QuickProfileEditDialog(
        visible = showProfileDialog,
        currentName = profile.safeDisplayName(),
        avatarBitmap = localAvatarBitmap,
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
private fun LobbySeatCard(
    seat: LobbySeatDto,
    isLocalSeat: Boolean,
    localAvatarBitmap: Bitmap?,
    canKick: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val ringColor = SeatColors.getOrElse(seat.colorIndex.mod(SeatColors.size)) { BnGold }
    val remoteBitmap = remember(seat.avatarBytesBase64) {
        if (!isLocalSeat) AvatarBitmapDecoder.decodeToImageBitmap(seat.avatarBytesBase64) else null
    }
    val isOpen = seat.role == SeatRole.OPEN
    val shape = RoundedCornerShape(16.dp)
    val badgeText = when (seat.role) {
        SeatRole.HOST -> stringResource(R.string.lobby_role_host)
        SeatRole.COMPUTER -> stringResource(R.string.lobby_role_computer)
        SeatRole.OPEN -> stringResource(R.string.lobby_role_open)
        SeatRole.GUEST -> stringResource(
            if (seat.isReady) R.string.lobby_role_ready else R.string.lobby_role_waiting
        )
    }
    val badgeColor: Color = when {
        seat.role == SeatRole.HOST -> BnGold
        seat.role == SeatRole.GUEST && seat.isReady -> SeatEmerald
        seat.role == SeatRole.COMPUTER -> BnTextSecondary
        else -> BnTextSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(if (isOpen) BnSurface.copy(alpha = 0.55f) else BnSurface)
            .border(
                width = if (isLocalSeat) 1.5.dp else 1.dp,
                color = if (isLocalSeat) ringColor else BnBorder,
                shape = shape,
            )
            .clickable(enabled = isLocalSeat, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("lobby_seat_${seat.seatIndex}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isOpen) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(BnSurfaceElevated)
                    .border(1.dp, BnBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    tint = BnTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else if (remoteBitmap != null) {
            Image(
                bitmap = remoteBitmap,
                contentDescription = seat.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(2.dp, ringColor, CircleShape),
            )
        } else {
            PlayerAvatar(
                displayName = seat.displayName.ifBlank { "P" },
                ringColor = ringColor,
                avatarBitmap = localAvatarBitmap,
                styleIndex = seat.avatarStyleIndex,
                size = 40.dp,
                contentDescription = seat.displayName,
            )
        }

        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = if (isOpen) stringResource(R.string.lobby_role_open) else seat.displayName.ifBlank { "Player" },
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (isOpen) FontWeight.Normal else FontWeight.SemiBold,
            ),
            color = if (isOpen) BnTextSecondary else BnTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = badgeColor,
            maxLines = 1,
        )
        if (canKick) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("lobby_remove_${seat.seatIndex}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.lobby_kick),
                    tint = BnTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun RulesSection(
    gameId: GameId,
    rules: LobbyRulesDto,
    editable: Boolean,
    onUpdateRules: (LobbyRulesDto) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BnSurface)
            .border(1.dp, BnBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Text(
            text = stringResource(R.string.lobby_rules_summary),
            style = MaterialTheme.typography.labelLarge,
            color = BnTextSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            when (gameId) {
                GameId.DOTS_AND_BOXES -> {
                    listOf(4, 5, 6).forEach { size ->
                        val label = "${size}×${size}"
                        FilterChip(
                            selected = rules.dotsBoardSize == size,
                            onClick = { if (editable) onUpdateRules(rules.copy(dotsBoardSize = size)) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BnGold.copy(alpha = 0.2f),
                                selectedLabelColor = BnGold,
                            ),
                        )
                    }
                }
                GameId.LUDO -> {
                    FilterChip(
                        selected = !rules.ludoExitOnOneOrSix,
                        onClick = { if (editable) onUpdateRules(rules.copy(ludoExitOnOneOrSix = false)) },
                        label = { Text(stringResource(R.string.ludo_preset_bd)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BnGold.copy(alpha = 0.2f),
                            selectedLabelColor = BnGold,
                        ),
                    )
                    FilterChip(
                        selected = rules.ludoExitOnOneOrSix,
                        onClick = { if (editable) onUpdateRules(rules.copy(ludoExitOnOneOrSix = true)) },
                        label = { Text(stringResource(R.string.ludo_preset_quick)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BnGold.copy(alpha = 0.2f),
                            selectedLabelColor = BnGold,
                        ),
                    )
                }
                GameId.SHOLO_GUTI -> {
                    FilterChip(
                        selected = !rules.sholoForcedCapture,
                        onClick = { if (editable) onUpdateRules(rules.copy(sholoForcedCapture = false)) },
                        label = { Text(stringResource(R.string.sholo_preset_optional)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BnGold.copy(alpha = 0.2f),
                            selectedLabelColor = BnGold,
                        ),
                    )
                    FilterChip(
                        selected = rules.sholoForcedCapture,
                        onClick = { if (editable) onUpdateRules(rules.copy(sholoForcedCapture = true)) },
                        label = { Text(stringResource(R.string.sholo_preset_forced)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BnGold.copy(alpha = 0.2f),
                            selectedLabelColor = BnGold,
                        ),
                    )
                }
                GameId.CARROM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "CLASSIC" to R.string.carrom_preset_classic,
                                "OFFICIAL_ICF" to R.string.carrom_preset_icf,
                            ).forEach { (preset, labelRes) ->
                                FilterChip(
                                    selected = rules.carromPreset == preset,
                                    onClick = { if (editable) onUpdateRules(rules.copy(carromPreset = preset)) },
                                    label = { Text(stringResource(labelRes)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BnGold.copy(alpha = 0.2f),
                                        selectedLabelColor = BnGold,
                                    ),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "FREESTYLE" to R.string.carrom_preset_freestyle,
                                "DISC_POOL" to R.string.carrom_preset_disc_pool,
                            ).forEach { (preset, labelRes) ->
                                FilterChip(
                                    selected = rules.carromPreset == preset,
                                    onClick = { if (editable) onUpdateRules(rules.copy(carromPreset = preset)) },
                                    label = { Text(stringResource(labelRes)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BnGold.copy(alpha = 0.2f),
                                        selectedLabelColor = BnGold,
                                    ),
                                )
                            }
                        }
                    }
                }
                GameId.CHESS -> {
                    listOf(
                        0 to R.string.chess_clock_untimed,
                        300 to R.string.chess_clock_5,
                        600 to R.string.chess_clock_10,
                        900 to R.string.chess_clock_15,
                    ).forEach { (sec, labelRes) ->
                        FilterChip(
                            selected = rules.chessClockSeconds == sec,
                            onClick = { if (editable) onUpdateRules(rules.copy(chessClockSeconds = sec)) },
                            label = { Text(stringResource(labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BnGold.copy(alpha = 0.2f),
                                selectedLabelColor = BnGold,
                            ),
                        )
                    }
                }
                GameId.TIC_TAC_TOE -> {
                    listOf(
                        "CLASSIC" to R.string.ttt_variant_classic,
                        "TWIST" to R.string.ttt_variant_twist,
                    ).forEach { (variant, labelRes) ->
                        FilterChip(
                            selected = rules.ticTacToeVariant == variant,
                            onClick = { if (editable) onUpdateRules(rules.copy(ticTacToeVariant = variant)) },
                            label = { Text(stringResource(labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BnGold.copy(alpha = 0.2f),
                                selectedLabelColor = BnGold,
                            ),
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun HostQrShareCard(
    deepLinkUri: String,
    roomCode: String,
    secretJoinCode: String?,
    hostIp: String?,
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val qrBitmap = remember(deepLinkUri) {
        QrCodeUtil.generateQrBitmap(deepLinkUri, sizePx = 420)
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400L)
            copied = false
        }
    }

    val copyPayload = when {
        !secretJoinCode.isNullOrBlank() -> secretJoinCode
        !hostIp.isNullOrBlank() -> hostIp
        else -> roomCode
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BnCardGradient)
            .cardTopHighlight(16.dp)
            .border(1.dp, BnGold.copy(alpha = 0.40f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("lobby_qr_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.nearby_join_qr_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = BnGold,
        )
        if (qrBitmap != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .padding(10.dp),
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.nearby_join_qr_title),
                    modifier = Modifier.size(164.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Column {
                    if (!secretJoinCode.isNullOrBlank()) {
                        Text(
                            text = "${stringResource(R.string.nearby_secret_code_label)}: $secretJoinCode",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = BnTextPrimary,
                        )
                    }
                    Text(
                        text = if (!hostIp.isNullOrBlank()) {
                            "${stringResource(R.string.nearby_room_label, roomCode)} · $hostIp"
                        } else {
                            stringResource(R.string.nearby_room_label, roomCode)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = BnTextSecondary,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BnSurfaceElevated)
                    .border(1.dp, BnGold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("BoardNest Code", copyPayload))
                        copied = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("lobby_copy_address_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = if (copied) SeatEmerald else BnGold,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(if (copied) R.string.nearby_copied else R.string.nearby_copy),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (copied) SeatEmerald else BnGold,
                )
            }
        }
    }
}
