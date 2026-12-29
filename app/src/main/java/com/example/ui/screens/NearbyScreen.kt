package com.example.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import com.example.data.PlayerProfile
import com.example.multiplayer.session.NearbyPhase
import com.example.multiplayer.session.NearbyTab
import com.example.multiplayer.session.NearbyUiState
import com.example.multiplayer.transport.BluetoothDeviceFilter
import com.example.multiplayer.transport.DiscoveredRoom
import com.example.multiplayer.transport.ErrorAction
import com.example.multiplayer.transport.NearbyPermissionHelper
import com.example.multiplayer.transport.PairedBluetoothDeviceInfo
import com.example.ui.components.BnCardGradient
import com.example.ui.components.GameArtworkIcon
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.cardTopHighlight
import com.example.ui.components.rememberReducedMotion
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

@Composable
fun NearbyScreen(
    gameId: GameId,
    matchMode: MatchMode,
    state: NearbyUiState,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onBack: () -> Unit,
    onSelectTab: (NearbyTab) -> Unit,
    onStartScan: () -> Unit,
    onHostRoom: () -> Unit,
    onJoinRoom: (DiscoveredRoom) -> Unit,
    onSwitchGameForRoom: (String) -> Unit,
    onSubmitJoinCode: (String) -> String?,
    onImportQrPhoto: (Uri) -> Boolean,
    onConnectPairedBluetooth: (PairedBluetoothDeviceInfo) -> Unit,
    onFindUnpairedPhones: () -> Unit,
    onSwitchToClassicBluetooth: () -> Unit,
    onSwitchToWifiDirect: () -> Unit = {},
    onRefreshPairedDevices: () -> Unit,
    onCancelConnect: () -> Unit,
    onOpenDebugPreviewLobby: () -> Unit,
    onUpdateProfileName: (String) -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = rememberReducedMotion()

    var showProfileDialog by remember { mutableStateOf(false) }
    var askedOnce by remember { mutableStateOf(false) }
    var permissionDeniedForever by remember { mutableStateOf(false) }

    var missingPermissions by remember(matchMode) {
        mutableStateOf(NearbyPermissionHelper.missingPermissions(context, matchMode))
    }
    var btEnabled by remember { mutableStateOf(NearbyPermissionHelper.isBluetoothEnabled(context)) }
    var wifiEnabled by remember { mutableStateOf(NearbyPermissionHelper.isWifiEnabled(context)) }
    var locationEnabled by remember { mutableStateOf(NearbyPermissionHelper.isLocationEnabled(context)) }

    var codeEntryExpanded by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf<String?>(null) }

    val qrNotFoundText = stringResource(R.string.nearby_qr_not_found)

    val refreshPreflight: () -> Unit = {
        missingPermissions = NearbyPermissionHelper.missingPermissions(context, matchMode)
        btEnabled = NearbyPermissionHelper.isBluetoothEnabled(context)
        wifiEnabled = NearbyPermissionHelper.isWifiEnabled(context)
        locationEnabled = NearbyPermissionHelper.isLocationEnabled(context)
        if (matchMode == MatchMode.BLUETOOTH) onRefreshPairedDevices()
    }

    DisposableEffect(lifecycleOwner, context, matchMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPreflight()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshPreflight()
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        runCatching { context.registerReceiver(receiver, filter) }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onPhotoPicked(uri) }

    val qrPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val ok = onImportQrPhoto(uri)
            codeError = if (ok) null else qrNotFoundText
            if (!ok) codeEntryExpanded = true
        }
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // Proceed with hosting regardless of discoverability choice (paired phones still work).
        onHostRoom()
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        askedOnce = true
        refreshPreflight()
        if (missingPermissions.isEmpty()) {
            permissionDeniedForever = false
            val radioReady = if (matchMode == MatchMode.BLUETOOTH) btEnabled else wifiEnabled
            if (radioReady && state.selectedTab == NearbyTab.JOIN) onStartScan()
        } else if (results.values.any { !it }) {
            permissionDeniedForever = true
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshPreflight()
        if (state.selectedTab == NearbyTab.JOIN) onStartScan()
    }

    val primaryRadioReady = if (matchMode == MatchMode.BLUETOOTH) btEnabled else wifiEnabled
    // Classic Bluetooth RFCOMM doesn't need Location ON on Android 12+!
    val showLocationWarning = !locationEnabled &&
        matchMode == MatchMode.SAME_WIFI &&
        android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.S_V2

    LaunchedEffect(matchMode, gameId, state.selectedTab) {
        refreshPreflight()
        val hasDirectReady = if (matchMode == MatchMode.BLUETOOTH) {
            NearbyPermissionHelper.hasClassicBluetoothPermissions(context) && btEnabled
        } else {
            missingPermissions.isEmpty() && wifiEnabled
        }
        if (hasDirectReady && state.selectedTab == NearbyTab.JOIN && state.phase == NearbyPhase.IDLE) {
            onStartScan()
        }
    }

    BackHandler(onBack = onBack)

    val subtitle = if (matchMode == MatchMode.BLUETOOTH) {
        stringResource(R.string.nearby_subtitle_bt)
    } else {
        stringResource(R.string.nearby_subtitle_wifi)
    }

    val triggerErrorAction: (ErrorAction) -> Unit = { action ->
        when (action) {
            ErrorAction.RETRY -> onStartScan()
            ErrorAction.OPEN_APP_SETTINGS -> runCatching {
                context.startActivity(NearbyPermissionHelper.openAppSettingsIntent(context))
            }
            ErrorAction.OPEN_BLUETOOTH_SETTINGS -> runCatching {
                context.startActivity(NearbyPermissionHelper.openBluetoothSettingsIntent())
            }
            ErrorAction.OPEN_WIFI_SETTINGS -> runCatching {
                context.startActivity(NearbyPermissionHelper.openWifiPanelIntent())
            }
            ErrorAction.OPEN_LOCATION_SETTINGS -> runCatching {
                context.startActivity(NearbyPermissionHelper.openLocationSettingsIntent())
            }
            ErrorAction.REQUEST_LOCATION_PERMISSION -> {
                locationPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            ErrorAction.TRY_LOCAL_WIFI -> onStartScan()
            ErrorAction.TRY_WIFI_DIRECT -> onSwitchToWifiDirect()
            ErrorAction.TRY_CLASSIC_BT -> onSwitchToClassicBluetooth()
            ErrorAction.NONE -> onStartScan()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground)
            .navigationBarsPadding()
            .imePadding()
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
                    .background(BnCardGradient)
                    .cardTopHighlight(14.dp)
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

            Spacer(modifier = Modifier.height(10.dp))

            // Segmented Create Room (Host) vs Join Room tab switcher
            SegmentedNearbyTabs(
                selectedTab = state.selectedTab,
                onSelectTab = onSelectTab,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Live Pre-flight Status Bar (includes Wi-Fi pill for full visibility)
            PreflightStatusBar(
                matchMode = matchMode,
                permissionsReady = missingPermissions.isEmpty(),
                btReady = btEnabled,
                wifiReady = wifiEnabled,
                locationReady = locationEnabled,
                onTapPermissions = {
                    if (permissionDeniedForever && askedOnce) {
                        runCatching {
                            context.startActivity(NearbyPermissionHelper.openAppSettingsIntent(context))
                        }
                    } else if (missingPermissions.isNotEmpty()) {
                        permLauncher.launch(missingPermissions.toTypedArray())
                    }
                },
                onTapBluetooth = {
                    runCatching {
                        context.startActivity(NearbyPermissionHelper.openBluetoothSettingsIntent())
                    }
                },
                onTapWifi = {
                    runCatching {
                        context.startActivity(NearbyPermissionHelper.openWifiPanelIntent())
                    }
                },
                onTapLocation = {
                    runCatching {
                        context.startActivity(NearbyPermissionHelper.openLocationSettingsIntent())
                    }
                },
            )

            if (matchMode == MatchMode.SAME_WIFI) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BnSurfaceElevated.copy(alpha = 0.72f))
                        .border(1.dp, BnBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = BnGold,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.nearby_wifi_direct_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = BnTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (state.noticeMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                NoticePill(
                    icon = if (matchMode == MatchMode.BLUETOOTH) Icons.Rounded.Bluetooth else Icons.Rounded.Wifi,
                    text = state.noticeMessage,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val btDirectReady = matchMode == MatchMode.BLUETOOTH &&
                NearbyPermissionHelper.hasClassicBluetoothPermissions(context)
            val permsGateBlocked = missingPermissions.isNotEmpty() && !btDirectReady

            when {
                permsGateBlocked -> {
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
                                runCatching {
                                    context.startActivity(NearbyPermissionHelper.openAppSettingsIntent(context))
                                }
                            } else {
                                permLauncher.launch(missingPermissions.toTypedArray())
                            }
                        },
                    )
                }

                !primaryRadioReady -> {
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
                                NearbyPermissionHelper.openWifiPanelIntent()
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
                            .background(BnCardGradient)
                            .cardTopHighlight(16.dp)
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

                state.selectedTab == NearbyTab.HOST -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(BnCardGradient)
                            .cardTopHighlight(16.dp)
                            .border(1.dp, BnBorder, RoundedCornerShape(16.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GameArtworkIcon(gameId = gameId, size = 54.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.nearby_tab_host),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BnTextPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (matchMode == MatchMode.BLUETOOTH) {
                                stringResource(R.string.nearby_bt_host_tip)
                            } else {
                                stringResource(R.string.nearby_host_explainer)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = BnTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        if (showLocationWarning) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LocationWarningRow(
                                onEnable = {
                                    runCatching {
                                        context.startActivity(NearbyPermissionHelper.openLocationSettingsIntent())
                                    }
                                },
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        GoldPrimaryButton(
                            label = stringResource(R.string.nearby_host_game),
                            onClick = {
                                if (matchMode == MatchMode.BLUETOOTH) {
                                    val launched = runCatching {
                                        discoverableLauncher.launch(NearbyPermissionHelper.requestDiscoverableIntent(120))
                                    }.isSuccess
                                    if (!launched) onHostRoom()
                                } else {
                                    onHostRoom()
                                }
                            },
                            modifier = Modifier.testTag("nearby_host_button"),
                        )
                    }
                }

                else -> {
                    // JOIN TAB
                    if (showLocationWarning) {
                        LocationWarningRow(
                            onEnable = {
                                runCatching {
                                    context.startActivity(NearbyPermissionHelper.openLocationSettingsIntent())
                                }
                            },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    RadarGraphic(
                        animate = !reducedMotion &&
                            (state.phase == NearbyPhase.SCANNING || state.isDiscoveringUnpairedBt),
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (state.errorMessage != null) {
                        ActionableErrorBanner(
                            message = state.errorMessage,
                            action = state.errorAction,
                            matchMode = matchMode,
                            onAction = { triggerErrorAction(state.errorAction) },
                            onRetry = onStartScan,
                            onUseWifiDirect = onSwitchToWifiDirect,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (matchMode == MatchMode.SAME_WIFI) {
                        // Compact 2-button quick bar: Scan QR | Enter code
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuickJoinActionPill(
                                icon = Icons.Rounded.QrCodeScanner,
                                label = stringResource(R.string.nearby_scan_qr_btn),
                                highlighted = false,
                                onClick = {
                                    qrPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("nearby_import_qr_btn"),
                            )
                            QuickJoinActionPill(
                                icon = Icons.Rounded.Keyboard,
                                label = stringResource(R.string.nearby_enter_code_btn),
                                highlighted = codeEntryExpanded,
                                onClick = { codeEntryExpanded = !codeEntryExpanded },
                                modifier = Modifier.weight(1f).testTag("nearby_manual_ip_toggle"),
                            )
                        }

                        AnimatedVisibility(visible = codeEntryExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BnSurface)
                                    .border(1.dp, BnBorder, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = codeInput,
                                        onValueChange = {
                                            codeInput = it.take(18)
                                            codeError = null
                                        },
                                        singleLine = true,
                                        label = { Text(stringResource(R.string.nearby_code_input_label)) },
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.nearby_code_input_hint),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = KeyboardCapitalization.Characters
                                        ),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = BnTextPrimary,
                                            unfocusedTextColor = BnTextPrimary,
                                            focusedBorderColor = BnGold,
                                            unfocusedBorderColor = BnBorder,
                                        ),
                                        modifier = Modifier.weight(1.9f).testTag("nearby_code_input"),
                                    )
                                    GoldPrimaryButton(
                                        label = stringResource(R.string.nearby_code_join_btn),
                                        onClick = {
                                            val err = onSubmitJoinCode(codeInput)
                                            codeError = err
                                        },
                                        modifier = Modifier.weight(1f).testTag("nearby_code_join_btn"),
                                    )
                                }
                                if (codeError != null) {
                                    Text(
                                        text = codeError!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SeatCoral,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (state.rooms.isNotEmpty()) {
                        state.rooms.forEach { room ->
                            DiscoveredRoomCard(
                                room = room,
                                onJoin = { onJoinRoom(room) },
                                onSwitchGame = { onSwitchGameForRoom(room.gameId) },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    } else if (matchMode == MatchMode.SAME_WIFI && (state.scanTimedOut || state.phase == NearbyPhase.EMPTY_SCAN)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(BnCardGradient)
                                .cardTopHighlight(16.dp)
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
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(
                                onClick = onStartScan,
                                modifier = Modifier.testTag("nearby_scan_again"),
                            ) {
                                Text(stringResource(R.string.nearby_scan_again), color = BnGold)
                            }
                        }
                    } else if (matchMode == MatchMode.SAME_WIFI) {
                        Text(
                            text = if (state.pendingJoinRoomCode != null) {
                                "Looking for Room ${state.pendingJoinRoomCode}..."
                            } else {
                                stringResource(R.string.nearby_scanning)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = BnTextSecondary,
                        )
                    }

                    if (matchMode == MatchMode.BLUETOOTH) {
                        Spacer(modifier = Modifier.height(4.dp))
                        BluetoothPhonesSection(
                            devices = state.pairedDevices,
                            isScanningUnpaired = state.isDiscoveringUnpairedBt,
                            onConnectDevice = onConnectPairedBluetooth,
                            onFindUnpairedPhones = onFindUnpairedPhones,
                        )
                    }
                }
            }

            if (BuildConfig.DEBUG && !state.playServicesAvailable && matchMode == MatchMode.SAME_WIFI) {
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

            Spacer(modifier = Modifier.height(24.dp))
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
private fun SegmentedNearbyTabs(
    selectedTab: NearbyTab,
    onSelectTab: (NearbyTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BnSurface)
            .border(1.dp, BnBorder, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TabPill(
            label = stringResource(R.string.nearby_tab_host),
            selected = selectedTab == NearbyTab.HOST,
            onClick = { onSelectTab(NearbyTab.HOST) },
            modifier = Modifier.weight(1f).testTag("nearby_tab_host"),
        )
        TabPill(
            label = stringResource(R.string.nearby_tab_join),
            selected = selectedTab == NearbyTab.JOIN,
            onClick = { onSelectTab(NearbyTab.JOIN) },
            modifier = Modifier.weight(1f).testTag("nearby_tab_join"),
        )
    }
}

@Composable
private fun TabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) BnGold else BnSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (selected) BnBackground else BnTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickJoinActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (highlighted) BnGold else BnBorder
    val bgColor = if (highlighted) BnGold.copy(alpha = 0.14f) else BnSurface
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BnGold,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = BnTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PreflightStatusBar(
    matchMode: MatchMode,
    permissionsReady: Boolean,
    btReady: Boolean,
    wifiReady: Boolean,
    locationReady: Boolean,
    onTapPermissions: () -> Unit,
    onTapBluetooth: () -> Unit,
    onTapWifi: () -> Unit,
    onTapLocation: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusChip(
                icon = Icons.Rounded.Security,
                label = stringResource(R.string.nearby_preflight_permissions),
                ok = permissionsReady,
                onClick = onTapPermissions,
                modifier = Modifier.weight(1f),
            )
            if (matchMode == MatchMode.BLUETOOTH) {
                StatusChip(
                    icon = Icons.Rounded.Bluetooth,
                    label = stringResource(R.string.nearby_preflight_bluetooth),
                    ok = btReady,
                    onClick = onTapBluetooth,
                    modifier = Modifier.weight(1f),
                )
            }
            StatusChip(
                icon = Icons.Rounded.Wifi,
                label = stringResource(R.string.nearby_preflight_wifi),
                ok = wifiReady,
                onClick = onTapWifi,
                modifier = Modifier.weight(1f),
            )
            if (matchMode == MatchMode.SAME_WIFI) {
                StatusChip(
                    icon = if (locationReady) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
                    label = stringResource(R.string.nearby_preflight_location),
                    ok = locationReady,
                    onClick = onTapLocation,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StatusChip(
    icon: ImageVector,
    label: String,
    ok: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (ok) SeatEmerald else BnGold
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(BnSurface)
            .border(1.dp, accent.copy(alpha = if (ok) 0.35f else 0.55f), RoundedCornerShape(10.dp))
            .clickable(enabled = !ok, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (ok) BnTextPrimary else accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LocationWarningRow(onEnable: () -> Unit) {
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
            imageVector = Icons.Rounded.LocationOff,
            contentDescription = null,
            tint = BnGold,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.nearby_location_required_note),
            style = MaterialTheme.typography.bodySmall,
            color = BnTextPrimary,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onEnable) {
            Text(stringResource(R.string.nearby_turn_on_location), color = BnGold)
        }
    }
}

@Composable
private fun NoticePill(
    icon: ImageVector,
    text: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BnSurfaceElevated)
            .border(1.dp, BnGold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = BnGold, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = BnTextPrimary)
    }
}

@Composable
private fun ActionableErrorBanner(
    message: String,
    action: ErrorAction,
    matchMode: MatchMode,
    onAction: () -> Unit,
    onRetry: () -> Unit,
    onUseWifiDirect: () -> Unit,
) {
    val showWifiDualButtons = matchMode == MatchMode.SAME_WIFI &&
        (action == ErrorAction.TRY_WIFI_DIRECT || action == ErrorAction.RETRY || action == ErrorAction.TRY_LOCAL_WIFI)
    val actionLabel = when (action) {
        ErrorAction.RETRY -> stringResource(R.string.nearby_retry)
        ErrorAction.OPEN_APP_SETTINGS -> stringResource(R.string.nearby_open_settings)
        ErrorAction.OPEN_BLUETOOTH_SETTINGS -> stringResource(R.string.nearby_turn_on_bt)
        ErrorAction.OPEN_WIFI_SETTINGS -> stringResource(R.string.nearby_turn_on_wifi)
        ErrorAction.OPEN_LOCATION_SETTINGS -> stringResource(R.string.nearby_turn_on_location)
        ErrorAction.REQUEST_LOCATION_PERMISSION -> stringResource(R.string.nearby_allow)
        ErrorAction.TRY_LOCAL_WIFI -> stringResource(R.string.nearby_retry)
        ErrorAction.TRY_WIFI_DIRECT -> stringResource(R.string.nearby_use_wifi_direct)
        ErrorAction.TRY_CLASSIC_BT -> stringResource(R.string.nearby_try_classic_bt)
        ErrorAction.NONE -> null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SeatCoral.copy(alpha = 0.12f))
            .border(1.dp, SeatCoral.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = SeatCoral,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = BnTextPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        if (showWifiDualButtons) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("nearby_error_retry_btn"),
                ) {
                    Text(stringResource(R.string.nearby_retry), color = BnTextPrimary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    onClick = onUseWifiDirect,
                    modifier = Modifier.testTag("nearby_error_wifi_direct_btn"),
                ) {
                    Text(stringResource(R.string.nearby_use_wifi_direct), color = BnGold, fontWeight = FontWeight.Bold)
                }
            }
        } else if (actionLabel != null) {
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(onClick = onAction, modifier = Modifier.align(Alignment.End)) {
                Text(actionLabel, color = BnGold, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun BluetoothPhonesSection(
    devices: List<PairedBluetoothDeviceInfo>,
    isScanningUnpaired: Boolean,
    onConnectDevice: (PairedBluetoothDeviceInfo) -> Unit,
    onFindUnpairedPhones: () -> Unit,
) {
    var showOtherDevices by remember { mutableStateOf(false) }
    val (phones, others) = remember(devices) {
        BluetoothDeviceFilter.partitionDevices(devices)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BnSurface)
            .border(1.dp, BnBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.nearby_paired_phones),
                style = MaterialTheme.typography.labelLarge,
                color = BnTextSecondary,
            )
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BnSurfaceElevated)
                    .border(1.dp, BnGold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable(enabled = !isScanningUnpaired, onClick = onFindUnpairedPhones)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("nearby_find_unpaired_btn"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radar,
                    contentDescription = null,
                    tint = BnGold,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(
                        if (isScanningUnpaired) R.string.nearby_scanning_phones
                        else R.string.nearby_find_unpaired_phones
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = BnGold,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (phones.isEmpty()) {
            Text(
                text = stringResource(R.string.nearby_paired_phones_empty),
                style = MaterialTheme.typography.bodySmall,
                color = BnTextSecondary,
            )
        } else {
            phones.forEach { dev ->
                BluetoothDeviceRow(dev = dev, isPhone = true, onClick = { onConnectDevice(dev) })
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        if (others.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showOtherDevices = !showOtherDevices }
                    .padding(vertical = 6.dp)
                    .testTag("nearby_toggle_other_bt"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (showOtherDevices) {
                        stringResource(R.string.nearby_hide_other_devices)
                    } else {
                        stringResource(R.string.nearby_show_other_devices, others.size)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = BnTextSecondary,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (showOtherDevices) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = BnTextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            AnimatedVisibility(visible = showOtherDevices) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    others.forEach { dev ->
                        BluetoothDeviceRow(dev = dev, isPhone = false, onClick = { onConnectDevice(dev) })
                    }
                }
            }
        }
    }
}

@Composable
private fun BluetoothDeviceRow(
    dev: PairedBluetoothDeviceInfo,
    isPhone: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(BnSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isPhone) Icons.Rounded.PhoneAndroid else Icons.Rounded.Bluetooth,
            contentDescription = null,
            tint = if (isPhone) BnGold else BnTextSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = dev.name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = if (isPhone) BnTextPrimary else BnTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.nearby_join),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = BnGold,
        )
    }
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
            .size(136.dp)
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
    onSwitchGame: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val roomGameEnum = remember(room.gameId) {
        runCatching { GameId.valueOf(room.gameId.uppercase()) }.getOrNull()
    }
    val roomGameName = roomGameEnum?.let { gameDisplayName(it) } ?: room.gameId
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (room.isWrongGame) Modifier.background(BnSurface.copy(alpha = 0.65f))
                else Modifier.background(BnCardGradient)
            )
            .cardTopHighlight(16.dp)
            .border(1.dp, if (room.isWrongGame) BnBorder.copy(alpha = 0.7f) else BnBorder, shape)
            .clickable(enabled = !room.isWrongGame, onClick = onJoin)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("room_card_${room.roomCode}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                    color = if (room.isWrongGame) BnTextSecondary else BnTextPrimary,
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
            if (!room.isWrongGame) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.nearby_join),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = BnGold,
                )
            }
        }
        if (room.isWrongGame) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BnSurfaceElevated)
                    .clickable(onClick = onSwitchGame)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("room_switch_${room.roomCode}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = BnGold,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.nearby_switch_game_to_join, roomGameName),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BnGold,
                )
            }
        }
    }
}

@Composable
private fun NearbyStateCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BnCardGradient)
            .cardTopHighlight(16.dp)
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
