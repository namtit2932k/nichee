package com.namnh.nichee.data.library

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nicheeDataStore: DataStore<Preferences> by preferencesDataStore(name = "nichee_prefs")

enum class FolderViewMode {
    GROUPED_ALBUMS,
    FOLDER_TREE,
}

enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM,
}

enum class AppThemeMode {
    ORANGE_DARK,
    SYSTEM,
    DARK,
    LIGHT,
}

data class LastPlaybackSnapshot(
    val queueTrackIds: List<Long> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
)

data class MediaStoreSyncStamp(
    val version: String = "",
    val generation: Long = -1L,
)

class LibraryPreferences(
    private val context: Context,
) {
    private val dataStore = context.nicheeDataStore

    val rootFolderPath: Flow<String> = dataStore.data.map { prefs ->
        prefs[KEY_ROOT_FOLDER] ?: DEFAULT_ROOT_FOLDER
    }

    val folderViewModes: Flow<Map<String, FolderViewMode>> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_TREE_MODE_FOLDERS].orEmpty()
        raw.associateWith { FolderViewMode.FOLDER_TREE }
    }

    val replayGainMode: Flow<ReplayGainMode> = dataStore.data.map { prefs ->
        val stored = prefs[KEY_REPLAY_GAIN_MODE]
        ReplayGainMode.entries.firstOrNull { it.name == stored } ?: ReplayGainMode.OFF
    }

    val bitPerfectEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_BIT_PERFECT] ?: false
    }

    val bluetoothAutoResumeEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_BLUETOOTH_AUTO_RESUME] ?: false
    }

    val onlineLyricsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_ONLINE_LYRICS] ?: true
    }

    val neteaseLyricsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_NETEASE_LYRICS] ?: true
    }

    val themeMode: Flow<AppThemeMode> = dataStore.data.map { prefs ->
        val stored = prefs[KEY_THEME_MODE]
        AppThemeMode.entries.firstOrNull { it.name == stored } ?: AppThemeMode.DARK
    }

    val excludedFolders: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[KEY_EXCLUDED_FOLDERS].orEmpty()
    }

    val mediaStoreSyncStamp: Flow<MediaStoreSyncStamp> = dataStore.data.map { prefs ->
        MediaStoreSyncStamp(
            version = prefs[KEY_MS_VERSION].orEmpty(),
            generation = prefs[KEY_MS_GENERATION] ?: -1L,
        )
    }

    val metadataSchemaVersion: Flow<Int> = dataStore.data.map { prefs ->
        prefs[KEY_METADATA_SCHEMA_VERSION] ?: 1
    }

    val lastPlaybackSnapshot: Flow<LastPlaybackSnapshot> = dataStore.data.map { prefs ->
        val ids = prefs[KEY_LAST_QUEUE_IDS]
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            .orEmpty()
        LastPlaybackSnapshot(
            queueTrackIds = ids,
            currentIndex = prefs[KEY_LAST_QUEUE_INDEX] ?: 0,
            positionMs = prefs[KEY_LAST_POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[KEY_SHUFFLE] ?: false,
            repeatMode = prefs[KEY_REPEAT_MODE] ?: 0,
        )
    }

    suspend fun setRootFolderPath(path: String) {
        dataStore.edit { it[KEY_ROOT_FOLDER] = path }
    }

    suspend fun setFolderViewMode(folderPath: String, mode: FolderViewMode) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_TREE_MODE_FOLDERS].orEmpty().toMutableSet()
            if (mode == FolderViewMode.FOLDER_TREE) {
                current.add(folderPath)
            } else {
                current.remove(folderPath)
            }
            prefs[KEY_TREE_MODE_FOLDERS] = current
        }
    }

    suspend fun setReplayGainMode(mode: ReplayGainMode) {
        dataStore.edit { it[KEY_REPLAY_GAIN_MODE] = mode.name }
    }

    suspend fun setBitPerfectEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BIT_PERFECT] = enabled }
    }

    suspend fun setBluetoothAutoResumeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BLUETOOTH_AUTO_RESUME] = enabled }
    }

    suspend fun setOnlineLyricsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ONLINE_LYRICS] = enabled }
    }

    suspend fun setNeteaseLyricsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NETEASE_LYRICS] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setExcludedFolders(paths: Set<String>) {
        dataStore.edit { it[KEY_EXCLUDED_FOLDERS] = paths }
    }

    suspend fun saveMediaStoreSyncStamp(stamp: MediaStoreSyncStamp) {
        dataStore.edit { prefs ->
            prefs[KEY_MS_VERSION] = stamp.version
            prefs[KEY_MS_GENERATION] = stamp.generation
        }
    }

    suspend fun saveMetadataSchemaVersion(version: Int) {
        dataStore.edit { it[KEY_METADATA_SCHEMA_VERSION] = version }
    }

    suspend fun savePlaybackSnapshot(snapshot: LastPlaybackSnapshot) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_QUEUE_IDS] = snapshot.queueTrackIds.joinToString(",")
            prefs[KEY_LAST_QUEUE_INDEX] = snapshot.currentIndex
            prefs[KEY_LAST_POSITION_MS] = snapshot.positionMs
            prefs[KEY_SHUFFLE] = snapshot.shuffleEnabled
            prefs[KEY_REPEAT_MODE] = snapshot.repeatMode
        }
    }

    companion object {
        const val DEFAULT_ROOT_FOLDER = "Music"

        private val KEY_ROOT_FOLDER = stringPreferencesKey("root_folder_path")
        private val KEY_TREE_MODE_FOLDERS = stringSetPreferencesKey("tree_mode_folders")
        private val KEY_REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
        private val KEY_BIT_PERFECT = booleanPreferencesKey("bit_perfect_enabled")
        private val KEY_BLUETOOTH_AUTO_RESUME = booleanPreferencesKey("bluetooth_auto_resume")
        private val KEY_ONLINE_LYRICS = booleanPreferencesKey("online_lyrics_enabled")
        private val KEY_NETEASE_LYRICS = booleanPreferencesKey("netease_lyrics_enabled")
        private val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
        private val KEY_EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        private val KEY_LAST_QUEUE_IDS = stringPreferencesKey("last_queue_ids")
        private val KEY_LAST_QUEUE_INDEX = intPreferencesKey("last_queue_index")
        private val KEY_LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        private val KEY_SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        private val KEY_REPEAT_MODE = intPreferencesKey("repeat_mode")
        private val KEY_MS_VERSION = stringPreferencesKey("mediastore_version")
        private val KEY_MS_GENERATION = longPreferencesKey("mediastore_generation")
        private val KEY_METADATA_SCHEMA_VERSION = intPreferencesKey("metadata_schema_version")
    }
}
