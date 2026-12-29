package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SignalCellularAlt1Bar
import androidx.compose.material.icons.rounded.SignalCellularAlt2Bar
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.engine.Difficulty
import com.example.core.engine.GameId
import com.example.core.engine.GameSnapshot
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.SeatKind
import com.example.core.engine.SeriesFormat
import com.example.core.engine.TurnTimerPreset
import com.example.data.AppSettings
import com.example.data.BluetoothResumeRecord
import com.example.data.PlayerProfile
import com.example.games.ludo.LudoState
import com.example.ui.SetupUiState
import com.example.ui.components.BnCardGradient
import com.example.ui.components.BoardNestLogo
import com.example.ui.components.BoardNestOptionCard
import com.example.ui.components.GameArtworkIcon
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.OptionIconTile
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.ScreenHeader
import com.example.ui.components.SettingsGearButton
import com.example.ui.components.cardTopHighlight
import com.example.ui.components.pressScale
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnIconDimmed
import com.example.ui.theme.BnIconTileBg
import com.example.ui.theme.BnSettingsBg
import com.example.ui.theme.BnSettingsBorder
import com.example.ui.theme.BnSettingsIconPressed
import com.example.ui.theme.BnSettingsIconResting
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatColors
import com.example.ui.theme.SeatCoral
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
) {
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(700L)
        if (!finished) {
            finished = true
            onFinished()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BnBackground),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoardNestLogo(size = 96.dp)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = BnTextPrimary,
            )
        }
        Text(
            text = stringResource(R.string.developer_credit),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                letterSpacing = 0.25.sp,
            ),
            color = BnSettingsIconResting,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .testTag("splash_developer_credit"),
        )
    }
}

@Composable
fun gameDisplayName(gameId: GameId): String = when (gameId) {
    GameId.LUDO -> stringResource(R.string.game_ludo)
    GameId.SHOLO_GUTI -> stringResource(R.string.game_sholo_guti)
    GameId.DOTS_AND_BOXES -> stringResource(R.string.game_dots_boxes)
    GameId.CARROM -> stringResource(R.string.game_carrom)
    GameId.CHESS -> stringResource(R.string.game_chess)
    GameId.TIC_TAC_TOE -> stringResource(R.string.game_tic_tac_toe)
}

