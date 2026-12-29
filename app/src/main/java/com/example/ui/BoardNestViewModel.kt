package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.app.session.ActiveResultSummary
import com.example.app.session.CarromSessionUiState
import com.example.app.session.ChessSessionUiState
import com.example.app.session.DotsSessionUiState
import com.example.app.session.GameSessionController
import com.example.app.session.LudoSessionUiState
import com.example.app.session.SholoSessionUiState
import com.example.app.session.TicTacToeSessionUiState
import com.example.core.engine.Difficulty
import com.example.core.engine.GameId
import com.example.core.engine.GameSnapshot
import com.example.core.engine.MatchMode
import com.example.core.engine.PlayerSeat
import com.example.core.engine.RuleConfig
import com.example.core.engine.SeatKind
import com.example.data.AppSettings
import com.example.data.BoardNestRepository
import com.example.data.PlayerProfile
import com.example.data.ProfileAvatarStore
import com.example.data.StatsState
import com.example.feedback.FeedbackManager
import com.example.games.carrom.CarromEngine
import com.example.games.chess.ChessEngine
import com.example.games.chess.ChessHitTester
import com.example.games.chess.ChessMove
import com.example.games.chess.ChessPieceType
import com.example.games.dots.DotsEdgeMove
import com.example.games.ludo.LudoEngine
import com.example.games.ludo.LudoRules
import com.example.games.shologuti.SholoGutiEngine
import com.example.games.shologuti.SholoGutiMove
import com.example.games.shologuti.SholoGutiRules
import com.example.games.tictactoe.TicTacToeEngine
import com.example.multiplayer.protocol.LobbyRulesDto
import com.example.multiplayer.protocol.PeerProfileDto
import com.example.multiplayer.protocol.ProfileValidator
import com.example.multiplayer.protocol.TransportType
import com.example.multiplayer.session.LobbyUiState
import com.example.multiplayer.session.MultiplayerGameOverlayState
import com.example.multiplayer.session.MultiplayerSessionHolder
import com.example.multiplayer.session.MultiplayerSessionManager
import com.example.multiplayer.session.NearbyTab
import com.example.multiplayer.session.NearbyUiState
import com.example.data.AvatarCropMath
import com.example.data.AvatarFrameStyle
import com.example.data.BluetoothResumeRecord
import com.example.data.BoardThemeId
import com.example.data.ChessPieceSetId
import com.example.data.DiceStyleId
import com.example.data.MatchReplayRecord
import com.example.data.SavedGuestsStore
import com.example.multiplayer.session.QuickReaction
import com.example.multiplayer.transport.BluetoothRfcommTransport
import com.example.multiplayer.transport.DiscoveredRoom
import com.example.multiplayer.transport.LoopbackFakeTransport
import com.example.multiplayer.transport.LoopbackHub
import com.example.multiplayer.transport.NearbyPermissionHelper
import com.example.multiplayer.transport.PairedBluetoothDeviceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

data class SetupUiState(
    val selectedGame: GameId = GameId.DOTS_AND_BOXES,
    val selectedMode: MatchMode = MatchMode.COMPUTER,
    val selectedDifficulty: Difficulty = Difficulty.MEDIUM,
    val dotsGridSize: Int = 5,
    val variantPreset: String = "CLASSIC",
    val ludoExitOneOrSix: Boolean = false,
    val ludoBlockadeEnabled: Boolean = true,
    val ludoMustCutBeforeHome: Boolean = false,
    val ludoCancelStreak: Boolean = false,
    val sholoForcedCapture: Boolean = false,
    val sholoQuickRace8: Boolean = false,
    val carromPreset: String = "CLASSIC",
    val chessClockSeconds: Int = 600,
    val ticTacToeVariant: String = "CLASSIC",
    val seats: List<PlayerSeat> = listOf(
        PlayerSeat(0, "Player 1", SeatKind.HUMAN, colorIndex = 0, isHost = true, isReady = true),
        PlayerSeat(1, "Player 2", SeatKind.COMPUTER, colorIndex = 1, isHost = false, isReady = true),
        PlayerSeat(2, "Player 3", SeatKind.OFF, colorIndex = 2, isHost = false, isReady = true),
        PlayerSeat(3, "Player 4", SeatKind.OFF, colorIndex = 3, isHost = false, isReady = true),
    ),
) {
    /**
     * Build the clean, contiguous active seat list for starting a match:
     * - Off seats removed BEFORE engine init.
     * - Capped cleanly to selectedGame.maxPlayers.
     * - Seat 0 uses the user's saved profile displayName when Human.
     * - Computer seats get distinct clean labels: "Computer", "Computer 2", "Computer 3".
     * - Unique explicit colorIndex = 0 until activeSeats.size.
     */
    fun buildActiveSeats(): List<PlayerSeat> {
        var computerCount = 0
        return seats
            .filter { it.kind != SeatKind.OFF }
            .take(selectedGame.maxPlayers)
            .mapIndexed { idx, seat ->
                val resolvedName = if (seat.kind == SeatKind.COMPUTER) {
                    computerCount++
                    if (computerCount == 1) "Computer" else "Computer $computerCount"
                } else {
                    seat.name.trim().ifEmpty { "Player ${idx + 1}" }.take(16)
                }
                seat.copy(
                    seatIndex = idx,
                    colorIndex = idx,
                    name = resolvedName,
                )
            }
    }

    fun buildRuleConfig(): RuleConfig {
        val flags = mapOf(
            LudoRules.FLAG_EXIT_ONE_OR_SIX to ludoExitOneOrSix,
            LudoRules.FLAG_BLOCKADE to ludoBlockadeEnabled,
            LudoRules.FLAG_MUST_CUT to ludoMustCutBeforeHome,
            LudoRules.FLAG_CANCEL_STREAK to ludoCancelStreak,
            SholoGutiRules.FLAG_FORCED_CAPTURE to sholoForcedCapture,
            SholoGutiRules.FLAG_QUICK_RACE_8 to sholoQuickRace8,
        )
        return RuleConfig(
            dotsGridSize = dotsGridSize,
            variantPreset = when (selectedGame) {
                GameId.CARROM -> carromPreset
                GameId.TIC_TAC_TOE -> ticTacToeVariant
                else -> variantPreset
            },
            timerSeconds = if (selectedGame == GameId.CHESS) chessClockSeconds else 600,
            flags = flags,
        )
    }
}

