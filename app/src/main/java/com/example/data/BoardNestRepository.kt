package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.engine.GameSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.boardNestDataStore: DataStore<Preferences> by preferencesDataStore(name = "boardnest_prefs")

class BoardNestRepository(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val SETTINGS = stringPreferencesKey("settings_json")
        val PROFILE = stringPreferencesKey("profile_json")
        val SAVED_MATCH = stringPreferencesKey("saved_match_json")
        val LOCAL_PLAYER_NAMES = stringPreferencesKey("local_player_names_json")
        val SAVED_GUESTS = stringPreferencesKey("saved_guests_json")
        val STATS = stringPreferencesKey("stats_json")
        val REPLAYS = stringPreferencesKey("replays_json")
        val BT_RESUME = stringPreferencesKey("bluetooth_resume_json")
    }

    val settingsFlow: Flow<AppSettings> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.SETTINGS]?.let { raw ->
                runCatching { json.decodeFromString<AppSettings>(raw) }.getOrNull()
            } ?: AppSettings()
        }
        .flowOn(Dispatchers.IO)

    val profileFlow: Flow<PlayerProfile> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.PROFILE]?.let { raw ->
                runCatching { json.decodeFromString<PlayerProfile>(raw) }.getOrNull()
            } ?: PlayerProfile()
        }
        .flowOn(Dispatchers.IO)

    val savedMatchFlow: Flow<GameSnapshot?> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.SAVED_MATCH]?.let { raw ->
                runCatching { json.decodeFromString<GameSnapshot>(raw) }.getOrNull()
            }
        }
        .flowOn(Dispatchers.IO)

    val bluetoothResumeFlow: Flow<BluetoothResumeRecord?> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.BT_RESUME]?.let { raw ->
                runCatching { json.decodeFromString<BluetoothResumeRecord>(raw) }.getOrNull()
            }
        }
        .flowOn(Dispatchers.IO)

    val localSeatNamesFlow: Flow<List<String>> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.LOCAL_PLAYER_NAMES]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: listOf("Player 2", "Player 3", "Player 4")
        }
        .flowOn(Dispatchers.IO)

    val savedGuestsFlow: Flow<List<String>> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.SAVED_GUESTS]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: emptyList()
        }
        .flowOn(Dispatchers.IO)

    val statsFlow: Flow<StatsState> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.STATS]?.let { raw ->
                runCatching { json.decodeFromString<StatsState>(raw) }.getOrNull()
            } ?: StatsState()
        }
        .flowOn(Dispatchers.IO)

    val replaysFlow: Flow<List<MatchReplayRecord>> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.REPLAYS]?.let { raw ->
                runCatching { json.decodeFromString<List<MatchReplayRecord>>(raw) }.getOrNull()
            } ?: emptyList()
        }
        .flowOn(Dispatchers.IO)

    suspend fun saveSettings(settings: AppSettings) {
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.SETTINGS] = json.encodeToString(settings)
        }
    }

    suspend fun saveProfile(profile: PlayerProfile) {
        val stored = profile.copy(avatarBytesBase64 = null)
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.PROFILE] = json.encodeToString(stored)
        }
    }

    suspend fun saveMatchSnapshot(snapshot: GameSnapshot) {
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.SAVED_MATCH] = json.encodeToString(snapshot)
        }
    }

    suspend fun clearSavedMatch() {
        context.boardNestDataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_MATCH)
        }
    }

    suspend fun saveBluetoothResume(record: BluetoothResumeRecord) {
        if (!record.shouldPersist()) return
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.BT_RESUME] = json.encodeToString(record)
        }
    }

    suspend fun clearBluetoothResume() {
        context.boardNestDataStore.edit { prefs ->
            prefs.remove(Keys.BT_RESUME)
        }
    }

    suspend fun saveLocalSeatNames(names: List<String>) {
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.LOCAL_PLAYER_NAMES] = json.encodeToString(names.take(3))
        }
    }

    suspend fun saveGuestNames(names: List<String>) {
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.SAVED_GUESTS] = json.encodeToString(names.take(SavedGuestsStore.MAX_GUESTS))
        }
    }

    suspend fun appendReplay(replay: MatchReplayRecord) {
        context.boardNestDataStore.edit { prefs ->
            val current = prefs[Keys.REPLAYS]?.let { raw ->
                runCatching { json.decodeFromString<List<MatchReplayRecord>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = ReplayStorePolicy.append(current, replay)
            prefs[Keys.REPLAYS] = json.encodeToString(updated)
        }
    }

    suspend fun appendMatchRecord(record: MatchRecord): Set<AchievementId> {
        var newlyUnlocked: Set<AchievementId> = emptySet()
        context.boardNestDataStore.edit { prefs ->
            val current = prefs[Keys.STATS]?.let { raw ->
                runCatching { json.decodeFromString<StatsState>(raw) }.getOrNull()
            } ?: StatsState()
            val updatedRecords = if (record.turns > 0) {
                (listOf(record) + current.records).take(200)
            } else {
                current.records
            }
            val updatedRivalries = if (record.opponentKey.isNotBlank()) {
                StatsAndRivalry.applyRivalryOutcome(
                    existing = current.rivalries,
                    opponentKey = record.opponentKey,
                    opponentName = record.opponentName.ifBlank { "Opponent" },
                    won = record.wonByHuman,
                    isDraw = record.isDraw,
                    turns = record.turns,
                    nowEpochMs = record.finishedAtEpochMs
                )
            } else {
                current.rivalries
            }
            val evaluation = AchievementEvaluator.evaluate(updatedRecords, current.unlockedAchievements)
            newlyUnlocked = evaluation.newlyUnlocked
            val updated = StatsState(
                records = updatedRecords,
                bestDotsScore = maxOf(current.bestDotsScore, record.humanScore),
                rivalries = updatedRivalries,
                unlockedAchievements = evaluation.unlocked,
            )
            prefs[Keys.STATS] = json.encodeToString(updated)
        }
        return newlyUnlocked
    }
}
