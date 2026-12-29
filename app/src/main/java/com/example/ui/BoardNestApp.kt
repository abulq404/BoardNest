package com.example.ui

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.app.session.ActiveResultSummary
import com.example.app.session.CarromSessionUiState
import com.example.app.session.ChessSessionUiState
import com.example.app.session.DotsSessionUiState
import com.example.app.session.LudoSessionUiState
import com.example.app.session.SholoSessionUiState
import com.example.app.session.TicTacToeSessionUiState
import com.example.games.dots.DotsAndBoxesEngine
import com.example.multiplayer.session.MultiplayerSessionManager
import com.example.multiplayer.session.RematchStatus
import com.example.ui.screens.AfkTakeoverBanner
import com.example.ui.screens.CarromScreen
import com.example.ui.screens.ChessScreen
import com.example.ui.screens.DifficultyScreen
import com.example.ui.screens.DotsAndBoxesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HostDisconnectedDialog
import com.example.ui.screens.HostSyncDelayedBanner
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.LudoScreen
import com.example.ui.screens.ModeScreen
import com.example.ui.screens.NearbyScreen
import com.example.ui.screens.PausedScreen
import com.example.ui.screens.PlayersScreen
import com.example.ui.screens.ReconnectingPill
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.components.rememberReducedMotion
import com.example.ui.screens.ResultStandingEntry
import com.example.ui.screens.SholoGutiScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TicTacToeScreen
import com.example.ui.screens.WaitingForHostPill
import com.example.ui.theme.BoardNestTheme
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.core.engine.SeriesFormat
import com.example.core.engine.TurnTimerPreset
import com.example.core.engine.WinReason
import com.example.data.MatchReplayRecord
import com.example.ui.screens.ReplayScreen
import com.example.ui.share.ResultShareCardRenderer
import com.example.ui.share.ShareCardData
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object SplashRoute
@Serializable data object HomeRoute
@Serializable data object ModeRoute
@Serializable data object PlayersRoute
@Serializable data object DifficultyRoute
@Serializable data object NearbyRoute
@Serializable data object LobbyRoute
@Serializable data object DotsGameRoute
@Serializable data object LudoGameRoute
@Serializable data object SholoGutiGameRoute
@Serializable data object CarromGameRoute
@Serializable data object ChessGameRoute
@Serializable data object TicTacToeGameRoute
@Serializable data object PausedRoute
@Serializable data object ResultRoute
@Serializable data object SettingsRoute
@Serializable data object ReplayRoute

private fun routeForGame(gameId: GameId): Any = when (gameId) {
    GameId.LUDO -> LudoGameRoute
    GameId.SHOLO_GUTI -> SholoGutiGameRoute
    GameId.CARROM -> CarromGameRoute
    GameId.CHESS -> ChessGameRoute
    GameId.TIC_TAC_TOE -> TicTacToeGameRoute
    else -> DotsGameRoute
}