class BoardNestViewModel(application: Application) : AndroidViewModel(application) {
    val repository = BoardNestRepository(application.applicationContext)
    private val avatarStore = ProfileAvatarStore(application.applicationContext)
    val feedback = FeedbackManager(application.applicationContext)
    private val sessionController = GameSessionController(repository, feedback, viewModelScope)
    val multiplayerSession: MultiplayerSessionManager = MultiplayerSessionHolder.session

    val ludoEngine: LudoEngine get() = sessionController.ludoEngine
    val sholoEngine: SholoGutiEngine get() = sessionController.sholoEngine
    val carromEngine: CarromEngine get() = sessionController.carromEngine
    val chessEngine: ChessEngine get() = sessionController.chessEngine
    val ticTacToeEngine: TicTacToeEngine get() = sessionController.ticTacToeEngine

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val profile: StateFlow<PlayerProfile> = repository.profileFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlayerProfile())

    val savedMatch: StateFlow<GameSnapshot?> = repository.savedMatchFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val stats: StateFlow<StatsState> = repository.statsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, StatsState())

    val savedGuests: StateFlow<List<String>> = repository.savedGuestsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val replays: StateFlow<List<MatchReplayRecord>> = repository.replaysFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bluetoothResume: StateFlow<BluetoothResumeRecord?> = repository.bluetoothResumeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeGameId: StateFlow<GameId?> = sessionController.activeGameId
    val dotsSession: StateFlow<DotsSessionUiState> = sessionController.session
    val ludoSession: StateFlow<LudoSessionUiState> = sessionController.ludoSession
    val sholoSession: StateFlow<SholoSessionUiState> = sessionController.sholoSession
    val carromSession: StateFlow<CarromSessionUiState> = sessionController.carromSession
    val chessSession: StateFlow<ChessSessionUiState> = sessionController.chessSession
    val ticTacToeSession: StateFlow<TicTacToeSessionUiState> = sessionController.ticTacToeSession
    val lastResult: StateFlow<ActiveResultSummary?> = sessionController.lastResult

    val nearbyState: StateFlow<NearbyUiState> = multiplayerSession.nearbyState
    val lobbyState: StateFlow<LobbyUiState> = multiplayerSession.lobbyState
    val mpOverlayState: StateFlow<MultiplayerGameOverlayState> = multiplayerSession.overlayState
    val mpDotsState = multiplayerSession.dotsState
    val mpLudoState = multiplayerSession.ludoState
    val mpSholoState = multiplayerSession.sholoState
    val mpCarromState = multiplayerSession.carromState
    val mpChessState = multiplayerSession.chessState
    val mpTicTacToeState = multiplayerSession.ticTacToeState
    val mpEvents: SharedFlow<MultiplayerSessionManager.SessionEvent> = multiplayerSession.events

    private val _mpSholoSelectedNode = MutableStateFlow<Int?>(null)
    val mpSholoSelectedNode: StateFlow<Int?> = _mpSholoSelectedNode.asStateFlow()

    private val _mpChessSelectedSquare = MutableStateFlow<Int?>(null)
    val mpChessSelectedSquare: StateFlow<Int?> = _mpChessSelectedSquare.asStateFlow()

    private val _mpChessPromotion = MutableStateFlow<Pair<Int, Int>?>(null)
    val mpChessPromotion: StateFlow<Pair<Int, Int>?> = _mpChessPromotion.asStateFlow()

    private val _isMultiplayerActive = MutableStateFlow(false)
    val isMultiplayerActive: StateFlow<Boolean> = _isMultiplayerActive.asStateFlow()

    private val _avatarBitmap = MutableStateFlow<Bitmap?>(null)
    val avatarBitmap: StateFlow<Bitmap?> = _avatarBitmap.asStateFlow()

    private val _pendingCropBitmap = MutableStateFlow<Bitmap?>(null)
    val pendingCropBitmap: StateFlow<Bitmap?> = _pendingCropBitmap.asStateFlow()

    private val _peerAvatarBitmaps = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val peerAvatarBitmaps: StateFlow<Map<String, Bitmap>> = _peerAvatarBitmaps.asStateFlow()

    private var cachedLocalAvatarBytes: ByteArray? = null

    private val _setup = MutableStateFlow(SetupUiState())
    val setup: StateFlow<SetupUiState> = _setup.asStateFlow()

    private val _profileError = MutableStateFlow<String?>(null)
    val profileError: StateFlow<String?> = _profileError.asStateFlow()

    init {
        multiplayerSession.configureAvatarCallbacks(
            localBytesProvider = { cachedLocalAvatarBytes },
            hasCached = { hash -> avatarStore.hasPeerAvatarCached(hash) },
            onReceived = { hash, bytes ->
                viewModelScope.launch {
                    avatarStore.savePeerAvatar(hash, bytes)
                    val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        _peerAvatarBitmaps.update { it + (hash to bmp) }
                    }
                }
            }
        )
        viewModelScope.launch {
            settings.collect { current ->
                feedback.soundEnabled = current.soundEnabled
                feedback.volumePercent = current.volumePercent
                feedback.vibrationEnabled = current.vibrationEnabled
            }
        }
        viewModelScope.launch {
            profile.collect { prof ->
                val cleanName = prof.safeDisplayName()
                _setup.update { state ->
                    state.copy(
                        seats = state.seats.mapIndexed { idx, seat ->
                            if (idx == 0) seat.copy(name = cleanName) else seat
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.localSeatNamesFlow.collect { localNames ->
                _setup.update { state ->
                    state.copy(
                        seats = state.seats.mapIndexed { idx, seat ->
                            if (idx in 1..3) {
                                val saved = localNames.getOrNull(idx - 1)
                                if (!saved.isNullOrBlank()) seat.copy(name = saved) else seat
                            } else {
                                seat
                            }
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            cachedLocalAvatarBytes = avatarStore.loadBytes()
            _avatarBitmap.value = avatarStore.loadBitmap()
        }
    }

    fun selectGame(gameId: GameId) {
        feedback.playTap()
        _setup.update { state ->
            val trimmedSeats = state.seats.mapIndexed { idx, seat ->
                if (idx >= gameId.maxPlayers) seat.copy(kind = SeatKind.OFF) else seat
            }
            val ensured = if (trimmedSeats.count { it.kind != SeatKind.OFF } < gameId.minPlayers) {
                trimmedSeats.mapIndexed { idx, seat ->
                    when {
                        idx == 0 -> seat.copy(kind = SeatKind.HUMAN)
                        idx == 1 -> seat.copy(kind = if (state.selectedMode == MatchMode.COMPUTER) SeatKind.COMPUTER else SeatKind.HUMAN)
                        else -> seat
                    }
                }
            } else trimmedSeats
            state.copy(selectedGame = gameId, seats = ensured)
        }
    }

    fun applyLudoPreset(preset: String) {
        feedback.playTap()
        _setup.update { state ->
            if (preset == "QUICK") {
                state.copy(variantPreset = "QUICK", ludoExitOneOrSix = true, ludoBlockadeEnabled = true, ludoMustCutBeforeHome = false, ludoCancelStreak = false)
            } else {
                state.copy(variantPreset = "CLASSIC", ludoExitOneOrSix = false, ludoBlockadeEnabled = true, ludoMustCutBeforeHome = false, ludoCancelStreak = false)
            }
        }
    }

    fun toggleLudoExitOneOrSix() { feedback.playTap(); _setup.update { it.copy(ludoExitOneOrSix = !it.ludoExitOneOrSix) } }
    fun toggleLudoBlockade() { feedback.playTap(); _setup.update { it.copy(ludoBlockadeEnabled = !it.ludoBlockadeEnabled) } }
    fun toggleLudoMustCut() { feedback.playTap(); _setup.update { it.copy(ludoMustCutBeforeHome = !it.ludoMustCutBeforeHome) } }
    fun toggleLudoCancelStreak() { feedback.playTap(); _setup.update { it.copy(ludoCancelStreak = !it.ludoCancelStreak) } }
    fun toggleSholoForcedCapture() { feedback.playTap(); _setup.update { it.copy(sholoForcedCapture = !it.sholoForcedCapture, variantPreset = if (!it.sholoForcedCapture) "FORCED" else "OPTIONAL") } }
    fun toggleSholoQuickRace() { feedback.playTap(); _setup.update { it.copy(sholoQuickRace8 = !it.sholoQuickRace8) } }
    fun selectCarromPreset(preset: String) { feedback.playTap(); _setup.update { it.copy(carromPreset = preset) } }
    fun selectChessClock(seconds: Int) { feedback.playTap(); _setup.update { it.copy(chessClockSeconds = seconds) } }
    fun selectTicTacToeVariant(variant: String) { feedback.playTap(); _setup.update { it.copy(ticTacToeVariant = variant) } }

    fun selectMode(mode: MatchMode) {
        feedback.playTap()
        _setup.update { state ->
            val updatedSeats = when (mode) {
                MatchMode.COMPUTER -> state.seats.mapIndexed { idx, seat ->
                    when (idx) {
                        0 -> seat.copy(kind = SeatKind.HUMAN, colorIndex = 0)
                        1 -> seat.copy(kind = SeatKind.COMPUTER, colorIndex = 1)
                        else -> if (idx >= state.selectedGame.maxPlayers || seat.kind == SeatKind.HUMAN) seat.copy(kind = SeatKind.OFF) else seat
                    }
                }
                MatchMode.PASS_AND_PLAY -> state.seats.mapIndexed { idx, seat ->
                    when (idx) {
                        0 -> seat.copy(kind = SeatKind.HUMAN, colorIndex = 0)
                        1 -> seat.copy(kind = SeatKind.HUMAN, colorIndex = 1)
                        else -> if (idx >= state.selectedGame.maxPlayers || seat.kind == SeatKind.COMPUTER) seat.copy(kind = SeatKind.OFF) else seat
                    }
                }
                else -> state.seats
            }
            state.copy(selectedMode = mode, seats = updatedSeats)
        }
    }

    fun selectDifficulty(difficulty: Difficulty) {
        feedback.playTap()
        _setup.update { it.copy(selectedDifficulty = difficulty) }
    }

    fun selectDotsGridSize(size: Int) {
        feedback.playTap()
        _setup.update { it.copy(dotsGridSize = size.coerceIn(4, 6)) }
    }

    fun cycleSeatKind(seatIndex: Int) {
        feedback.playTap()
        _setup.update { state ->
            if (seatIndex >= state.selectedGame.maxPlayers) return@update state
            val target = state.seats.getOrNull(seatIndex) ?: return@update state
            val nextKind = when (target.kind) {
                SeatKind.HUMAN -> SeatKind.COMPUTER
                SeatKind.COMPUTER -> if (state.selectedGame.maxPlayers > 2) SeatKind.OFF else SeatKind.HUMAN
                SeatKind.OFF -> SeatKind.HUMAN
            }
            val candidate = state.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = nextKind) else it }
            val activeCount = candidate.count { it.kind != SeatKind.OFF }
            val finalKind = if (activeCount < state.selectedGame.minPlayers || candidate.none { it.kind == SeatKind.HUMAN }) {
                when (target.kind) {
                    SeatKind.HUMAN -> SeatKind.COMPUTER
                    else -> SeatKind.HUMAN
                }
            } else {
                nextKind
            }
            val updated = state.seats.map { if (it.seatIndex == seatIndex) it.copy(kind = finalKind) else it }
            val ensured = if (updated.none { it.kind == SeatKind.HUMAN }) {
                updated.mapIndexed { i, s -> if (i == 0) s.copy(kind = SeatKind.HUMAN) else s }
            } else {
                updated
            }
            state.copy(seats = ensured)
        }
    }

    fun updateSeatName(seatIndex: Int, newName: String) {
        val trimmed = newName.trim().take(16)
        if (trimmed.isEmpty()) return
        feedback.playTap()
        if (seatIndex == 0) {
            updateProfileDisplayName(trimmed)
        }
        _setup.update { state ->
            val updated = state.seats.map {
                if (it.seatIndex == seatIndex) it.copy(name = trimmed) else it
            }
            viewModelScope.launch {
                repository.saveLocalSeatNames(updated.drop(1).map { it.name })
            }
            state.copy(seats = updated)
        }
    }

    fun updateProfileDisplayName(newName: String) {
        val trimmed = newName.trim().take(16)
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val updated = profile.value.copy(displayName = trimmed)
            repository.saveProfile(updated)
        }
    }

    fun cycleAvatarStyle() {
        feedback.playTap()
        viewModelScope.launch {
            val current = profile.value
            val updated = current.copy(avatarStyleIndex = (current.avatarStyleIndex + 1) % 4)
            repository.saveProfile(updated)
        }
    }

    fun setProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            _profileError.value = null
            val preview = avatarStore.loadPreviewBitmap(uri)
            if (preview != null) {
                _pendingCropBitmap.value = preview
            } else {
                _profileError.value = "Could not load that image. Try another photo."
            }
        }
    }

    fun cancelAvatarCropper() {
        _pendingCropBitmap.value?.let { if (!it.isRecycled) it.recycle() }
        _pendingCropBitmap.value = null
    }

    fun saveCroppedAvatar(cropDiameterPx: Float, transform: AvatarCropMath.CropTransform) {
        val src = _pendingCropBitmap.value ?: return
        viewModelScope.launch {
            _profileError.value = null
            avatarStore.saveCroppedBitmap(src, cropDiameterPx, transform)
                .onSuccess { saved ->
                    if (!src.isRecycled) src.recycle()
                    _pendingCropBitmap.value = null
                    cachedLocalAvatarBytes = saved.bytes
                    _avatarBitmap.value = avatarStore.loadBitmap()
                    val updated = profile.value.copy(hasLocalPhoto = true, avatarHash = saved.hash)
                    repository.saveProfile(updated)
                    syncMultiplayerProfile()
                    feedback.playTap()
                }
                .onFailure {
                    _pendingCropBitmap.value = null
                    _profileError.value = "Could not crop that image. Try another photo."
                }
        }
    }

    fun setAvatarFrameStyle(style: AvatarFrameStyle) {
        feedback.playTap()
        viewModelScope.launch {
            repository.saveProfile(profile.value.copy(frameStyle = style))
            syncMultiplayerProfile()
        }
    }

    fun setVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        feedback.volumePercent = clamped
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(volumePercent = clamped))
        }
    }

    fun previewVolumeTick() {
        feedback.playTap()
    }

    fun setBatterySaverEnabled(enabled: Boolean) {
        feedback.playTap()
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(batterySaverEnabled = enabled))
        }
    }

    fun setBoardTheme(theme: BoardThemeId) {
        feedback.playTap()
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(boardTheme = theme))
        }
    }

    fun setDiceStyle(style: DiceStyleId) {
        feedback.playTap()
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(diceStyle = style))
        }
    }

    fun setChessPieceSet(pieceSet: ChessPieceSetId) {
        feedback.playTap()
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(chessPieceSet = pieceSet))
        }
    }

    fun addSavedGuestName(name: String) {
        viewModelScope.launch {
            repository.saveGuestNames(SavedGuestsStore.addName(savedGuests.value, name))
        }
    }

    fun removeSavedGuestName(name: String) {
        viewModelScope.launch {
            repository.saveGuestNames(SavedGuestsStore.removeName(savedGuests.value, name))
        }
    }

    fun dismissBluetoothResume() {
        viewModelScope.launch { repository.clearBluetoothResume() }
    }

    fun removeProfilePhoto() {
        feedback.playTap()
        viewModelScope.launch {
            avatarStore.deleteAvatar()
            cachedLocalAvatarBytes = null
            _avatarBitmap.value = null
            val updated = profile.value.copy(hasLocalPhoto = false, avatarBytesBase64 = null, avatarHash = null)
            repository.saveProfile(updated)
            syncMultiplayerProfile()
        }
    }

    fun clearProfileError() {
        _profileError.value = null
    }

    fun startConfiguredMatch(): GameId {
        feedback.playTap()
        val cfg = _setup.value
        val activeSeats = cfg.buildActiveSeats()
        val rules = cfg.buildRuleConfig()
        sessionController.startNewMatch(
            gameId = cfg.selectedGame,
            seats = activeSeats,
            mode = cfg.selectedMode,
            difficulty = cfg.selectedDifficulty,
            rules = rules,
        )
        return cfg.selectedGame
    }

    fun resumeSavedMatch(): GameId? {
        feedback.playTap()
        val snap = savedMatch.value ?: return null
        return sessionController.resumeFromSnapshot(snap)
    }

    fun discardSavedMatch() {
        feedback.playTap()
        viewModelScope.launch { repository.clearSavedMatch() }
    }

    fun onEdgeTapped(move: DotsEdgeMove) {
        sessionController.onHumanEdgeTap(move)
    }

    fun onLudoRoll() {
        sessionController.onHumanLudoRoll()
    }

    fun onLudoTokenTap(tokenIndex: Int) {
        sessionController.onHumanLudoTokenTap(tokenIndex)
    }

    fun onLudoDieSettled() {
        sessionController.onLudoDieSettled()
    }

    fun onSholoNodeTap(nodeId: Int): Boolean = sessionController.onHumanSholoNodeTap(nodeId)

    fun onSholoEndChain() {
        sessionController.onHumanSholoEndChain()
    }

    fun onCarromShoot(baselinePos: Double, dirX: Double, dirY: Double, power: Double): Boolean =
        sessionController.onHumanCarromShoot(baselinePos, dirX, dirY, power)

    fun onCarromPlaybackFinished() = sessionController.onCarromPlaybackFinished()
    fun playCarromClink(intensity: Float) = sessionController.playCarromClink(intensity)
    fun playCarromPocket() = sessionController.playCarromPocket()

    fun onChessSquareTap(square: Int?): Boolean = sessionController.onHumanChessSquareTap(square)
    fun onChessDragMove(from: Int, to: Int): Boolean = sessionController.onHumanChessDragMove(from, to)
    fun onChessPromotionSelect(type: ChessPieceType) = sessionController.onHumanChessPromotionSelect(type)
    fun dismissChessPromotion() = sessionController.dismissChessPromotion()
    fun onChessResign() = sessionController.onHumanChessResign()
    fun onChessOfferDraw() = sessionController.onHumanChessOfferDraw()
    fun onChessRespondDraw(accept: Boolean) = sessionController.onHumanChessRespondDraw(accept)

    fun onTicTacToeCellTap(cellIndex: Int): Boolean = sessionController.onHumanTicTacToeCellTap(cellIndex)

    fun undoMove() {
        sessionController.undoMove()
    }

    fun setMatchPaused(paused: Boolean) {
        sessionController.setPaused(paused)
    }

    fun restartMatch(): GameId? {
        feedback.playTap()
        return sessionController.restartCurrentMatch()
    }

    fun saveAndExitMatch() {
        feedback.playTap()
        sessionController.saveAndExit()
    }

    fun exitWithoutSavingMatch() {
        feedback.playTap()
        sessionController.exitWithoutSaving()
    }

    fun returnHomeFromResult() {
        feedback.playTap()
        sessionController.exitWithoutSaving()
    }

    fun saveOnStop() {
        sessionController.saveNowIfEligible()
    }

    fun onAppBackgrounded() {
        sessionController.onAppBackgrounded()
    }

    fun onAppForegrounded() {
        sessionController.onAppForegrounded()
        multiplayerSession.onAppResumed()
    }

    // =========================================================================
    // Offline Multiplayer Controls
    // =========================================================================

    private fun buildLocalPeerProfile(): PeerProfileDto {
        val prof = profile.value
        return PeerProfileDto(
            peerId = prof.id,
            displayName = prof.safeDisplayName(),
            avatarStyleIndex = prof.avatarStyleIndex,
            preferredColorIndex = prof.preferredColorIndex,
            avatarHash = prof.avatarHash,
            frameStyleIndex = prof.frameStyle.ordinal
        )
    }

    private fun buildCurrentLobbyRules(): LobbyRulesDto {
        val cfg = _setup.value
        return LobbyRulesDto(
            dotsBoardSize = cfg.dotsGridSize,
            ludoExitOnOneOrSix = cfg.ludoExitOneOrSix,
            ludoBlockadeEnabled = cfg.ludoBlockadeEnabled,
            ludoMustCutBeforeHome = cfg.ludoMustCutBeforeHome,
            ludoCancelTripleSix = cfg.ludoCancelStreak,
            sholoForcedCapture = cfg.sholoForcedCapture,
            sholoQuickRace = cfg.sholoQuickRace8,
            carromPreset = cfg.carromPreset,
            chessClockSeconds = cfg.chessClockSeconds,
            ticTacToeVariant = cfg.ticTacToeVariant
        )
    }

    private var activeBtTransport: BluetoothRfcommTransport? = null
    private var btDevicesJob: kotlinx.coroutines.Job? = null
    private var btScanningJob: kotlinx.coroutines.Job? = null

    private fun observeBluetoothTransport(bt: BluetoothRfcommTransport?) {
        btDevicesJob?.cancel()
        btScanningJob?.cancel()
        activeBtTransport = bt
        if (bt == null) {
            multiplayerSession.setDiscoveringUnpairedBt(false)
            return
        }
        btDevicesJob = viewModelScope.launch {
            bt.discoveredDevices.collect { devices ->
                multiplayerSession.updatePairedDevices(devices)
            }
        }
        btScanningJob = viewModelScope.launch {
            bt.isDiscoveringUnpaired.collect { scanning ->
                multiplayerSession.setDiscoveringUnpairedBt(scanning)
            }
        }
    }

    fun openNearbySession(initialTab: NearbyTab = NearbyTab.JOIN) {
        val cfg = _setup.value
        val app = getApplication<Application>()
        _setup.update { it.copy(selectedMode = MatchMode.BLUETOOTH) }
        val transport = BluetoothRfcommTransport(app)
        _isMultiplayerActive.value = true
        multiplayerSession.attachTransport(
            newTransport = transport,
            gameId = cfg.selectedGame,
            mode = MatchMode.BLUETOOTH,
            profile = buildLocalPeerProfile(),
            initialTab = initialTab
        )
        observeBluetoothTransport(transport)
        refreshPairedBluetoothDevices()
    }

    fun refreshPairedBluetoothDevices() {
        val app = getApplication<Application>()
        val bonded = NearbyPermissionHelper.getBondedBluetoothDevices(app)
        multiplayerSession.updatePairedDevices(bonded)
    }

    fun findUnpairedBluetoothPhones() {
        activeBtTransport?.startUnpairedPhoneDiscovery()
    }

    fun setNearbyTab(tab: NearbyTab) = multiplayerSession.setNearbyTab(tab)

    fun connectPairedBluetoothDevice(device: PairedBluetoothDeviceInfo) {
        if (activeBtTransport == null) {
            openNearbySession(NearbyTab.JOIN)
        }
        multiplayerSession.connectPairedBluetoothDevice(device)
    }

    fun swapLobbyColors() = multiplayerSession.swapLobbyColorsAsHost()

    fun sendQuickReaction(reaction: QuickReaction): Boolean = multiplayerSession.sendReaction(reaction)

    fun startNearbyScan() = multiplayerSession.startScanning()
    fun hostNearbyRoom() = multiplayerSession.hostRoom(buildCurrentLobbyRules())
    fun joinNearbyRoom(room: DiscoveredRoom) = multiplayerSession.joinRoom(room)
    fun cancelNearbyConnect() = multiplayerSession.cancelConnecting()
    fun toggleLobbyReady() = multiplayerSession.toggleLocalReady()
    fun addLobbyComputer() = multiplayerSession.addComputerSeat()
    fun removeLobbySeat(seatIndex: Int) = multiplayerSession.removeSeatMember(seatIndex)
    fun updateLobbyRules(rules: LobbyRulesDto) = multiplayerSession.updateRulesAsHost(rules)
    fun startMultiplayerMatch() {
        _mpSholoSelectedNode.value = null
        _mpChessSelectedSquare.value = null
        _mpChessPromotion.value = null
        multiplayerSession.startMatchAsHost()
    }

    fun leaveMultiplayerSession() {
        observeBluetoothTransport(null)
        _mpSholoSelectedNode.value = null
        _mpChessSelectedSquare.value = null
        _mpChessPromotion.value = null
        _isMultiplayerActive.value = false
        multiplayerSession.leaveSession()
    }

    fun syncMultiplayerProfile() {
        multiplayerSession.updateLocalProfile(buildLocalPeerProfile())
    }

    fun onMpEdgeTap(move: DotsEdgeMove) {
        feedback.playTap()
        multiplayerSession.submitDotsEdge(move)
    }

    fun onMpLudoRoll() {
        feedback.playTap()
        multiplayerSession.submitLudoRollRequest()
    }

    fun onMpLudoTokenTap(tokenIndex: Int) {
        feedback.playTap()
        multiplayerSession.submitLudoTokenMove(tokenIndex)
    }

    fun onMpSholoNodeTap(nodeId: Int): Boolean {
        val st = mpSholoState.value ?: return false
        val localSeat = mpOverlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat) return false
        val selected = _mpSholoSelectedNode.value
        val legalFromSelected = selected?.let { sholoEngine.legalMovesFromNode(st, it) }.orEmpty()
        val chosenMove = legalFromSelected.firstOrNull { move ->
            when (move) {
                is SholoGutiMove.Step -> move.to == nodeId
                is SholoGutiMove.Capture -> move.to == nodeId
                SholoGutiMove.EndChain -> false
            }
        }
        if (chosenMove != null) {
            _mpSholoSelectedNode.value = null
            feedback.playTap()
            multiplayerSession.submitSholoMove(chosenMove)
            return true
        }
        if (st.board.getOrNull(nodeId) == localSeat &&
            (st.activeChainNodeId == null || st.activeChainNodeId == nodeId)
        ) {
            _mpSholoSelectedNode.value = nodeId
            feedback.playTap()
            return true
        }
        return false
    }

    fun onMpSholoEndChain() {
        _mpSholoSelectedNode.value = null
        multiplayerSession.submitSholoMove(SholoGutiMove.EndChain)
    }

    fun onMpCarromShoot(baselinePos: Double, dirX: Double, dirY: Double, power: Double) {
        feedback.playTap()
        multiplayerSession.submitCarromShoot(baselinePos, dirX, dirY, power)
    }

    fun onMpChessSquareTap(square: Int?): Boolean {
        val st = mpChessState.value ?: return false
        val localSeat = mpOverlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat) return false
        return when (val action = ChessHitTester.resolveTap(square, _mpChessSelectedSquare.value, st, chessEngine)) {
            is ChessHitTester.TapAction.SelectSquare -> {
                _mpChessSelectedSquare.value = action.square
                feedback.playTap()
                true
            }
            ChessHitTester.TapAction.ClearSelection -> {
                _mpChessSelectedSquare.value = null
                false
            }
            is ChessHitTester.TapAction.RequestPromotion -> {
                _mpChessPromotion.value = Pair(action.from, action.to)
                true
            }
            is ChessHitTester.TapAction.ExecuteMove -> {
                _mpChessSelectedSquare.value = null
                feedback.playTap()
                multiplayerSession.submitChessMove(action.move)
                true
            }
            ChessHitTester.TapAction.Ignore -> false
        }
    }

    fun onMpChessDragMove(from: Int, to: Int): Boolean {
        val st = mpChessState.value ?: return false
        val localSeat = mpOverlayState.value.localSeatIndex
        if (st.currentSeatIndex != localSeat) return false
        val matching = chessEngine.legalMovesFrom(st, from).filter { it.to == to }
        if (matching.isEmpty()) {
            _mpChessSelectedSquare.value = null
            return false
        }
        return if (matching.any { it.promotion != null }) {
            _mpChessPromotion.value = Pair(from, to)
            true
        } else {
            _mpChessSelectedSquare.value = null
            feedback.playTap()
            multiplayerSession.submitChessMove(matching.first())
            true
        }
    }

    fun onMpChessPromotionSelect(type: ChessPieceType) {
        val (from, to) = _mpChessPromotion.value ?: return
        _mpChessPromotion.value = null
        _mpChessSelectedSquare.value = null
        multiplayerSession.submitChessMove(ChessMove.PieceMove(from, to, type))
    }

    fun dismissMpChessPromotion() {
        _mpChessPromotion.value = null
        _mpChessSelectedSquare.value = null
    }

    fun onMpChessResign() = multiplayerSession.submitChessMove(ChessMove.Resign)
    fun onMpChessOfferDraw() = multiplayerSession.submitChessMove(ChessMove.OfferDraw)
    fun onMpChessRespondDraw(accept: Boolean) =
        multiplayerSession.submitChessMove(if (accept) ChessMove.AcceptDraw else ChessMove.DeclineDraw)

    fun onMpTicTacToeCellTap(cellIndex: Int) {
        feedback.playTap()
        multiplayerSession.submitTicTacToeMove(cellIndex)
    }

    fun retryMpSync() {
        multiplayerSession.retrySyncNow()
    }

    fun handoverAfkSeat(seatIndex: Int) = multiplayerSession.handoverAfkSeatToComputer(seatIndex)
    fun dismissAfkPrompt() = multiplayerSession.dismissAfkPrompt()
    fun requestMpRematch() = multiplayerSession.requestRematch()
    fun acceptMpRematch() = multiplayerSession.acceptGuestRematch()

    fun playBlockedTick() {
        feedback.playBlockedTick()
    }

    fun toggleSound() {
        val current = settings.value
        val updated = current.copy(soundEnabled = !current.soundEnabled)
        feedback.soundEnabled = updated.soundEnabled
        if (updated.soundEnabled) feedback.playTap()
        viewModelScope.launch { repository.saveSettings(updated) }
    }

    fun toggleVibration() {
        val current = settings.value
        val updated = current.copy(vibrationEnabled = !current.vibrationEnabled)
        feedback.vibrationEnabled = updated.vibrationEnabled
        if (updated.vibrationEnabled) feedback.playTap()
        viewModelScope.launch { repository.saveSettings(updated) }
    }

    fun toggleFaceToFace() {
        feedback.playTap()
        val updated = settings.value.copy(faceToFaceEnabled = !settings.value.faceToFaceEnabled)
        viewModelScope.launch { repository.saveSettings(updated) }
    }

    fun toggleMoveHints() {
        feedback.playTap()
        val updated = settings.value.copy(moveHintsEnabled = !settings.value.moveHintsEnabled)
        viewModelScope.launch { repository.saveSettings(updated) }
    }

    fun toggleColorBlindMarks() {
        feedback.playTap()
        val updated = settings.value.copy(colorBlindMarksEnabled = !settings.value.colorBlindMarksEnabled)
        viewModelScope.launch { repository.saveSettings(updated) }
    }

    fun playTap() {
        feedback.playTap()
    }

    override fun onCleared() {
        super.onCleared()
        btDevicesJob?.cancel()
        btScanningJob?.cancel()
        // MultiplayerSessionHolder is app-scoped so transports survive navigation, Pause, and Settings.
        // Explicit disconnects happen via leaveMultiplayerSession().
    }
}
