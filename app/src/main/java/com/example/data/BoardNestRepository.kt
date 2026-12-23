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
        val STATS = stringPreferencesKey("stats_json")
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

    /**
     * Persisted local human names for seats 1..3 (seat 0 always uses PlayerProfile.displayName).
     */
    val localSeatNamesFlow: Flow<List<String>> = context.boardNestDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.LOCAL_PLAYER_NAMES]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: listOf("Player 2", "Player 3", "Player 4")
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

    suspend fun saveSettings(settings: AppSettings) {
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.SETTINGS] = json.encodeToString(settings)
        }
    }

    suspend fun saveProfile(profile: PlayerProfile) {
        // Never persist large Base64 blobs in DataStore; photo lives in filesDir/profile_avatar.jpg.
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

    suspend fun saveLocalSeatNames(names: List<String>) {
        context.boardNestDataStore.edit { prefs ->
            prefs[Keys.LOCAL_PLAYER_NAMES] = json.encodeToString(names.take(3))
        }
    }

    suspend fun appendMatchRecord(record: MatchRecord) {
        context.boardNestDataStore.edit { prefs ->
            val current = prefs[Keys.STATS]?.let { raw ->
                runCatching { json.decodeFromString<StatsState>(raw) }.getOrNull()
            } ?: StatsState()
            val updatedBest = maxOf(current.bestDotsScore, record.humanScore)
            val updated = StatsState(
                records = (listOf(record) + current.records).take(50),
                bestDotsScore = updatedBest,
            )
            prefs[Keys.STATS] = json.encodeToString(updated)
        }
    }
}
