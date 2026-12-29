package com.example.data

import com.example.core.engine.GameId
import com.example.core.engine.MatchMode
import kotlinx.serialization.Serializable
import java.util.UUID

const val MAX_PROFILE_AVATAR_BYTES = 36_864 // 36 KB cap for offline & Bluetooth chunked sync

@Serializable
data class AppSettings(
    val soundEnabled: Boolean = true,
    val volumePercent: Int = 80,
    val vibrationEnabled: Boolean = true,
    val faceToFaceEnabled: Boolean = true,
    val moveHintsEnabled: Boolean = true,
    val colorBlindMarksEnabled: Boolean = false,
    val batterySaverEnabled: Boolean = false,
    val boardTheme: BoardThemeId = BoardThemeId.CLASSIC_WOOD,
    val diceStyle: DiceStyleId = DiceStyleId.CLASSIC_IVORY,
    val chessPieceSet: ChessPieceSetId = ChessPieceSetId.STAUNTON,
)

@Serializable
data class PlayerProfile(
    val id: String = UUID.randomUUID().toString().take(12),
    val displayName: String = "Player 1",
    val avatarBytesBase64: String? = null, // Optional legacy field; live sync uses chunked hash transfer
    val preferredColorIndex: Int = 0,      // 0=Coral, 1=Sky, 2=Emerald, 3=Gold
    val avatarStyleIndex: Int = 0,         // 0..3 minimal geometric monogram presets
    val hasLocalPhoto: Boolean = false,
    val avatarHash: String? = null,        // First 12 hex chars of SHA-256 of profile_avatar.jpg
    val frameStyle: AvatarFrameStyle = AvatarFrameStyle.CLASSIC_GOLD,
) {
    fun safeDisplayName(): String = displayName.trim().ifEmpty { "Player 1" }.take(16)

    fun initialLetter(): String =
        safeDisplayName().firstOrNull()?.uppercaseChar()?.toString() ?: "P"
}

@Serializable
data class MatchRecord(
    val id: Long,
    val gameId: GameId,
    val mode: MatchMode,
    val wonByHuman: Boolean,
    val isDraw: Boolean,
    val humanScore: Int,
    val topScore: Int,
    val turns: Int,
    val boardSize: Int,
    val finishedAtEpochMs: Long,
    val opponentKey: String = "",
    val opponentName: String = "",
    val winReasonCode: String = "",
)

@Serializable
data class StatsState(
    val records: List<MatchRecord> = emptyList(),
    val bestDotsScore: Int = 0,
    val rivalries: Map<String, RivalryRecord> = emptyMap(),
    val unlockedAchievements: Set<AchievementId> = emptySet(),
)
