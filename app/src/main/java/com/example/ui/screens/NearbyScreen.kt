package com.example.ui.screens

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.data.PlayerProfile
import com.example.multiplayer.session.NearbyPhase
import com.example.multiplayer.session.NearbyTab
import com.example.multiplayer.session.NearbyUiState
import com.example.multiplayer.transport.BluetoothDeviceFilter
import com.example.multiplayer.transport.ErrorAction
import com.example.multiplayer.transport.NearbyPermissionHelper
import com.example.multiplayer.transport.PairedBluetoothDeviceInfo
import com.example.ui.components.GameArtworkIcon
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SettingsGearButton
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextDisabled
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatEmerald
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField

/**
 * Clean Bluetooth-only offline multiplayer setup screen (100% zero internet, zero Wi-Fi/QR/IP).
 * Features Create Room (Host) vs Join Room tabs, pre-flight pills (Permissions, Bluetooth,
 * and Location strictly on Android 11 / API <= 30), phone-only filter with collapsed
 * "Show other devices", and direct RFCOMM pairing/discovery.
 */
@Composable
fun NearbyScreen(
    gameId: GameId,
    matchMode: MatchMode,
    state: NearbyUiState,
    profile: PlayerProfile,
    avatarBitmap: android.graphics.Bitmap?,
    batterySaverEnabled: Boolean = false,
    onBack: () -> Unit,
    onSelectTab: (NearbyTab) -> Unit,
    onStartScan: () -> Unit,
    onHostRoom: () -> Unit,
    onConnectPairedBluetooth: (PairedBluetoothDeviceInfo) -> Unit,
    onFindUnpairedPhones: () -> Unit,
    onRefreshPairedDevices: () -> Unit,
    onCancelConnect: () -> Unit,
    onUpdateProfileName: (String) -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showEditName by remember { mutableStateOf(false) }
    var showOtherDevices by remember { mutableStateOf(false) }
    var checkTick by remember { mutableIntStateOf(0) }

    val requiredPerms = remember { NearbyPermissionHelper.requiredPermissions(MatchMode.BLUETOOTH) }
    val requiresLocation = remember { NearbyPermissionHelper.requiresLocationForScan() }

    val permsGranted = remember(checkTick) { NearbyPermissionHelper.hasAllPermissions(context, MatchMode.BLUETOOTH) }
    val btOn = remember(checkTick) { NearbyPermissionHelper.isBluetoothEnabled(context) }
    val locationOn = remember(checkTick) { !requiresLocation || NearbyPermissionHelper.isLocationEnabled(context) }
    val readyToPlay = permsGranted && btOn && locationOn

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        checkTick++
        onRefreshPairedDevices()
    }
    val discoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        checkTick++
        onHostRoom()
    }
    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        checkTick++
        onRefreshPairedDevices()
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onPhotoPicked(uri) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkTick++
                onRefreshPairedDevices()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                checkTick++
                onRefreshPairedDevices()
            }
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    LaunchedEffect(readyToPlay, state.selectedTab) {
        if (readyToPlay && state.selectedTab == NearbyTab.JOIN) {
            onRefreshPairedDevices()
            onStartScan()
        }
    }

    val (phoneDevices, otherDevices) = remember(state.pairedDevices) {
        BluetoothDeviceFilter.partitionDevices(state.pairedDevices)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            ScreenHeader(
                title = stringResource(R.string.bluetooth_title),
                onBack = onBack,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GameArtworkIcon(gameId = gameId, size = 32.dp)
                        SettingsGearButton(
                            onClick = onOpenSettings,
                            tag = "nearby_settings_icon_button"
                        )
                    }
                }
            )
            Text(
                text = stringResource(R.string.bluetooth_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = BnTextSecondary,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Profile identity chip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BnSurface,
                border = BorderStroke(1.dp, BnBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("bt_profile_avatar")
                    ) {
                        PlayerAvatar(
                            displayName = profile.safeDisplayName(),
                            ringColor = SeatColors[profile.preferredColorIndex.mod(SeatColors.size)],
                            styleIndex = profile.avatarStyleIndex,
                            avatarBitmap = avatarBitmap,
                            frameStyle = profile.frameStyle,
                            size = 44.dp
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.safeDisplayName(),
                            style = MaterialTheme.typography.titleMedium,
                            color = BnTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.bt_tap_photo_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = BnTextDisabled
                        )
                    }
                    IconButton(
                        onClick = { showEditName = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bt_edit_name_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.edit_name_title),
                            tint = BnTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Host vs Join segmented switch
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BnSurface,
                border = BorderStroke(1.dp, BnBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BtTabPill(
                        label = stringResource(R.string.nearby_tab_host),
                        selected = state.selectedTab == NearbyTab.HOST,
                        onClick = { onSelectTab(NearbyTab.HOST) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bt_tab_host")
                    )
                    BtTabPill(
                        label = stringResource(R.string.nearby_tab_join),
                        selected = state.selectedTab == NearbyTab.JOIN,
                        onClick = { onSelectTab(NearbyTab.JOIN) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bt_tab_join")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Pre-flight pills: Permissions, Bluetooth, and Location strictly on API <= 30
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PreflightPill(
                    label = stringResource(R.string.nearby_pill_permissions),
                    ok = permsGranted,
                    onClick = { permLauncher.launch(requiredPerms.toTypedArray()) },
                    modifier = Modifier.weight(1f)
                )
                PreflightPill(
                    label = stringResource(R.string.nearby_pill_bluetooth),
                    ok = btOn,
                    onClick = {
                        runCatching { enableBtLauncher.launch(NearbyPermissionHelper.requestEnableBluetoothIntent()) }
                            .onFailure { runCatching { context.startActivity(NearbyPermissionHelper.openBluetoothSettingsIntent()) } }
                    },
                    modifier = Modifier.weight(1f)
                )
                if (requiresLocation) {
                    PreflightPill(
                        label = stringResource(R.string.nearby_pill_location),
                        ok = locationOn,
                        onClick = {
                            runCatching { context.startActivity(NearbyPermissionHelper.openLocationSettingsIntent()) }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (state.phase == NearbyPhase.CONNECTING) {
                ConnectingBluetoothCard(
                    peerName = state.connectingRoom?.hostName ?: stringResource(R.string.bt_host_fallback),
                    onCancel = onCancelConnect
                )
            } else if (state.selectedTab == NearbyTab.HOST) {
                HostBluetoothCard(
                    ready = readyToPlay,
                    batterySaver = batterySaverEnabled,
                    onCreateRoom = {
                        if (!permsGranted) {
                            permLauncher.launch(requiredPerms.toTypedArray())
                        } else if (!btOn) {
                            runCatching { enableBtLauncher.launch(NearbyPermissionHelper.requestEnableBluetoothIntent()) }
                        } else {
                            runCatching {
                                discoverableLauncher.launch(NearbyPermissionHelper.requestDiscoverableIntent(120))
                            }.onFailure { onHostRoom() }
                        }
                    },
                    onHostWithoutDiscoverable = {
                        if (readyToPlay) onHostRoom()
                        else if (!permsGranted) permLauncher.launch(requiredPerms.toTypedArray())
                    }
                )
            } else {
                // Error banner (clean Bluetooth-only guidance, zero numeric codes)
                AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
                    Column {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF281A1A),
                            border = BorderStroke(1.dp, SeatCoral.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = SeatCoral,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BnTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        when (state.errorAction) {
                                            ErrorAction.OPEN_APP_SETTINGS -> runCatching {
                                                context.startActivity(NearbyPermissionHelper.openAppSettingsIntent(context))
                                            }
                                            ErrorAction.OPEN_BLUETOOTH_SETTINGS -> runCatching {
                                                context.startActivity(NearbyPermissionHelper.openBluetoothSettingsIntent())
                                            }
                                            ErrorAction.OPEN_LOCATION_SETTINGS -> runCatching {
                                                context.startActivity(NearbyPermissionHelper.openLocationSettingsIntent())
                                            }
                                            ErrorAction.REQUEST_LOCATION_PERMISSION -> {
                                                permLauncher.launch(requiredPerms.toTypedArray())
                                            }
                                            else -> {
                                                onRefreshPairedDevices()
                                                onStartScan()
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("bt_error_action_btn")
                                ) {
                                    Text(
                                        text = when (state.errorAction) {
                                            ErrorAction.OPEN_APP_SETTINGS -> stringResource(R.string.nearby_open_settings)
                                            ErrorAction.OPEN_BLUETOOTH_SETTINGS -> stringResource(R.string.nearby_turn_on_bt)
                                            ErrorAction.OPEN_LOCATION_SETTINGS -> stringResource(R.string.nearby_turn_on_location)
                                            else -> stringResource(R.string.nearby_retry)
                                        },
                                        color = BnGold,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                // Radar pulse
                BluetoothRadar(isActive = readyToPlay && !batterySaverEnabled)

                Spacer(modifier = Modifier.height(14.dp))

                // Scan for unpaired phones action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!permsGranted) {
                                permLauncher.launch(requiredPerms.toTypedArray())
                            } else if (!btOn) {
                                runCatching { enableBtLauncher.launch(NearbyPermissionHelper.requestEnableBluetoothIntent()) }
                            } else {
                                onFindUnpairedPhones()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BnGold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("bt_scan_phones_button")
                    ) {
                        if (state.isDiscoveringUnpairedBt) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = BnGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.bt_scanning_phones),
                                color = BnGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.BluetoothSearching,
                                contentDescription = null,
                                tint = BnGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.bt_scan_nearby_phones),
                                color = BnGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BnSurface,
                        border = BorderStroke(1.dp, BnBorder),
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                checkTick++
                                onRefreshPairedDevices()
                            }
                            .testTag("bt_refresh_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.bt_refresh_devices),
                                tint = BnTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Phone candidates list
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BnSurface,
                    border = BorderStroke(1.dp, BnBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.bt_phones_header),
                            style = MaterialTheme.typography.titleSmall,
                            color = BnTextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (phoneDevices.isEmpty()) {
                            Text(
                                text = stringResource(R.string.bt_no_phones_yet),
                                style = MaterialTheme.typography.bodySmall,
                                color = BnTextDisabled,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp)
                            )
                        } else {
                            phoneDevices.forEachIndexed { idx, device ->
                                BluetoothDeviceRow(
                                    device = device,
                                    isPhone = true,
                                    onJoin = { onConnectPairedBluetooth(device) }
                                )
                                if (idx < phoneDevices.lastIndex) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }
                        }

                        if (otherDevices.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showOtherDevices = !showOtherDevices }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                                    .testTag("bt_toggle_other_devices"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DevicesOther,
                                    contentDescription = null,
                                    tint = BnTextDisabled,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (showOtherDevices) {
                                        stringResource(R.string.bt_hide_other_devices)
                                    } else {
                                        stringResource(R.string.bt_show_other_devices, otherDevices.size)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BnTextDisabled,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (showOtherDevices) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = BnTextDisabled,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = showOtherDevices) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 6.dp)
                                ) {
                                    otherDevices.forEach { device ->
                                        BluetoothDeviceRow(
                                            device = device,
                                            isPhone = false,
                                            onJoin = { onConnectPairedBluetooth(device) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showEditName) {
        var draft by remember(showEditName) { mutableStateOf(profile.safeDisplayName()) }
        AlertDialog(
            onDismissRequest = { showEditName = false },
            containerColor = BnSurface,
            title = { Text(stringResource(R.string.edit_name_title), color = BnTextPrimary) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 16) draft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.edit_name_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateProfileName(draft.trim().ifEmpty { "Player 1" })
                        showEditName = false
                    }
                ) {
                    Text(stringResource(R.string.save), color = BnGold, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditName = false }) {
                    Text(stringResource(R.string.cancel), color = BnTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun BtTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) BnGold else Color.Transparent,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) BnBackground else BnTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PreflightPill(
    label: String,
    ok: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (ok) SeatEmerald.copy(alpha = 0.14f) else BnSurface,
        border = BorderStroke(
            1.dp,
            if (ok) SeatEmerald.copy(alpha = 0.45f) else BnGold.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (ok) SeatEmerald else BnGold,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) BnTextPrimary else BnGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HostBluetoothCard(
    ready: Boolean,
    batterySaver: Boolean,
    onCreateRoom: () -> Unit,
    onHostWithoutDiscoverable: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BluetoothRadar(isActive = ready && !batterySaver)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.bt_host_title),
                style = MaterialTheme.typography.titleMedium,
                color = BnTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.bt_host_hint),
                style = MaterialTheme.typography.bodySmall,
                color = BnTextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onCreateRoom,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BnGold,
                    contentColor = BnBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("bt_create_room_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.bt_create_room_cta),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = onHostWithoutDiscoverable,
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = stringResource(R.string.bt_already_paired_host),
                    color = BnTextSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun ConnectingBluetoothCard(
    peerName: String,
    onCancel: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = BnSurface,
        border = BorderStroke(1.dp, BnGold.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = BnGold,
                strokeWidth = 3.dp,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.bt_connecting_to, peerName),
                style = MaterialTheme.typography.titleMedium,
                color = BnTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("bt_cancel_connect_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = BnGold,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.cancel),
                    color = BnGold,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun BluetoothDeviceRow(
    device: PairedBluetoothDeviceInfo,
    isPhone: Boolean,
    onJoin: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = BnSurfaceElevated,
        border = BorderStroke(1.dp, BnBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onJoin)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isPhone) Icons.Rounded.Smartphone else Icons.Rounded.Bluetooth,
                contentDescription = null,
                tint = if (isPhone) BnGold else BnTextDisabled,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = BnTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (device.isDiscoveredUnpaired) {
                    Text(
                        text = stringResource(R.string.bt_nearby_unpaired),
                        style = MaterialTheme.typography.labelSmall,
                        color = BnTextDisabled,
                        fontSize = 10.sp
                    )
                }
            }
            TextButton(
                onClick = onJoin,
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = stringResource(R.string.bt_join_device),
                    color = BnGold,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun BluetoothRadar(isActive: Boolean) {
    val progress = if (isActive) {
        val transition = rememberInfiniteTransition(label = "bt_radar")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "radar_wave"
        ).value
    } else {
        0.5f
    }
    Box(
        modifier = Modifier.size(116.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxR = size.minDimension / 2f
            for (i in 0..2) {
                val p = (progress + i * 0.33f) % 1f
                val r = (0.24f + p * 0.76f) * maxR
                val alpha = (1f - p) * if (isActive) 0.45f else 0.16f
                drawCircle(
                    color = BnGold.copy(alpha = alpha),
                    radius = r,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            drawCircle(
                color = BnGold.copy(alpha = 0.22f),
                radius = 18.dp.toPx()
            )
            drawCircle(
                color = BnGold,
                radius = 7.dp.toPx()
            )
        }
    }
}