@Composable
fun BoardNestApp(
    viewModel: BoardNestViewModel = viewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val avatarBitmap by viewModel.avatarBitmap.collectAsStateWithLifecycle()
    val pendingCropBitmap by viewModel.pendingCropBitmap.collectAsStateWithLifecycle()
    val profileError by viewModel.profileError.collectAsStateWithLifecycle()
    val savedMatch by viewModel.savedMatch.collectAsStateWithLifecycle()
    val setup by viewModel.setup.collectAsStateWithLifecycle()
    val activeGameId by viewModel.activeGameId.collectAsStateWithLifecycle()
    val dotsSession by viewModel.dotsSession.collectAsStateWithLifecycle()
    val ludoSession by viewModel.ludoSession.collectAsStateWithLifecycle()
    val sholoSession by viewModel.sholoSession.collectAsStateWithLifecycle()
    val carromSession by viewModel.carromSession.collectAsStateWithLifecycle()
    val chessSession by viewModel.chessSession.collectAsStateWithLifecycle()
    val ticTacToeSession by viewModel.ticTacToeSession.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastResult.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val savedGuests by viewModel.savedGuests.collectAsStateWithLifecycle()
    val replays by viewModel.replays.collectAsStateWithLifecycle()
    val bluetoothResume by viewModel.bluetoothResume.collectAsStateWithLifecycle()
    val isMpActive by viewModel.isMultiplayerActive.collectAsStateWithLifecycle()
    val nearbyState by viewModel.nearbyState.collectAsStateWithLifecycle()
    val lobbyState by viewModel.lobbyState.collectAsStateWithLifecycle()
    val mpOverlay by viewModel.mpOverlayState.collectAsStateWithLifecycle()
    val mpDotsState by viewModel.mpDotsState.collectAsStateWithLifecycle()
    val mpLudoState by viewModel.mpLudoState.collectAsStateWithLifecycle()
    val mpSholoState by viewModel.mpSholoState.collectAsStateWithLifecycle()
    val mpSholoSelected by viewModel.mpSholoSelectedNode.collectAsStateWithLifecycle()
    val mpCarromState by viewModel.mpCarromState.collectAsStateWithLifecycle()
    val mpChessState by viewModel.mpChessState.collectAsStateWithLifecycle()
    val mpChessSelected by viewModel.mpChessSelectedSquare.collectAsStateWithLifecycle()
    val mpChessPromotion by viewModel.mpChessPromotion.collectAsStateWithLifecycle()
    val mpTicTacToeState by viewModel.mpTicTacToeState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    viewModel.saveOnStop()
                    viewModel.onAppBackgrounded()
                }
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BoardNestTheme {
        val navController = rememberNavController()
        val reducedMotion = rememberReducedMotion() || settings.batterySaverEnabled
        val context = LocalContext.current
        val appScope = rememberCoroutineScope()
        var autoPausedForSettings by remember { mutableStateOf(false) }
        var selectedReplay by remember { mutableStateOf<MatchReplayRecord?>(null) }
        var selectedSeriesFormat by remember { mutableStateOf(SeriesFormat.SINGLE) }
        var selectedTimerPreset by remember { mutableStateOf(TurnTimerPreset.NORMAL) }

        val openSettings: (Boolean) -> Unit = { fromActiveGame ->
            viewModel.playTap()
            if (fromActiveGame && !isMpActive) {
                viewModel.setMatchPaused(true)
                autoPausedForSettings = true
            } else {
                autoPausedForSettings = false
            }
            navController.navigate(SettingsRoute) {
                launchSingleTop = true
            }
        }

        LaunchedEffect(Unit) {
            viewModel.mpEvents.collect { event ->
                when (event) {
                    MultiplayerSessionManager.SessionEvent.OpenLobby -> {
                        navController.navigate(LobbyRoute) { launchSingleTop = true }
                    }
                    is MultiplayerSessionManager.SessionEvent.MatchStarted -> {
                        navController.navigate(routeForGame(event.gameId)) {
                            popUpTo(HomeRoute) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                    MultiplayerSessionManager.SessionEvent.HostClosedRoom -> Unit
                    MultiplayerSessionManager.SessionEvent.ReturnToNearby -> {
                        navController.popBackStack(NearbyRoute, inclusive = false)
                    }
                    is MultiplayerSessionManager.SessionEvent.Kicked -> {
                        navController.navigate(HomeRoute) { popUpTo(HomeRoute) { inclusive = true } }
                    }
                }
            }
        }

        val mpDotsOutcome = androidx.compose.runtime.remember(mpDotsState) {
            mpDotsState?.let { DotsAndBoxesEngine().isTerminal(it) }
        }
        val mpLudoOutcome = androidx.compose.runtime.remember(mpLudoState) {
            mpLudoState?.let { viewModel.ludoEngine.isTerminal(it) }
        }
        val mpSholoOutcome = androidx.compose.runtime.remember(mpSholoState) {
            mpSholoState?.let { viewModel.sholoEngine.isTerminal(it) }
        }
        val mpCarromOutcome = androidx.compose.runtime.remember(mpCarromState) {
            mpCarromState?.let { viewModel.carromEngine.isTerminal(it) }
        }
        val mpChessOutcome = androidx.compose.runtime.remember(mpChessState) {
            mpChessState?.let { viewModel.chessEngine.isTerminal(it) }
        }
        val mpTicTacToeOutcome = androidx.compose.runtime.remember(mpTicTacToeState) {
            mpTicTacToeState?.let { viewModel.ticTacToeEngine.isTerminal(it) }
        }
        val isLiveMpMatch = isMpActive && (
            (mpDotsState != null && mpDotsOutcome == null) ||
                (mpLudoState != null && mpLudoOutcome == null) ||
                (mpSholoState != null && mpSholoOutcome == null) ||
                (mpCarromState != null && mpCarromOutcome == null) ||
                (mpChessState != null && mpChessOutcome == null) ||
                (mpTicTacToeState != null && mpTicTacToeOutcome == null)
            )

        LaunchedEffect(
            dotsSession.outcome,
            ludoSession.outcome,
            sholoSession.outcome,
            carromSession.outcome,
            chessSession.outcome,
            ticTacToeSession.outcome,
            mpDotsOutcome,
            mpLudoOutcome,
            mpSholoOutcome,
            mpCarromOutcome,
            mpChessOutcome,
            mpTicTacToeOutcome,
            isMpActive,
        ) {
            val dest = navController.currentBackStackEntry?.destination ?: return@LaunchedEffect
            when {
                !isMpActive && dotsSession.outcome != null && dest.hasRoute<DotsGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(DotsGameRoute) { inclusive = true } }
                }
                !isMpActive && ludoSession.outcome != null && dest.hasRoute<LudoGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(LudoGameRoute) { inclusive = true } }
                }
                !isMpActive && sholoSession.outcome != null && dest.hasRoute<SholoGutiGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(SholoGutiGameRoute) { inclusive = true } }
                }
                !isMpActive && carromSession.outcome != null && dest.hasRoute<CarromGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(CarromGameRoute) { inclusive = true } }
                }
                !isMpActive && chessSession.outcome != null && dest.hasRoute<ChessGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(ChessGameRoute) { inclusive = true } }
                }
                !isMpActive && ticTacToeSession.outcome != null && dest.hasRoute<TicTacToeGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(TicTacToeGameRoute) { inclusive = true } }
                }
                isMpActive && mpDotsOutcome != null && dest.hasRoute<DotsGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(DotsGameRoute) { inclusive = true } }
                }
                isMpActive && mpLudoOutcome != null && dest.hasRoute<LudoGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(LudoGameRoute) { inclusive = true } }
                }
                isMpActive && mpSholoOutcome != null && dest.hasRoute<SholoGutiGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(SholoGutiGameRoute) { inclusive = true } }
                }
                isMpActive && mpCarromOutcome != null && dest.hasRoute<CarromGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(CarromGameRoute) { inclusive = true } }
                }
                isMpActive && mpChessOutcome != null && dest.hasRoute<ChessGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(ChessGameRoute) { inclusive = true } }
                }
                isMpActive && mpTicTacToeOutcome != null && dest.hasRoute<TicTacToeGameRoute>() -> {
                    navController.navigate(ResultRoute) { popUpTo(TicTacToeGameRoute) { inclusive = true } }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            NavHost(
                navController = navController,
                startDestination = SplashRoute,
                enterTransition = {
                    if (reducedMotion) EnterTransition.None
                    else fadeIn(animationSpec = tween(220)) + slideInHorizontally(tween(220)) { it / 14 }
                },
                exitTransition = {
                    if (reducedMotion) ExitTransition.None
                    else fadeOut(animationSpec = tween(180)) + slideOutHorizontally(tween(180)) { -it / 18 }
                },
                popEnterTransition = {
                    if (reducedMotion) EnterTransition.None
                    else fadeIn(animationSpec = tween(220)) + slideInHorizontally(tween(220)) { -it / 18 }
                },
                popExitTransition = {
                    if (reducedMotion) ExitTransition.None
                    else fadeOut(animationSpec = tween(180)) + slideOutHorizontally(tween(180)) { it / 14 }
                },
            ) {
                composable<SplashRoute>(
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                ) {
                    SplashScreen(
                        onFinished = {
                            navController.navigate(HomeRoute) {
                                popUpTo(SplashRoute) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable<HomeRoute>(
                    enterTransition = {
                        if (initialState.destination.hasRoute<SplashRoute>()) {
                            EnterTransition.None
                        } else {
                            fadeIn(animationSpec = tween(160))
                        }
                    },
                ) {
                    HomeScreen(
                        savedMatch = savedMatch,
                        settings = settings,
                        bluetoothResume = bluetoothResume,
                        onReconnectBluetoothResume = {
                            bluetoothResume?.let { rec ->
                                viewModel.selectGame(rec.gameId)
                                viewModel.selectMode(MatchMode.BLUETOOTH)
                                viewModel.openNearbySession()
                                navController.navigate(NearbyRoute) { launchSingleTop = true }
                            }
                        },
                        onFinishBluetoothResumeVsAi = {
                            bluetoothResume?.let { rec ->
                                viewModel.selectGame(rec.gameId)
                                viewModel.selectMode(MatchMode.COMPUTER)
                                viewModel.dismissBluetoothResume()
                                navController.navigate(DifficultyRoute) { launchSingleTop = true }
                            }
                        },
                        onDismissBluetoothResume = { viewModel.dismissBluetoothResume() },
                        onResumeSaved = {
                            val resumed = viewModel.resumeSavedMatch()
                            if (resumed != null) {
                                navController.navigate(routeForGame(resumed)) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onDiscardSaved = { viewModel.discardSavedMatch() },
                        onSelectGame = { gameId ->
                            viewModel.selectGame(gameId)
                            navController.navigate(ModeRoute) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSettings = { openSettings(false) },
                    )
                }

                composable<ModeRoute> {
                    ModeScreen(
                        setup = setup,
                        settings = settings,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { openSettings(false) },
                        onSelectMode = { viewModel.selectMode(it) },
                        onApplyLudoPreset = { viewModel.applyLudoPreset(it) },
                        onToggleLudoExitOneOrSix = { viewModel.toggleLudoExitOneOrSix() },
                        onToggleLudoBlockade = { viewModel.toggleLudoBlockade() },
                        onToggleLudoMustCut = { viewModel.toggleLudoMustCut() },
                        onToggleLudoCancelStreak = { viewModel.toggleLudoCancelStreak() },
                        onToggleSholoForced = { viewModel.toggleSholoForcedCapture() },
                        onToggleSholoQuickRace = { viewModel.toggleSholoQuickRace() },
                        onSelectCarromPreset = { viewModel.selectCarromPreset(it) },
                        onSelectChessClock = { viewModel.selectChessClock(it) },
                        onSelectTicTacToeVariant = { viewModel.selectTicTacToeVariant(it) },
                        onModeChosen = { mode ->
                            when (mode) {
                                MatchMode.COMPUTER -> navController.navigate(DifficultyRoute) { launchSingleTop = true }
                                MatchMode.BLUETOOTH -> {
                                    viewModel.openNearbySession()
                                    navController.navigate(NearbyRoute) { launchSingleTop = true }
                                }
                                else -> navController.navigate(PlayersRoute) { launchSingleTop = true }
                            }
                        },
                    )
                }

                composable<NearbyRoute> {
                    NearbyScreen(
                        gameId = setup.selectedGame,
                        matchMode = setup.selectedMode,
                        state = nearbyState,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        batterySaverEnabled = settings.batterySaverEnabled,
                        onBack = {
                            viewModel.leaveMultiplayerSession()
                            navController.popBackStack()
                        },
                        onSelectTab = { viewModel.setNearbyTab(it) },
                        onStartScan = { viewModel.startNearbyScan() },
                        onHostRoom = { viewModel.hostNearbyRoom() },
                        onConnectPairedBluetooth = { viewModel.connectPairedBluetoothDevice(it) },
                        onFindUnpairedPhones = { viewModel.findUnpairedBluetoothPhones() },
                        onRefreshPairedDevices = { viewModel.refreshPairedBluetoothDevices() },
                        onCancelConnect = { viewModel.cancelNearbyConnect() },
                        onUpdateProfileName = {
                            viewModel.updateProfileDisplayName(it)
                            viewModel.syncMultiplayerProfile()
                        },
                        onPhotoPicked = { viewModel.setProfilePhoto(it) },
                        onOpenSettings = { openSettings(false) },
                    )
                }

                composable<LobbyRoute> {
                    LobbyScreen(
                        lobby = lobbyState,
                        profile = profile,
                        localAvatarBitmap = avatarBitmap,
                        onLeaveConfirmed = {
                            viewModel.leaveMultiplayerSession()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                        onAddComputer = { viewModel.addLobbyComputer() },
                        onRemoveSeat = { viewModel.removeLobbySeat(it) },
                        onToggleReady = { viewModel.toggleLobbyReady() },
                        onUpdateRules = { viewModel.updateLobbyRules(it) },
                        onStartMatch = { viewModel.startMultiplayerMatch() },
                        onSwapColors = { viewModel.swapLobbyColors() },
                        onUpdateProfileName = {
                            viewModel.updateProfileDisplayName(it)
                            viewModel.syncMultiplayerProfile()
                        },
                        onPhotoPicked = {
                            viewModel.setProfilePhoto(it)
                            viewModel.syncMultiplayerProfile()
                        },
                        onOpenSettings = { openSettings(false) },
                    )
                }

                composable<PlayersRoute> {
                    PlayersScreen(
                        setup = setup,
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        savedGuests = savedGuests,
                        onRemoveSavedGuest = { viewModel.removeSavedGuestName(it) },
                        onSwapTwoPlayerColors = { viewModel.swapLobbyColors() },
                        selectedSeriesFormat = selectedSeriesFormat,
                        onSelectSeriesFormat = { selectedSeriesFormat = it },
                        selectedTimerPreset = selectedTimerPreset,
                        onSelectTimerPreset = { selectedTimerPreset = it },
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { openSettings(false) },
                        onCycleSeatKind = { viewModel.cycleSeatKind(it) },
                        onUpdateSeatName = { idx, name ->
                            viewModel.updateSeatName(idx, name)
                            if (idx > 0 && name.isNotBlank()) viewModel.addSavedGuestName(name)
                        },
                        onSelectGridSize = { viewModel.selectDotsGridSize(it) },
                        onStart = {
                            val gameId = viewModel.startConfiguredMatch()
                            navController.navigate(routeForGame(gameId)) {
                                popUpTo(HomeRoute) { inclusive = false }
                            }
                        },
                    )
                }

                composable<DifficultyRoute> {
                    DifficultyScreen(
                        setup = setup,
                        settings = settings,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { openSettings(false) },
                        onSelectDifficulty = { viewModel.selectDifficulty(it) },
                        onSelectGridSize = { viewModel.selectDotsGridSize(it) },
                        onPlay = {
                            val gameId = viewModel.startConfiguredMatch()
                            navController.navigate(routeForGame(gameId)) {
                                popUpTo(HomeRoute) { inclusive = false }
                            }
                        },
                    )
                }

                composable<DotsGameRoute> {
                    val effectiveDotsSession = if (isMpActive) {
                        DotsSessionUiState(
                            state = mpDotsState,
                            mode = setup.selectedMode,
                            outcome = mpDotsOutcome,
                            turnTimeRemainingSec = mpDotsState?.timeRemainingSec ?: 0,
                            turnTimeTotalSec = 20,
                            toastMessageKey = mpOverlay.toastMessage,
                        )
                    } else dotsSession
                    DotsAndBoxesScreen(
                        session = effectiveDotsSession,
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        localSeatIndex = if (isMpActive) mpOverlay.localSeatIndex else 0,
                        isMultiplayer = isMpActive,
                        connectionStatus = if (isMpActive) mpOverlay.connectionStatus else null,
                        multiplayerOverlayTop = if (isMpActive) {
                            {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    ReconnectingPill(secondsLeft = mpOverlay.reconnectingSecondsLeft)
                                    AfkTakeoverBanner(
                                        prompt = mpOverlay.afkPrompt,
                                        isHost = mpOverlay.isHost,
                                        onHandToComputer = { mpOverlay.afkPrompt?.let { viewModel.handoverAfkSeat(it.seatIndex) } },
                                        onWait = { viewModel.dismissAfkPrompt() },
                                    )
                                }
                            }
                        } else null,
                        onEdgeTapped = { if (isMpActive) viewModel.onMpEdgeTap(it) else viewModel.onEdgeTapped(it) },
                        onBlockedEdgeTouch = { if (!isMpActive) viewModel.playBlockedTick() },
                        onOpenSettings = { openSettings(true) },
                        onPause = {
                            if (!isMpActive) viewModel.setMatchPaused(true)
                            navController.navigate(PausedRoute)
                        },
                        onExitZeroMove = {
                            if (isMpActive) viewModel.leaveMultiplayerSession() else viewModel.exitWithoutSavingMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                    )
                }

                composable<LudoGameRoute> {
                    val effectiveLudoSession = if (isMpActive) {
                        LudoSessionUiState(
                            state = mpLudoState,
                            mode = setup.selectedMode,
                            outcome = mpLudoOutcome,
                            dieDisplayValue = mpLudoState?.currentRoll ?: 6,
                            turnTimeRemainingSec = mpLudoState?.timeRemainingSec ?: 0,
                            turnTimeTotalSec = 30,
                            toastMessageKey = mpOverlay.toastMessage,
                        )
                    } else ludoSession
                    LudoScreen(
                        session = effectiveLudoSession,
                        engine = viewModel.ludoEngine,
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        localSeatIndex = if (isMpActive) mpOverlay.localSeatIndex else 0,
                        isMultiplayer = isMpActive,
                        pendingRollAck = isMpActive && mpOverlay.pendingRollAck,
                        connectionStatus = if (isMpActive) mpOverlay.connectionStatus else null,
                        multiplayerOverlayTop = if (isMpActive) {
                            {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    ReconnectingPill(secondsLeft = mpOverlay.reconnectingSecondsLeft)
                                    WaitingForHostPill(
                                        visible = mpOverlay.guestWaitingForHost && !mpOverlay.hostSyncDelayed,
                                        text = stringResource(R.string.mp_waiting_for_host),
                                    )
                                    HostSyncDelayedBanner(
                                        visible = mpOverlay.hostSyncDelayed,
                                        onRetry = { viewModel.retryMpSync() },
                                        onLeave = {
                                            viewModel.leaveMultiplayerSession()
                                            navController.navigate(HomeRoute) {
                                                popUpTo(HomeRoute) { inclusive = true }
                                            }
                                        },
                                    )
                                    AfkTakeoverBanner(
                                        prompt = mpOverlay.afkPrompt,
                                        isHost = mpOverlay.isHost,
                                        onHandToComputer = { mpOverlay.afkPrompt?.let { viewModel.handoverAfkSeat(it.seatIndex) } },
                                        onWait = { viewModel.dismissAfkPrompt() },
                                    )
                                }
                            }
                        } else null,
                        onRollDie = { if (isMpActive) viewModel.onMpLudoRoll() else viewModel.onLudoRoll() },
                        onTokenTap = { if (isMpActive) viewModel.onMpLudoTokenTap(it) else viewModel.onLudoTokenTap(it) },
                        onBlockedTap = { if (!isMpActive) viewModel.playBlockedTick() },
                        onDieSettled = { if (!isMpActive) viewModel.onLudoDieSettled() },
                        onOpenSettings = { openSettings(true) },
                        onPause = {
                            if (!isMpActive) viewModel.setMatchPaused(true)
                            navController.navigate(PausedRoute)
                        },
                        onExitZeroMove = {
                            if (isMpActive) viewModel.leaveMultiplayerSession() else viewModel.exitWithoutSavingMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                    )
                }

                composable<SholoGutiGameRoute> {
                    val effectiveSholoSession = if (isMpActive) {
                        SholoSessionUiState(
                            state = mpSholoState,
                            mode = setup.selectedMode,
                            outcome = mpSholoOutcome,
                            selectedNodeId = mpSholoSelected,
                            turnTimeRemainingSec = mpSholoState?.timeRemainingSec ?: 0,
                            turnTimeTotalSec = 30,
                            toastMessageKey = mpOverlay.toastMessage,
                        )
                    } else sholoSession
                    SholoGutiScreen(
                        session = effectiveSholoSession,
                        engine = viewModel.sholoEngine,
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        localSeatIndex = if (isMpActive) mpOverlay.localSeatIndex else 0,
                        isMultiplayer = isMpActive,
                        connectionStatus = if (isMpActive) mpOverlay.connectionStatus else null,
                        multiplayerOverlayTop = if (isMpActive) {
                            {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    ReconnectingPill(secondsLeft = mpOverlay.reconnectingSecondsLeft)
                                    AfkTakeoverBanner(
                                        prompt = mpOverlay.afkPrompt,
                                        isHost = mpOverlay.isHost,
                                        onHandToComputer = { mpOverlay.afkPrompt?.let { viewModel.handoverAfkSeat(it.seatIndex) } },
                                        onWait = { viewModel.dismissAfkPrompt() },
                                    )
                                }
                            }
                        } else null,
                        onNodeTap = { if (isMpActive) viewModel.onMpSholoNodeTap(it) else viewModel.onSholoNodeTap(it) },
                        onEndChain = { if (isMpActive) viewModel.onMpSholoEndChain() else viewModel.onSholoEndChain() },
                        onOpenSettings = { openSettings(true) },
                        onPause = {
                            if (!isMpActive) viewModel.setMatchPaused(true)
                            navController.navigate(PausedRoute)
                        },
                        onExitZeroMove = {
                            if (isMpActive) viewModel.leaveMultiplayerSession() else viewModel.exitWithoutSavingMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                    )
                }

                composable<CarromGameRoute> {
                    val effectiveCarromSession = if (isMpActive) {
                        CarromSessionUiState(
                            state = mpCarromState,
                            mode = setup.selectedMode,
                            outcome = mpCarromOutcome,
                            turnTimeRemainingSec = mpCarromState?.timeRemainingSec ?: 0,
                            turnTimeTotalSec = 30,
                            toastMessageKey = mpOverlay.toastMessage,
                        )
                    } else carromSession
                    CarromScreen(
                        session = effectiveCarromSession,
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        localSeatIndex = if (isMpActive) mpOverlay.localSeatIndex else 0,
                        isMultiplayer = isMpActive,
                        connectionStatus = if (isMpActive) mpOverlay.connectionStatus else null,
                        multiplayerOverlayTop = if (isMpActive) {
                            {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    ReconnectingPill(secondsLeft = mpOverlay.reconnectingSecondsLeft)
                                    AfkTakeoverBanner(
                                        prompt = mpOverlay.afkPrompt,
                                        isHost = mpOverlay.isHost,
                                        onHandToComputer = { mpOverlay.afkPrompt?.let { viewModel.handoverAfkSeat(it.seatIndex) } },
                                        onWait = { viewModel.dismissAfkPrompt() },
                                    )
                                }
                            }
                        } else null,
                        onShoot = { basePos, dx, dy, power ->
                            if (isMpActive) viewModel.onMpCarromShoot(basePos, dx, dy, power)
                            else viewModel.onCarromShoot(basePos, dx, dy, power)
                        },
                        onPlaybackFinished = { if (!isMpActive) viewModel.onCarromPlaybackFinished() },
                        onPlayClink = { intensity -> if (!isMpActive) viewModel.playCarromClink(intensity) },
                        onPlayPocket = { if (!isMpActive) viewModel.playCarromPocket() },
                        onOpenSettings = { openSettings(true) },
                        onPause = {
                            if (!isMpActive) viewModel.setMatchPaused(true)
                            navController.navigate(PausedRoute)
                        },
                        onExitZeroMove = {
                            if (isMpActive) viewModel.leaveMultiplayerSession() else viewModel.exitWithoutSavingMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                    )
                }

                composable<ChessGameRoute> {
                    val effectiveChessSession = if (isMpActive) {
                        ChessSessionUiState(
                            state = mpChessState,
                            mode = setup.selectedMode,
                            outcome = mpChessOutcome,
                            toastMessageKey = mpOverlay.toastMessage,
                        )
                    } else chessSession
                    ChessScreen(
                        session = effectiveChessSession,
                        engine = viewModel.chessEngine,
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        localSeatIndex = if (isMpActive) mpOverlay.localSeatIndex else 0,
                        isMultiplayer = isMpActive,
                        connectionStatus = if (isMpActive) mpOverlay.connectionStatus else null,
                        selectedSquareOverride = if (isMpActive) mpChessSelected else null,
                        pendingPromotionOverride = if (isMpActive) mpChessPromotion else null,
                        multiplayerOverlayTop = if (isMpActive) {
                            {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    ReconnectingPill(secondsLeft = mpOverlay.reconnectingSecondsLeft)
                                    AfkTakeoverBanner(
                                        prompt = mpOverlay.afkPrompt,
                                        isHost = mpOverlay.isHost,
                                        onHandToComputer = { mpOverlay.afkPrompt?.let { viewModel.handoverAfkSeat(it.seatIndex) } },
                                        onWait = { viewModel.dismissAfkPrompt() },
                                    )
                                }
                            }
                        } else null,
                        onSquareTap = { if (isMpActive) viewModel.onMpChessSquareTap(it) else viewModel.onChessSquareTap(it) },
                        onDragMove = { from, to -> if (isMpActive) viewModel.onMpChessDragMove(from, to) else viewModel.onChessDragMove(from, to) },
                        onSelectPromotion = { if (isMpActive) viewModel.onMpChessPromotionSelect(it) else viewModel.onChessPromotionSelect(it) },
                        onDismissPromotion = { if (isMpActive) viewModel.dismissMpChessPromotion() else viewModel.dismissChessPromotion() },
                        onRespondDraw = { if (isMpActive) viewModel.onMpChessRespondDraw(it) else viewModel.onChessRespondDraw(it) },
                        onOpenSettings = { openSettings(true) },
                        onPause = {
                            if (!isMpActive) viewModel.setMatchPaused(true)
                            navController.navigate(PausedRoute)
                        },
                        onExitZeroMove = {
                            if (isMpActive) viewModel.leaveMultiplayerSession() else viewModel.exitWithoutSavingMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                    )
                }

                composable<TicTacToeGameRoute> {
                    val effectiveTttSession = if (isMpActive) {
                        TicTacToeSessionUiState(
                            state = mpTicTacToeState,
                            mode = setup.selectedMode,
                            outcome = mpTicTacToeOutcome,
                            turnTimeRemainingSec = mpTicTacToeState?.timeRemainingSec ?: 0,
                            turnTimeTotalSec = com.example.games.tictactoe.TicTacToeEngine.TURN_DURATION_SECONDS,
                            toastMessageKey = mpOverlay.toastMessage,
                        )
                    } else ticTacToeSession
                    TicTacToeScreen(
                        session = effectiveTttSession,
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        localSeatIndex = if (isMpActive) mpOverlay.localSeatIndex else 0,
                        isMultiplayer = isMpActive,
                        connectionStatus = if (isMpActive) mpOverlay.connectionStatus else null,
                        multiplayerOverlayTop = if (isMpActive) {
                            {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    ReconnectingPill(secondsLeft = mpOverlay.reconnectingSecondsLeft)
                                    WaitingForHostPill(
                                        visible = mpOverlay.guestWaitingForHost && !mpOverlay.hostSyncDelayed,
                                        text = stringResource(R.string.mp_waiting_for_host),
                                    )
                                    HostSyncDelayedBanner(
                                        visible = mpOverlay.hostSyncDelayed,
                                        onRetry = { viewModel.retryMpSync() },
                                        onLeave = {
                                            viewModel.leaveMultiplayerSession()
                                            navController.navigate(HomeRoute) {
                                                popUpTo(HomeRoute) { inclusive = true }
                                            }
                                        },
                                    )
                                    AfkTakeoverBanner(
                                        prompt = mpOverlay.afkPrompt,
                                        isHost = mpOverlay.isHost,
                                        onHandToComputer = { mpOverlay.afkPrompt?.let { viewModel.handoverAfkSeat(it.seatIndex) } },
                                        onWait = { viewModel.dismissAfkPrompt() },
                                    )
                                }
                            }
                        } else null,
                        onCellTap = { cellIdx ->
                            if (isMpActive) viewModel.onMpTicTacToeCellTap(cellIdx)
                            else viewModel.onTicTacToeCellTap(cellIdx)
                        },
                        onBlockedTap = { if (!isMpActive) viewModel.playBlockedTick() },
                        onOpenSettings = { openSettings(true) },
                        onPause = {
                            if (!isMpActive) viewModel.setMatchPaused(true)
                            navController.navigate(PausedRoute)
                        },
                        onExitZeroMove = {
                            if (isMpActive) viewModel.leaveMultiplayerSession() else viewModel.exitWithoutSavingMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                    )
                }

                composable<PausedRoute> {
                    val effectiveActiveGame = if (isMpActive) lobbyState.gameId else activeGameId
                    PausedScreen(
                        activeGameId = effectiveActiveGame,
                        isMultiplayer = isMpActive,
                        batterySaverEnabled = settings.batterySaverEnabled,
                        onLeaveMultiplayer = {
                            viewModel.leaveMultiplayerSession()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                        onChessOfferDraw = if (effectiveActiveGame == GameId.CHESS) {
                            {
                                if (isMpActive) viewModel.onMpChessOfferDraw() else viewModel.onChessOfferDraw()
                            }
                        } else null,
                        onChessResign = if (effectiveActiveGame == GameId.CHESS) {
                            {
                                if (isMpActive) viewModel.onMpChessResign() else viewModel.onChessResign()
                                navController.popBackStack()
                            }
                        } else null,
                        onResume = {
                            if (!isMpActive) viewModel.setMatchPaused(false)
                            navController.popBackStack()
                        },
                        onRestart = {
                            viewModel.restartMatch()
                            navController.popBackStack()
                        },
                        onSaveAndExit = {
                            viewModel.saveAndExitMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                        onExitWithoutSaving = {
                            viewModel.exitWithoutSavingMatch()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                    )
                }

                composable<ResultRoute> {
                    val mpSummary = if (isMpActive) {
                        val gameId = lobbyState.gameId
                        when (gameId) {
                            GameId.DOTS_AND_BOXES -> {
                                val st = mpDotsState
                                val out = mpDotsOutcome
                                if (st != null && out != null) {
                                    val wIdx = out.winnerSeats.firstOrNull() ?: 0
                                    val wSeat = st.seats.getOrNull(wIdx)
                                    ActiveResultSummary(
                                        gameId = gameId,
                                        outcome = out,
                                        turns = st.turnNumber,
                                        winnerName = wSeat?.name ?: "Player",
                                        winnerColorIndex = wSeat?.colorIndex ?: 0,
                                        winnerSeatIndex = wIdx,
                                        humanWon = out.winnerSeats.contains(mpOverlay.localSeatIndex),
                                        primaryStatLabelKey = "boxes",
                                        primaryStatValue = (st.scores.getOrElse(mpOverlay.localSeatIndex) { 0 }).toString(),
                                        secondaryStatLabelKey = "turns",
                                        secondaryStatValue = st.turnNumber.toString(),
                                        boardLabel = "${st.size}×${st.size}",
                                    )
                                } else null
                            }
                            GameId.LUDO -> {
                                val st = mpLudoState
                                val out = mpLudoOutcome
                                if (st != null && out != null) {
                                    val wIdx = out.winnerSeats.firstOrNull() ?: 0
                                    val wSeat = st.seats.getOrNull(wIdx)
                                    ActiveResultSummary(
                                        gameId = gameId,
                                        outcome = out,
                                        turns = st.turnNumber,
                                        winnerName = wSeat?.name ?: "Player",
                                        winnerColorIndex = wSeat?.colorIndex ?: 0,
                                        winnerSeatIndex = wIdx,
                                        humanWon = out.winnerSeats.contains(mpOverlay.localSeatIndex),
                                        primaryStatLabelKey = "captures",
                                        primaryStatValue = (st.capturesBySeat.getOrElse(mpOverlay.localSeatIndex) { 0 }).toString(),
                                        secondaryStatLabelKey = "turns",
                                        secondaryStatValue = st.turnNumber.toString(),
                                        verifiedRolls = mpOverlay.verifiedRollsCount,
                                        totalRolls = mpOverlay.verifiedRollsCount,
                                    )
                                } else null
                            }
                            GameId.SHOLO_GUTI -> {
                                val st = mpSholoState
                                val out = mpSholoOutcome
                                if (st != null && out != null) {
                                    val wIdx = out.winnerSeats.firstOrNull() ?: 0
                                    val wSeat = st.seats.getOrNull(wIdx)
                                    ActiveResultSummary(
                                        gameId = gameId,
                                        outcome = out,
                                        turns = st.turnNumber,
                                        winnerName = wSeat?.name ?: "Player",
                                        winnerColorIndex = wSeat?.colorIndex ?: 0,
                                        winnerSeatIndex = wIdx,
                                        humanWon = out.winnerSeats.contains(mpOverlay.localSeatIndex),
                                        primaryStatLabelKey = "captures",
                                        primaryStatValue = (st.capturesBySeat.getOrElse(mpOverlay.localSeatIndex) { 0 }).toString(),
                                        secondaryStatLabelKey = "turns",
                                        secondaryStatValue = st.turnNumber.toString(),
                                    )
                                } else null
                            }
                            GameId.CARROM -> {
                                val st = mpCarromState
                                val out = mpCarromOutcome
                                if (st != null && out != null) {
                                    val wIdx = out.winnerSeats.firstOrNull() ?: 0
                                    val wSeat = st.seats.getOrNull(wIdx)
                                    val isPts = st.rules.preset != com.example.games.carrom.CarromPreset.DISC_POOL
                                    ActiveResultSummary(
                                        gameId = gameId,
                                        outcome = out,
                                        turns = st.turnNumber,
                                        winnerName = wSeat?.name ?: "Player",
                                        winnerColorIndex = wSeat?.colorIndex ?: 0,
                                        winnerSeatIndex = wIdx,
                                        humanWon = out.winnerSeats.contains(mpOverlay.localSeatIndex),
                                        primaryStatLabelKey = if (isPts) "points" else "pocketed",
                                        primaryStatValue = if (isPts) {
                                            (st.scores.getOrElse(mpOverlay.localSeatIndex) { 0 }).toString()
                                        } else {
                                            (st.pocketedCountBySeat.getOrElse(mpOverlay.localSeatIndex) { 0 }).toString()
                                        },
                                        secondaryStatLabelKey = "turns",
                                        secondaryStatValue = st.turnNumber.toString(),
                                    )
                                } else null
                            }
                            GameId.CHESS -> {
                                val st = mpChessState
                                val out = mpChessOutcome
                                if (st != null && out != null) {
                                    val wIdx = out.winnerSeats.firstOrNull() ?: 0
                                    val wSeat = st.seats.getOrNull(wIdx)
                                    ActiveResultSummary(
                                        gameId = gameId,
                                        outcome = out,
                                        turns = st.fullMoveNumber,
                                        winnerName = wSeat?.name ?: "Player",
                                        winnerColorIndex = wSeat?.colorIndex ?: 0,
                                        winnerSeatIndex = wIdx,
                                        humanWon = out.winnerSeats.contains(mpOverlay.localSeatIndex),
                                        primaryStatLabelKey = "moves",
                                        primaryStatValue = st.fullMoveNumber.toString(),
                                        secondaryStatLabelKey = "turns",
                                        secondaryStatValue = st.fullMoveNumber.toString(),
                                    )
                                } else null
                            }
                            GameId.TIC_TAC_TOE -> {
                                val st = mpTicTacToeState
                                val out = mpTicTacToeOutcome
                                if (st != null && out != null) {
                                    val wIdx = out.winnerSeats.firstOrNull() ?: 0
                                    val wSeat = st.seats.getOrNull(wIdx)
                                    ActiveResultSummary(
                                        gameId = gameId,
                                        outcome = out,
                                        turns = st.turnNumber - 1,
                                        winnerName = wSeat?.name ?: "Player",
                                        winnerColorIndex = wSeat?.colorIndex ?: 0,
                                        winnerSeatIndex = wIdx,
                                        humanWon = !out.isDraw && out.winnerSeats.contains(mpOverlay.localSeatIndex),
                                        primaryStatLabelKey = "score",
                                        primaryStatValue = (st.scores.getOrElse(mpOverlay.localSeatIndex) { 0 }).toString(),
                                        secondaryStatLabelKey = "turns",
                                        secondaryStatValue = (st.turnNumber - 1).toString(),
                                        boardLabel = if (st.variant == com.example.games.tictactoe.TicTacToeVariant.TWIST) "Twist" else "Classic",
                                    )
                                } else null
                            }
                        }
                    } else null

                    val rematchLabel = when {
                        !isMpActive -> null
                        mpOverlay.isHost && mpOverlay.rematchStatus == RematchStatus.REQUESTED_BY_GUEST ->
                            stringResource(R.string.mp_accept_rematch)
                        !mpOverlay.isHost && mpOverlay.rematchStatus == RematchStatus.WAITING_FOR_HOST ->
                            stringResource(R.string.mp_waiting_for_host)
                        else -> null
                    }
                    val rematchNote = if (isMpActive && mpOverlay.isHost && mpOverlay.rematchStatus == RematchStatus.REQUESTED_BY_GUEST) {
                        stringResource(R.string.mp_guest_wants_rematch, mpOverlay.rematchRequesterName ?: "Player")
                    } else null

                    val effectiveSummary = if (isMpActive) mpSummary else lastResult
                    val localSeatIdx = if (isMpActive) mpOverlay.localSeatIndex else 0
                    val standings = remember(
                        isMpActive,
                        effectiveSummary,
                        dotsSession.state,
                        ludoSession.state,
                        sholoSession.state,
                        carromSession.state,
                        chessSession.state,
                        mpDotsState,
                        mpLudoState,
                        mpSholoState,
                        mpCarromState,
                        mpChessState,
                        mpTicTacToeState,
                    ) {
                        val gId = effectiveSummary?.gameId ?: return@remember emptyList()
                        val outcome = effectiveSummary.outcome
                        when (gId) {
                            GameId.DOTS_AND_BOXES -> {
                                val st = if (isMpActive) mpDotsState else dotsSession.state
                                st?.seats?.mapIndexed { idx, seat ->
                                    val score = st.scores.getOrElse(idx) { 0 }
                                    ResultStandingEntry(
                                        seatIndex = idx,
                                        name = seat.name,
                                        colorIndex = seat.colorIndex,
                                        sortScore = score,
                                        scoreKind = "boxes",
                                        scoreValue = score,
                                        isWinner = !outcome.isDraw && outcome.winnerSeats.contains(idx),
                                        isLocalUser = idx == localSeatIdx,
                                    )
                                }?.sortedByDescending { it.sortScore }.orEmpty()
                            }
                            GameId.LUDO -> {
                                val st = if (isMpActive) mpLudoState else ludoSession.state
                                st?.seats?.mapIndexed { idx, seat ->
                                    val homeCount = st.tokenProgress.getOrNull(idx)?.count { it == com.example.games.ludo.LudoState.HOME_PROGRESS } ?: 0
                                    val isWin = !outcome.isDraw && outcome.winnerSeats.contains(idx)
                                    ResultStandingEntry(
                                        seatIndex = idx,
                                        name = seat.name,
                                        colorIndex = seat.colorIndex,
                                        sortScore = (if (isWin) 100 else 0) + homeCount * 10 + st.capturesBySeat.getOrElse(idx) { 0 },
                                        scoreKind = "home",
                                        scoreValue = homeCount,
                                        isWinner = isWin,
                                        isLocalUser = idx == localSeatIdx,
                                    )
                                }?.sortedByDescending { it.sortScore }.orEmpty()
                            }
                            GameId.SHOLO_GUTI -> {
                                val st = if (isMpActive) mpSholoState else sholoSession.state
                                st?.seats?.mapIndexed { idx, seat ->
                                    val caps = st.capturesBySeat.getOrElse(idx) { 0 }
                                    ResultStandingEntry(
                                        seatIndex = idx,
                                        name = seat.name,
                                        colorIndex = seat.colorIndex,
                                        sortScore = caps,
                                        scoreKind = "captures",
                                        scoreValue = caps,
                                        isWinner = !outcome.isDraw && outcome.winnerSeats.contains(idx),
                                        isLocalUser = idx == localSeatIdx,
                                    )
                                }?.sortedByDescending { it.sortScore }.orEmpty()
                            }
                            GameId.CARROM -> {
                                val st = if (isMpActive) mpCarromState else carromSession.state
                                val isPts = st?.rules?.preset != com.example.games.carrom.CarromPreset.DISC_POOL
                                st?.seats?.mapIndexed { idx, seat ->
                                    val v = if (isPts) st.scores.getOrElse(idx) { 0 } else st.pocketedCountBySeat.getOrElse(idx) { 0 }
                                    ResultStandingEntry(
                                        seatIndex = idx,
                                        name = seat.name,
                                        colorIndex = seat.colorIndex,
                                        sortScore = v,
                                        scoreKind = if (isPts) "points" else "pocketed",
                                        scoreValue = v,
                                        isWinner = !outcome.isDraw && outcome.winnerSeats.contains(idx),
                                        isLocalUser = idx == localSeatIdx,
                                    )
                                }?.sortedByDescending { it.sortScore }.orEmpty()
                            }
                            GameId.CHESS -> {
                                val st = if (isMpActive) mpChessState else chessSession.state
                                st?.seats?.mapIndexed { idx, seat ->
                                    val isWin = !outcome.isDraw && outcome.winnerSeats.contains(idx)
                                    ResultStandingEntry(
                                        seatIndex = idx,
                                        name = seat.name,
                                        colorIndex = seat.colorIndex,
                                        sortScore = if (isWin) 1 else 0,
                                        scoreKind = "moves",
                                        scoreValue = st.fullMoveNumber,
                                        isWinner = isWin,
                                        isLocalUser = idx == localSeatIdx,
                                    )
                                }?.sortedByDescending { it.sortScore }.orEmpty()
                            }
                            GameId.TIC_TAC_TOE -> {
                                val st = if (isMpActive) mpTicTacToeState else ticTacToeSession.state
                                st?.seats?.mapIndexed { idx, seat ->
                                    val score = st.scores.getOrElse(idx) { 0 }
                                    val isWin = !outcome.isDraw && outcome.winnerSeats.contains(idx)
                                    ResultStandingEntry(
                                        seatIndex = idx,
                                        name = seat.name,
                                        colorIndex = seat.colorIndex,
                                        sortScore = score * 10 + (if (isWin) 1 else 0),
                                        scoreKind = "score",
                                        scoreValue = score,
                                        isWinner = isWin,
                                        isLocalUser = idx == localSeatIdx,
                                    )
                                }?.sortedByDescending { it.sortScore }.orEmpty()
                            }
                            else -> emptyList()
                        }
                    }

                    val latestReplay = remember(replays, effectiveSummary?.gameId) {
                        val gId = effectiveSummary?.gameId
                        if (gId == GameId.CHESS || gId == GameId.SHOLO_GUTI) {
                            replays.firstOrNull { it.gameId == gId }
                        } else null
                    }
                    val shareGameTitle = effectiveSummary?.gameId?.let {
                        com.example.ui.screens.gameDisplayName(it)
                    } ?: "BoardNest"

                    ResultScreen(
                        summary = effectiveSummary,
                        stats = stats,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        standings = standings,
                        isMultiplayer = isMpActive,
                        fairDiceVerifiedCount = if (isMpActive) mpOverlay.verifiedRollsCount else 0,
                        fairDiceMismatch = if (isMpActive) mpOverlay.hasIntegrityMismatch else false,
                        rematchLabelOverride = rematchLabel,
                        rematchEnabled = !(isMpActive && !mpOverlay.isHost && mpOverlay.rematchStatus == RematchStatus.WAITING_FOR_HOST),
                        rematchNote = rematchNote,
                        batterySaverEnabled = settings.batterySaverEnabled,
                        winReasonText = effectiveSummary?.let { WinReason.resolve(it.gameId, it.outcome.isDraw, it.outcome.reason).label },
                        onReplay = if (latestReplay != null) {
                            {
                                selectedReplay = latestReplay
                                navController.navigate(ReplayRoute) { launchSingleTop = true }
                            }
                        } else null,
                        onShareResult = if (effectiveSummary != null) {
                            {
                                appScope.launch {
                                    val playersLine = standings.take(2).joinToString(" vs ") { it.name }
                                        .ifBlank { profile.safeDisplayName() }
                                    val scoreLine = standings.take(2).joinToString(" – ") { it.scoreValue.toString() }
                                        .ifBlank { effectiveSummary.primaryStatValue }
                                    val headline = when {
                                        effectiveSummary.outcome.isDraw -> "Draw"
                                        effectiveSummary.humanWon -> "Victory"
                                        else -> "${effectiveSummary.winnerName} Won"
                                    }
                                    ResultShareCardRenderer.renderAndShare(
                                        context = context,
                                        data = ShareCardData(
                                            gameId = effectiveSummary.gameId,
                                            gameTitle = shareGameTitle,
                                            headline = headline,
                                            winReason = WinReason.resolve(
                                                effectiveSummary.gameId,
                                                effectiveSummary.outcome.isDraw,
                                                effectiveSummary.outcome.reason,
                                            ).label,
                                            playersLine = playersLine,
                                            scoreLine = scoreLine,
                                        ),
                                    )
                                }
                            }
                        } else null,
                        onRematch = {
                            if (isMpActive) {
                                if (mpOverlay.isHost && mpOverlay.rematchStatus == RematchStatus.REQUESTED_BY_GUEST) {
                                    viewModel.acceptMpRematch()
                                } else {
                                    viewModel.requestMpRematch()
                                }
                            } else {
                                val restarted = viewModel.restartMatch() ?: activeGameId ?: GameId.DOTS_AND_BOXES
                                navController.navigate(routeForGame(restarted)) {
                                    popUpTo(HomeRoute) { inclusive = false }
                                }
                            }
                        },
                        onHome = {
                            if (isMpActive) viewModel.leaveMultiplayerSession() else viewModel.returnHomeFromResult()
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        },
                        onOpenSettings = { openSettings(false) },
                    )
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        settings = settings,
                        profile = profile,
                        avatarBitmap = avatarBitmap,
                        profileError = profileError,
                        isLiveMultiplayer = isLiveMpMatch,
                        stats = stats,
                        replays = replays,
                        onSelectFrameStyle = { viewModel.setAvatarFrameStyle(it) },
                        onVolumeChange = { viewModel.setVolumePercent(it) },
                        onPreviewVolumeTick = { viewModel.previewVolumeTick() },
                        onToggleBatterySaver = { viewModel.setBatterySaverEnabled(!settings.batterySaverEnabled) },
                        onSelectBoardTheme = { viewModel.setBoardTheme(it) },
                        onSelectDiceStyle = { viewModel.setDiceStyle(it) },
                        onSelectChessPieceSet = { viewModel.setChessPieceSet(it) },
                        onOpenReplay = { rec ->
                            selectedReplay = rec
                            navController.navigate(ReplayRoute) { launchSingleTop = true }
                        },
                        onBack = {
                            if (autoPausedForSettings) {
                                viewModel.setMatchPaused(false)
                                autoPausedForSettings = false
                            }
                            navController.popBackStack()
                        },
                        onUpdateProfileName = {
                            viewModel.updateProfileDisplayName(it)
                            if (isMpActive) viewModel.syncMultiplayerProfile()
                        },
                        onPhotoPicked = {
                            viewModel.setProfilePhoto(it)
                            if (isMpActive) viewModel.syncMultiplayerProfile()
                        },
                        onRemovePhoto = { viewModel.removeProfilePhoto() },
                        onCycleAvatarStyle = { viewModel.cycleAvatarStyle() },
                        onClearProfileError = { viewModel.clearProfileError() },
                        onToggleSound = { viewModel.toggleSound() },
                        onToggleVibration = { viewModel.toggleVibration() },
                        onToggleFaceToFace = { viewModel.toggleFaceToFace() },
                        onToggleMoveHints = { viewModel.toggleMoveHints() },
                        onToggleColorBlind = { viewModel.toggleColorBlindMarks() },
                    )
                }

                composable<ReplayRoute> {
                    val rec = selectedReplay
                    if (rec != null) {
                        ReplayScreen(
                            record = rec,
                            boardTheme = settings.boardTheme,
                            chessPieceSet = settings.chessPieceSet,
                            onBack = { navController.popBackStack() },
                            onOpenSettings = { openSettings(false) },
                        )
                    }
                }
            }

            HostDisconnectedDialog(
                visible = isMpActive && (lobbyState.hostDisconnected || mpOverlay.hostDisconnected),
                onReturnHome = {
                    viewModel.leaveMultiplayerSession()
                    navController.navigate(HomeRoute) {
                        popUpTo(HomeRoute) { inclusive = true }
                    }
                },
            )

            pendingCropBitmap?.let { cropBmp ->
                com.example.ui.components.AvatarCropperDialog(
                    sourceBitmap = cropBmp,
                    onCancel = { viewModel.cancelAvatarCropper() },
                    onSave = { diameterPx, transform ->
                        viewModel.saveCroppedAvatar(diameterPx, transform)
                    },
                )
            }
        }
    }
}