@Composable
private fun gameShortDescription(gameId: GameId): String = when (gameId) {
    GameId.LUDO -> stringResource(R.string.desc_ludo)
    GameId.SHOLO_GUTI -> stringResource(R.string.desc_sholo_guti)
    GameId.DOTS_AND_BOXES -> stringResource(R.string.desc_dots_boxes)
    GameId.CARROM -> stringResource(R.string.desc_carrom)
    GameId.CHESS -> stringResource(R.string.desc_chess)
    GameId.TIC_TAC_TOE -> stringResource(R.string.desc_tic_tac_toe)
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    savedMatch: GameSnapshot?,
    settings: AppSettings,
    onResumeSaved: () -> Unit,
    onDiscardSaved: () -> Unit,
    onSelectGame: (GameId) -> Unit,
    onOpenSettings: () -> Unit,
    bluetoothResume: BluetoothResumeRecord? = null,
    onReconnectBluetoothResume: () -> Unit = {},
    onFinishBluetoothResumeVsAi: () -> Unit = {},
    onDismissBluetoothResume: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDiscardDialog by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    val backExitMessage = stringResource(R.string.press_back_again_to_exit)

    val gameOrder = remember {
        listOf(
            GameId.LUDO,
            GameId.SHOLO_GUTI,
            GameId.DOTS_AND_BOXES,
            GameId.CARROM,
            GameId.CHESS,
            GameId.TIC_TAC_TOE,
        )
    }
    var highlightedPickerIndex by remember { mutableStateOf<Int?>(null) }
    var pickedGame by remember { mutableStateOf<GameId?>(null) }
    var isSpinning by remember { mutableStateOf(false) }

    val startRandomPick: () -> Unit = {
        if (!isSpinning) {
            isSpinning = true
            pickedGame = null
            scope.launch {
                val targetIdx = kotlin.random.Random.nextInt(gameOrder.size)
                if (settings.batterySaverEnabled) {
                    highlightedPickerIndex = targetIdx
                } else {
                    val steps = 10 + targetIdx
                    for (step in 0..steps) {
                        highlightedPickerIndex = step % gameOrder.size
                        delay(52L)
                    }
                }
                pickedGame = gameOrder[targetIdx]
                highlightedPickerIndex = null
                isSpinning = false
            }
        }
    }

    BackHandler {
        if (pickedGame != null) {
            pickedGame = null
            return@BackHandler
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs <= 1500L) {
            (context as? Activity)?.finish()
        } else {
            lastBackPressMs = now
            Toast.makeText(context, backExitMessage, Toast.LENGTH_SHORT).show()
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
                .weight(1f)
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            // Top header: compact 29dp BoardNestLogo left of wordmark, dark monochrome Settings gear right.
            ScreenHeader(
                title = stringResource(R.string.app_name),
                leading = {
                    BoardNestLogo(size = 29.dp)
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = startRandomPick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_pick_for_me_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(BnSettingsBg)
                                    .border(1.dp, BnSettingsBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = stringResource(R.string.pick_for_me),
                                    tint = BnSettingsIconResting,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        SettingsGearButton(
                            onClick = onOpenSettings,
                            tag = "settings_icon_button",
                        )
                    }
                },
            )

            if (savedMatch != null) {
                val resumeTitle = stringResource(R.string.resume_game, gameDisplayName(savedMatch.gameId))
                val resumeSubtitle = stringResource(R.string.match_in_progress)
                val resumeInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BnSurface,
                    border = BorderStroke(1.5.dp, BnGold.copy(alpha = 0.85f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Separate clickable body from trailing dismiss IconButton so zero gesture conflict occurs.
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 68.dp)
                                .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                                .combinedClickable(
                                    enabled = true,
                                    interactionSource = resumeInteraction,
                                    indication = ripple(bounded = true, color = BnGold.copy(alpha = 0.22f)),
                                    role = Role.Button,
                                    onClick = onResumeSaved,
                                    onLongClick = { showDiscardDialog = true },
                                )
                                .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
                                .testTag("resume_match_card"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GameArtworkIcon(
                                gameId = savedMatch.gameId,
                                size = 44.dp,
                                showResumeBadge = true,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = resumeTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = BnTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = resumeSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BnTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = { showDiscardDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("resume_dismiss_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.dismiss_saved_match),
                                tint = BnTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (bluetoothResume != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BnSurface,
                    border = BorderStroke(1.25.dp, BnGold.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .testTag("home_bt_resume_card"),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GameArtworkIcon(gameId = bluetoothResume.gameId, size = 36.dp, showResumeBadge = true)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Paused with ${bluetoothResume.opponentName}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = BnTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = gameDisplayName(bluetoothResume.gameId),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BnTextSecondary,
                                )
                            }
                            IconButton(
                                onClick = onDismissBluetoothResume,
                                modifier = Modifier.size(48.dp).testTag("home_bt_resume_dismiss"),
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Dismiss", tint = BnTextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoldPrimaryButton(
                                label = stringResource(R.string.bt_resume_reconnect),
                                onClick = onReconnectBluetoothResume,
                                modifier = Modifier.weight(1f),
                            )
                            GoldOutlinedButton(
                                label = stringResource(R.string.bt_resume_finish_ai),
                                onClick = onFinishBluetoothResumeVsAi,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            val cardShape = RoundedCornerShape(16.dp)
            val reducedMotion = rememberReducedMotion() || settings.batterySaverEnabled
            val slidePx = with(LocalDensity.current) { 10.dp.toPx() }
            gameOrder.forEachIndexed { index, gameId ->
                val isPickerHighlight = highlightedPickerIndex == index
                val cardInteraction = remember(gameId) { MutableInteractionSource() }
                val progress = remember(gameId) { Animatable(if (reducedMotion) 1f else 0f) }
                LaunchedEffect(gameId, reducedMotion) {
                    if (reducedMotion) {
                        progress.snapTo(1f)
                    } else {
                        delay(index * 40L)
                        progress.animateTo(1f, animationSpec = tween(durationMillis = 220))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .graphicsLayer {
                            alpha = progress.value
                            translationY = (1f - progress.value) * slidePx
                        }
                        .pressScale(cardInteraction, reducedMotion)
                        .clip(cardShape)
                        .background(BnCardGradient)
                        .cardTopHighlight(16.dp)
                        .border(if (isPickerHighlight) 1.5.dp else 1.dp, if (isPickerHighlight) BnGold else BnBorder, cardShape)
                        .clickable(
                            enabled = true,
                            interactionSource = cardInteraction,
                            indication = ripple(bounded = true, color = BnGold.copy(alpha = 0.22f)),
                            role = Role.Button,
                            onClick = { onSelectGame(gameId) },
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("game_card_${gameId.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GameArtworkIcon(
                        gameId = gameId,
                        size = 44.dp,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = gameDisplayName(gameId),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BnTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = gameShortDescription(gameId),
                            style = MaterialTheme.typography.bodyMedium,
                            color = BnTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.developer_credit),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    letterSpacing = 0.2.sp,
                ),
                color = BnIconDimmed,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 6.dp, bottom = 8.dp)
                    .testTag("home_developer_credit"),
            )
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = BnSurface,
            title = { Text(stringResource(R.string.discard_confirm_title), color = BnTextPrimary) },
            text = { Text(stringResource(R.string.discard_confirm_body), color = BnTextSecondary) },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.cancel), color = BnTextSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDiscardSaved()
                    },
                ) {
                    Text(stringResource(R.string.discard), color = SeatCoral)
                }
            },
        )
    }

    pickedGame?.let { chosen ->
        ModalBottomSheet(
            onDismissRequest = { pickedGame = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BnSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .testTag("pick_for_me_sheet"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GameArtworkIcon(gameId = chosen, size = 58.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.pick_for_me_title, gameDisplayName(chosen)),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = BnGold,
                )
                Spacer(modifier = Modifier.height(18.dp))
                GoldPrimaryButton(
                    label = stringResource(R.string.play_now),
                    onClick = {
                        pickedGame = null
                        onSelectGame(chosen)
                    },
                    modifier = Modifier.testTag("pick_for_me_play_button"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                GoldOutlinedButton(
                    label = stringResource(R.string.pick_for_me_spin_again),
                    onClick = startRandomPick,
                    modifier = Modifier.testTag("pick_for_me_spin_again_button"),
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeScreen(
    setup: SetupUiState,
    settings: AppSettings,
    onBack: () -> Unit,
    onSelectMode: (MatchMode) -> Unit,
    onApplyLudoPreset: (String) -> Unit,
    onToggleLudoExitOneOrSix: () -> Unit,
    onToggleLudoBlockade: () -> Unit,
    onToggleLudoMustCut: () -> Unit,
    onToggleLudoCancelStreak: () -> Unit,
    onToggleSholoForced: () -> Unit,
    onToggleSholoQuickRace: () -> Unit,
    onSelectCarromPreset: (String) -> Unit = {},
    onSelectChessClock: (Int) -> Unit = {},
    onSelectTicTacToeVariant: (String) -> Unit = {},
    onModeChosen: (MatchMode) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    var showLudoRulesSheet by remember { mutableStateOf(false) }
    var isAdvancing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val handleModeTap: (MatchMode) -> Unit = { mode ->
        if (!isAdvancing) {
            isAdvancing = true
            onSelectMode(mode)
            scope.launch {
                try {
                    delay(90L)
                    onModeChosen(mode)
                } finally {
                    isAdvancing = false
                }
            }
        }
    }
    val btLabel = stringResource(R.string.mode_bluetooth)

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
                title = gameDisplayName(setup.selectedGame),
                onBack = onBack,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GameArtworkIcon(gameId = setup.selectedGame, size = 34.dp)
                        SettingsGearButton(
                            onClick = onOpenSettings,
                            tag = "mode_settings_icon_button",
                        )
                    }
                },
            )

            BoardNestOptionCard(
                icon = Icons.Rounded.SmartToy,
                title = stringResource(R.string.mode_computer),
                selected = setup.selectedMode == MatchMode.COMPUTER,
                onClick = { handleModeTap(MatchMode.COMPUTER) },
                modifier = Modifier.testTag("mode_computer"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            BoardNestOptionCard(
                icon = Icons.Rounded.Groups,
                title = stringResource(R.string.mode_pass_play),
                selected = setup.selectedMode == MatchMode.PASS_AND_PLAY,
                onClick = { handleModeTap(MatchMode.PASS_AND_PLAY) },
                modifier = Modifier.testTag("mode_pass_play"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            BoardNestOptionCard(
                icon = Icons.Rounded.Bluetooth,
                title = btLabel,
                selected = setup.selectedMode == MatchMode.BLUETOOTH,
                onClick = { handleModeTap(MatchMode.BLUETOOTH) },
                modifier = Modifier.testTag("mode_bluetooth"),
            )


            Spacer(modifier = Modifier.height(20.dp))
            when (setup.selectedGame) {
                GameId.LUDO -> {
                    Text(
                        text = stringResource(R.string.rules_preset),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PresetChip(
                            label = stringResource(R.string.ludo_preset_bd),
                            selected = setup.variantPreset == "CLASSIC",
                            onClick = { onApplyLudoPreset("CLASSIC") },
                            modifier = Modifier.weight(1f).testTag("ludo_preset_classic"),
                        )
                        PresetChip(
                            label = stringResource(R.string.ludo_preset_quick),
                            selected = setup.variantPreset == "QUICK",
                            onClick = { onApplyLudoPreset("QUICK") },
                            modifier = Modifier.weight(1f).testTag("ludo_preset_quick"),
                        )
                        PresetChip(
                            label = stringResource(R.string.ludo_preset_custom),
                            selected = false,
                            onClick = { showLudoRulesSheet = true },
                            modifier = Modifier.testTag("ludo_rules_sheet_button"),
                        )
                    }
                    if (setup.variantPreset == "QUICK") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.ludo_quick_start_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = BnTextSecondary,
                        )
                    }
                }
                GameId.SHOLO_GUTI -> {
                    Text(
                        text = stringResource(R.string.rules_preset),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PresetChip(
                            label = stringResource(R.string.sholo_preset_optional),
                            selected = !setup.sholoForcedCapture,
                            onClick = { if (setup.sholoForcedCapture) onToggleSholoForced() },
                            modifier = Modifier.weight(1f).testTag("sholo_preset_optional"),
                        )
                        PresetChip(
                            label = stringResource(R.string.sholo_preset_forced),
                            selected = setup.sholoForcedCapture,
                            onClick = { if (!setup.sholoForcedCapture) onToggleSholoForced() },
                            modifier = Modifier.weight(1f).testTag("sholo_preset_forced"),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    RuleFlagRow(
                        label = stringResource(R.string.sholo_flag_quick_race),
                        enabled = setup.sholoQuickRace8,
                        onClick = onToggleSholoQuickRace,
                        modifier = Modifier.testTag("sholo_flag_quick_race"),
                    )
                }
                GameId.CARROM -> {
                    Text(
                        text = stringResource(R.string.rules_preset),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PresetChip(
                            label = stringResource(R.string.carrom_preset_classic),
                            selected = setup.carromPreset == "CLASSIC",
                            onClick = { onSelectCarromPreset("CLASSIC") },
                            modifier = Modifier.weight(1f).testTag("carrom_preset_classic"),
                        )
                        PresetChip(
                            label = stringResource(R.string.carrom_preset_icf),
                            selected = setup.carromPreset == "OFFICIAL_ICF",
                            onClick = { onSelectCarromPreset("OFFICIAL_ICF") },
                            modifier = Modifier.weight(1f).testTag("carrom_preset_icf"),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PresetChip(
                            label = stringResource(R.string.carrom_preset_freestyle),
                            selected = setup.carromPreset == "FREESTYLE",
                            onClick = { onSelectCarromPreset("FREESTYLE") },
                            modifier = Modifier.weight(1f).testTag("carrom_preset_freestyle"),
                        )
                        PresetChip(
                            label = stringResource(R.string.carrom_preset_disc_pool),
                            selected = setup.carromPreset == "DISC_POOL",
                            onClick = { onSelectCarromPreset("DISC_POOL") },
                            modifier = Modifier.weight(1f).testTag("carrom_preset_disc_pool"),
                        )
                    }
                }
                GameId.CHESS -> {
                    Text(
                        text = stringResource(R.string.chess_clock_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            0 to R.string.chess_clock_untimed,
                            300 to R.string.chess_clock_5,
                            600 to R.string.chess_clock_10,
                            900 to R.string.chess_clock_15,
                        ).forEach { (seconds, labelRes) ->
                            PresetChip(
                                label = stringResource(labelRes),
                                selected = setup.chessClockSeconds == seconds,
                                onClick = { onSelectChessClock(seconds) },
                                modifier = Modifier.weight(1f).testTag("chess_clock_$seconds"),
                            )
                        }
                    }
                }
                GameId.TIC_TAC_TOE -> {
                    Text(
                        text = stringResource(R.string.rules_preset),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BnTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PresetChip(
                            label = stringResource(R.string.ttt_variant_classic),
                            selected = setup.ticTacToeVariant == "CLASSIC",
                            onClick = { onSelectTicTacToeVariant("CLASSIC") },
                            modifier = Modifier.weight(1f).testTag("ttt_variant_classic"),
                        )
                        PresetChip(
                            label = stringResource(R.string.ttt_variant_twist),
                            selected = setup.ticTacToeVariant == "TWIST",
                            onClick = { onSelectTicTacToeVariant("TWIST") },
                            modifier = Modifier.weight(1f).testTag("ttt_variant_twist"),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.ttt_variant_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = BnTextSecondary,
                    )
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.rules_preset),
                            style = MaterialTheme.typography.bodyMedium,
                            color = BnTextSecondary,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(BnSurface)
                                .border(1.dp, BnGold.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.preset_classic),
                                style = MaterialTheme.typography.labelMedium,
                                color = BnGold,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showLudoRulesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLudoRulesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BnSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.ludo_rules_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = BnGold,
                )
                RuleFlagRow(
                    label = stringResource(R.string.ludo_flag_exit_one_or_six),
                    enabled = setup.ludoExitOneOrSix,
                    onClick = onToggleLudoExitOneOrSix,
                    modifier = Modifier.testTag("ludo_flag_exit_one_or_six"),
                )
                RuleFlagRow(
                    label = stringResource(R.string.ludo_flag_blockade),
                    enabled = setup.ludoBlockadeEnabled,
                    onClick = onToggleLudoBlockade,
                    modifier = Modifier.testTag("ludo_flag_blockade"),
                )
                RuleFlagRow(
                    label = stringResource(R.string.ludo_flag_must_cut),
                    enabled = setup.ludoMustCutBeforeHome,
                    onClick = onToggleLudoMustCut,
                    modifier = Modifier.testTag("ludo_flag_must_cut"),
                )
                RuleFlagRow(
                    label = stringResource(R.string.ludo_flag_cancel_streak),
                    enabled = setup.ludoCancelStreak,
                    onClick = onToggleLudoCancelStreak,
                    modifier = Modifier.testTag("ludo_flag_cancel_streak"),
                )
                Spacer(modifier = Modifier.height(6.dp))
                GoldPrimaryButton(
                    label = stringResource(R.string.close),
                    onClick = { showLudoRulesSheet = false },
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BnSurface else BnBackground,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) BnGold else BnBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) BnGold else BnTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RuleFlagRow(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stateText = if (enabled) stringResource(R.string.state_on) else stringResource(R.string.state_off)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = BnBackground,
        border = BorderStroke(1.dp, if (enabled) BnGold.copy(alpha = 0.6f) else BnBorder),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = BnTextPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stateText,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) BnGold else BnTextSecondary,
            )
        }
    }
}

@Composable
fun PlayersScreen(
    setup: SetupUiState,
    settings: AppSettings,
    profile: PlayerProfile,
    avatarBitmap: Bitmap?,
    onBack: () -> Unit,
    onCycleSeatKind: (Int) -> Unit,
    onUpdateSeatName: (Int, String) -> Unit,
    onSelectGridSize: (Int) -> Unit,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit = {},
    savedGuests: List<String> = emptyList(),
    onRemoveSavedGuest: (String) -> Unit = {},
    onSwapTwoPlayerColors: (() -> Unit)? = null,
    selectedSeriesFormat: SeriesFormat = SeriesFormat.SINGLE,
    onSelectSeriesFormat: (SeriesFormat) -> Unit = {},
    selectedTimerPreset: TurnTimerPreset = TurnTimerPreset.NORMAL,
    onSelectTimerPreset: (TurnTimerPreset) -> Unit = {},
) {
    var editingSeat by remember { mutableStateOf<PlayerSeat?>(null) }
    var editedText by remember { mutableStateOf("") }

    // Precompute contiguous preview labels so users see exact active colors & Computer labels before starting.
    var activeIdx = 0
    var computerNum = 0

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
                title = stringResource(R.string.players),
                onBack = onBack,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GameArtworkIcon(gameId = setup.selectedGame, size = 34.dp)
                        SettingsGearButton(
                            onClick = onOpenSettings,
                            tag = "players_settings_icon_button",
                        )
                    }
                },
            )

            Text(
                text = stringResource(R.string.tap_to_edit_name),
                style = MaterialTheme.typography.bodyMedium,
                color = BnTextSecondary,
                modifier = Modifier.padding(bottom = 10.dp),
            )

            val visibleSeats = setup.seats.take(setup.selectedGame.maxPlayers)
            val activeTotal = visibleSeats.count { it.kind != SeatKind.OFF }
            val ludoCorners = if (setup.selectedGame == GameId.LUDO) {
                LudoState.cornersForPlayerCount(activeTotal.coerceIn(2, 4))
            } else emptyList()

            visibleSeats.forEach { seat ->
                val isOff = seat.kind == SeatKind.OFF
                val currentActivePos = if (!isOff) activeIdx++ else seat.seatIndex
                val assignedColorIndex = if (!isOff && setup.selectedGame == GameId.LUDO && currentActivePos < ludoCorners.size) {
                    LudoState.paletteColorIndexForCorner(ludoCorners[currentActivePos])
                } else {
                    currentActivePos
                }
                val seatColor = SeatColors[assignedColorIndex.mod(SeatColors.size)]
                val displayName = when (seat.kind) {
                    SeatKind.COMPUTER -> {
                        computerNum++
                        if (computerNum == 1) "Computer" else "Computer $computerNum"
                    }
                    else -> seat.name
                }
                val badge = when (seat.kind) {
                    SeatKind.HUMAN -> stringResource(R.string.seat_human)
                    SeatKind.COMPUTER -> stringResource(R.string.seat_computer)
                    SeatKind.OFF -> stringResource(R.string.seat_off)
                }
                val canEditName = seat.kind == SeatKind.HUMAN

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isOff) BnSurface.copy(alpha = 0.55f) else BnSurface,
                    border = BorderStroke(1.dp, BnBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seat_row_${seat.seatIndex}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = canEditName) {
                                    editingSeat = seat
                                    editedText = seat.name
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val roleIcon = when (seat.kind) {
                                SeatKind.HUMAN -> Icons.Rounded.Person
                                SeatKind.COMPUTER -> Icons.Rounded.SmartToy
                                SeatKind.OFF -> Icons.Rounded.PersonOff
                            }
                            if (seat.seatIndex == 0 && canEditName) {
                                PlayerAvatar(
                                    displayName = displayName,
                                    ringColor = seatColor,
                                    avatarBitmap = avatarBitmap,
                                    styleIndex = profile.avatarStyleIndex,
                                    size = 36.dp,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(BnIconTileBg)
                                        .border(
                                            width = if (isOff) 1.dp else 1.5.dp,
                                            color = if (isOff) BnBorder else seatColor.copy(alpha = 0.85f),
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = roleIcon,
                                        contentDescription = null,
                                        tint = if (isOff) BnTextSecondary.copy(alpha = 0.55f) else seatColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isOff) BnTextSecondary else BnTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (canEditName) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = BnTextSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val badgeIcon = when (seat.kind) {
                            SeatKind.HUMAN -> Icons.Rounded.Person
                            SeatKind.COMPUTER -> Icons.Rounded.SmartToy
                            SeatKind.OFF -> Icons.Rounded.PersonOff
                        }
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BnIconTileBg)
                                .border(1.dp, if (isOff) BnBorder else BnGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .clickable { onCycleSeatKind(seat.seatIndex) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("seat_kind_toggle_${seat.seatIndex}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = null,
                                tint = if (isOff) BnTextSecondary else BnGold,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOff) BnTextSecondary else BnGold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (activeTotal == 2 && onSwapTwoPlayerColors != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = onSwapTwoPlayerColors,
                        modifier = Modifier.height(48.dp).testTag("players_swap_colors_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = stringResource(R.string.swap_colors),
                            tint = BnGold,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.swap_colors), color = BnGold, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (activeTotal == 2 && setup.selectedGame != GameId.CHESS) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.match_format_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BnTextSecondary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SeriesFormat.entries.forEach { fmt ->
                        PresetChip(
                            label = fmt.displayName,
                            selected = selectedSeriesFormat == fmt,
                            onClick = { onSelectSeriesFormat(fmt) },
                            modifier = Modifier.weight(1f).testTag("series_format_${fmt.name.lowercase()}"),
                        )
                    }
                }
            }

            if (setup.selectedGame != GameId.CHESS) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.turn_timer_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BnTextSecondary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TurnTimerPreset.entries.forEach { preset ->
                        PresetChip(
                            label = preset.displayName,
                            selected = selectedTimerPreset == preset,
                            onClick = { onSelectTimerPreset(preset) },
                            modifier = Modifier.weight(1f).testTag("turn_timer_${preset.name.lowercase()}"),
                        )
                    }
                }
            }

            if (setup.selectedGame == GameId.DOTS_AND_BOXES) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.board_size_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BnTextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(4, 5, 6).forEach { size ->
                        val selected = setup.dotsGridSize == size
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) BnSurface else BnBackground,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) BnGold else BnBorder),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectGridSize(size) }
                                .testTag("grid_size_${size}"),
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${size}×${size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) BnGold else BnTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        GoldPrimaryButton(
            label = stringResource(R.string.start),
            onClick = onStart,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .testTag("players_start_button"),
        )
        Spacer(modifier = Modifier.height(8.dp))
    }

    editingSeat?.let { seat ->
        AlertDialog(
            onDismissRequest = { editingSeat = null },
            containerColor = BnSurface,
            title = { Text(stringResource(R.string.edit_name_title), color = BnTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editedText,
                        onValueChange = { editedText = it.take(16) },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.edit_name_hint), color = BnTextSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = BnTextPrimary,
                            unfocusedTextColor = BnTextPrimary,
                            focusedBorderColor = BnGold,
                            unfocusedBorderColor = BnBorder,
                            cursorColor = BnGold,
                        ),
                        modifier = Modifier.testTag("seat_name_input"),
                    )
                    if (savedGuests.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.saved_guests_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = BnTextSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            savedGuests.take(3).forEach { guest ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = BnBackground,
                                    border = BorderStroke(1.dp, BnBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { editedText = guest },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = guest,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BnTextPrimary,
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove $guest",
                                            tint = BnTextSecondary,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onRemoveSavedGuest(guest) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSeat = null }) {
                    Text(stringResource(R.string.cancel), color = BnTextSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateSeatName(seat.seatIndex, editedText)
                        editingSeat = null
                    },
                ) {
                    Text(stringResource(R.string.save), color = BnGold)
                }
            },
        )
    }
}

@Composable
fun DifficultyScreen(
    setup: SetupUiState,
    settings: AppSettings,
    onBack: () -> Unit,
    onSelectDifficulty: (Difficulty) -> Unit,
    onSelectGridSize: (Int) -> Unit,
    onPlay: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    var isLaunching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val handleDifficultyTap: (Difficulty) -> Unit = { diff ->
        if (!isLaunching) {
            isLaunching = true
            onSelectDifficulty(diff)
            scope.launch {
                try {
                    delay(90L)
                    onPlay()
                } finally {
                    isLaunching = false
                }
            }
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
                .weight(1f)
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            ScreenHeader(
                title = stringResource(R.string.mode_computer),
                onBack = onBack,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GameArtworkIcon(gameId = setup.selectedGame, size = 34.dp)
                        SettingsGearButton(
                            onClick = onOpenSettings,
                            tag = "difficulty_settings_icon_button",
                        )
                    }
                },
            )

            BoardNestOptionCard(
                icon = Icons.Rounded.SignalCellularAlt1Bar,
                title = stringResource(R.string.difficulty_easy),
                selected = setup.selectedDifficulty == Difficulty.EASY,
                onClick = { handleDifficultyTap(Difficulty.EASY) },
                modifier = Modifier.testTag("difficulty_easy"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            BoardNestOptionCard(
                icon = Icons.Rounded.SignalCellularAlt2Bar,
                title = stringResource(R.string.difficulty_medium),
                selected = setup.selectedDifficulty == Difficulty.MEDIUM,
                onClick = { handleDifficultyTap(Difficulty.MEDIUM) },
                modifier = Modifier.testTag("difficulty_medium"),
            )
            Spacer(modifier = Modifier.height(12.dp))

            BoardNestOptionCard(
                icon = Icons.Rounded.SignalCellularAlt,
                title = stringResource(R.string.difficulty_hard),
                selected = setup.selectedDifficulty == Difficulty.HARD,
                onClick = { handleDifficultyTap(Difficulty.HARD) },
                modifier = Modifier.testTag("difficulty_hard"),
            )

            if (setup.selectedGame == GameId.DOTS_AND_BOXES) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.board_size_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BnTextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(4, 5, 6).forEach { size ->
                        val selected = setup.dotsGridSize == size
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) BnSurface else BnBackground,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) BnGold else BnBorder),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectGridSize(size) }
                                .testTag("computer_grid_size_${size}"),
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${size}×${size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) BnGold else BnTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
