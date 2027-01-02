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
import com.namnh.nichee.data.scanner.PathNormalizer
import com.namnh.nichee.domain.BackupEqualizer
import com.namnh.nichee.domain.BackupSettings
import com.namnh.nichee.domain.BiquadFilterType
import com.namnh.nichee.domain.CrossfadeEngine
import com.namnh.nichee.domain.EqualizerBand
import com.namnh.nichee.domain.EqualizerConfig
import com.namnh.nichee.domain.EqualizerDefaults
import com.namnh.nichee.domain.EqualizerMode
import com.namnh.nichee.domain.EqualizerPreset
import com.namnh.nichee.domain.EqualizerPresets
import com.namnh.nichee.domain.LibrarySortMode
import com.namnh.nichee.domain.LibrarySortScope
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.nicheeDataStore: DataStore<Preferences> by preferencesDataStore(name = "nichee_prefs")
private val Context.nicheePlaybackStore: DataStore<Preferences> by preferencesDataStore(name = "nichee_playback_state")

enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM,
}

enum class AppThemeMode {
    ORANGE_DARK,
    MIDNIGHT_BLUE,
    FOREST_GREEN,
    DYNAMIC_COLOR,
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

data class MediaStoreSyncStamp(val version: String = "", val generation: Long = -1L)

class LibraryPreferences(private val context: Context) {
    private val dataStore = context.nicheeDataStore
    private val playbackStore = context.nicheePlaybackStore

    val rootFolderPath: Flow<String> = dataStore.data.map { prefs ->
        prefs[KEY_ROOT_FOLDER] ?: DEFAULT_ROOT_FOLDER
    }.distinctUntilChanged()

    val replayGainMode: Flow<ReplayGainMode> = dataStore.data.map { prefs ->
        val stored = prefs[KEY_REPLAY_GAIN_MODE]
        ReplayGainMode.entries.firstOrNull { it.name == stored } ?: ReplayGainMode.OFF
    }.distinctUntilChanged()

    val crossfadeSeconds: Flow<Int> = dataStore.data.map { prefs ->
        CrossfadeEngine.clampSeconds(prefs[KEY_CROSSFADE_SECONDS] ?: 0)
    }.distinctUntilChanged()

    val crossfadeLastSeconds: Flow<Int> = dataStore.data.map { prefs ->
        val active = prefs[KEY_CROSSFADE_SECONDS] ?: 0
        if (active > 0) {
            CrossfadeEngine.clampEnabledSeconds(active)
        } else {
            CrossfadeEngine.clampEnabledSeconds(
                prefs[KEY_CROSSFADE_LAST_SECONDS] ?: CrossfadeEngine.DEFAULT_ENABLED_SECONDS,
            )
        }
    }.distinctUntilChanged()

    val bitPerfectEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_BIT_PERFECT] ?: false
    }.distinctUntilChanged()

    val bluetoothAutoResumeEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_BLUETOOTH_AUTO_RESUME] ?: false
    }.distinctUntilChanged()

    val onlineLyricsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_ONLINE_LYRICS] ?: true
    }.distinctUntilChanged()

    val neteaseLyricsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_NETEASE_LYRICS] ?: false
    }.distinctUntilChanged()

    val themeMode: Flow<AppThemeMode> = dataStore.data.map { prefs ->
        val stored = prefs[KEY_THEME_MODE]
        AppThemeMode.entries.firstOrNull { it.name == stored } ?: AppThemeMode.ORANGE_DARK
    }.distinctUntilChanged()

    val dynamicAmbientColorEnabled: Flow<Boolean> = dataStore.data
        .map { it[KEY_DYNAMIC_AMBIENT_COLOR] ?: true }
        .distinctUntilChanged()

    val groupSubfoldersAsAlbums: Flow<Boolean> = dataStore.data
        .map { it[KEY_GROUP_SUBFOLDERS_AS_ALBUMS] ?: true }
        .distinctUntilChanged()

    val hapticFeedbackEnabled: Flow<Boolean> = dataStore.data
        .map { it[KEY_HAPTIC_FEEDBACK] ?: true }
        .distinctUntilChanged()

    val sortModesByScope: Flow<Map<LibrarySortScope, LibrarySortMode>> = dataStore.data
        .map(::decodeSortModesByScope)
        .distinctUntilChanged()

    val equalizerConfig: Flow<EqualizerConfig> = dataStore.data
        .map(::decodeEqualizerConfig)
        .distinctUntilChanged()

    val customEqualizerPresets: Flow<List<EqualizerPreset>> = dataStore.data
        .map(::decodeCustomPresets)
        .distinctUntilChanged()

    private fun decodeSortModesByScope(prefs: Preferences): Map<LibrarySortScope, LibrarySortMode> {
        val entries = prefs[KEY_SORT_MODES_BY_BROWSE].orEmpty()
        return buildMap {
            entries.forEach { raw ->
                val idx = raw.indexOf('=')
                if (idx > 0 && idx < raw.lastIndex) {
                    val scope = LibrarySortScope.entries.firstOrNull { it.name == raw.substring(0, idx) }
                    val sort = LibrarySortMode.entries.firstOrNull { it.name == raw.substring(idx + 1) }
                    if (scope != null && sort != null) {
                        put(scope, sort)
                    }
                }
            }
        }
    }

    private fun decodeEqualizerConfig(prefs: Preferences): EqualizerConfig {
        val enabled = prefs[KEY_EQ_ENABLED] ?: false
        val mode = EqualizerMode.entries.firstOrNull { it.name == prefs[KEY_EQ_MODE] }
            ?: EqualizerMode.GRAPHIC_10_BAND
        val preampDb = (prefs[KEY_EQ_PREAMP_X10] ?: 0) / 10f
        val rawBands = prefs[KEY_EQ_BANDS].orEmpty()
        val parsedBands = if (rawBands.isBlank()) {
            EqualizerDefaults.FLAT_BANDS
        } else {
            val parts = rawBands.split(',').mapNotNull { it.toFloatOrNull() }
            if (parts.size == EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.size) {
                parts
            } else {
                EqualizerDefaults.FLAT_BANDS
            }
        }
        val activePresetId = prefs[KEY_EQ_PRESET_ID] ?: EqualizerPresets.FLAT_ID
        val parametricName = prefs[KEY_EQ_PARAMETRIC_NAME].orEmpty()
        val parametricPreamp = (prefs[KEY_EQ_PARAMETRIC_PREAMP_X10] ?: 0) / 10f
        val parametricBands = decodeParametricBands(prefs[KEY_EQ_PARAMETRIC_BANDS].orEmpty())
        val balance = ((prefs[KEY_EQ_BALANCE_X100] ?: 0) / 100f).coerceIn(-1f, 1f)
        val monoEnabled = prefs[KEY_EQ_MONO] ?: false
        return EqualizerConfig(
            enabled = enabled,
            mode = mode,
            preampDb = preampDb,
            bandGainsDb = parsedBands,
            activePresetId = activePresetId,
            parametricProfileName = parametricName,
            parametricPreampDb = parametricPreamp,
            parametricBands = parametricBands,
            balance = balance,
            monoEnabled = monoEnabled,
        )
    }

    private fun decodeCustomPresets(prefs: Preferences): List<EqualizerPreset> = prefs[KEY_EQ_CUSTOM_PRESETS].orEmpty()
        .mapNotNull(::decodeCustomPreset)
        .sortedBy { it.name.lowercase(java.util.Locale.ROOT) }

    val excludedFolders: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[KEY_EXCLUDED_FOLDERS].orEmpty()
    }.distinctUntilChanged()

    val mediaStoreSyncStamp: Flow<MediaStoreSyncStamp> = dataStore.data.map { prefs ->
        MediaStoreSyncStamp(
            version = prefs[KEY_MS_VERSION].orEmpty(),
            generation = prefs[KEY_MS_GENERATION] ?: -1L,
        )
    }.distinctUntilChanged()

    val metadataSchemaVersion: Flow<Int> = dataStore.data.map { prefs ->
        prefs[KEY_METADATA_SCHEMA_VERSION] ?: 1
    }.distinctUntilChanged()

    val lastPlaybackSnapshot: Flow<LastPlaybackSnapshot> = playbackStore.data.map { prefs ->
        val source = if (prefs.contains(KEY_LAST_QUEUE_IDS)) {
            prefs
        } else {
            // One-time fallback read from legacy nichee_prefs so upgrades keep active session
            dataStore.data.first()
        }
        decodePlaybackSnapshot(source)
    }.distinctUntilChanged()

    suspend fun setRootFolderPath(path: String) {
        dataStore.edit { it[KEY_ROOT_FOLDER] = path }
    }

    suspend fun setReplayGainMode(mode: ReplayGainMode) {
        dataStore.edit { it[KEY_REPLAY_GAIN_MODE] = mode.name }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        val clamped = CrossfadeEngine.clampSeconds(seconds)
        dataStore.edit { prefs ->
            prefs[KEY_CROSSFADE_SECONDS] = clamped
            if (clamped > 0) {
                prefs[KEY_CROSSFADE_LAST_SECONDS] = clamped
            }
        }
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            if (enabled) {
                val restored = CrossfadeEngine.clampEnabledSeconds(
                    prefs[KEY_CROSSFADE_LAST_SECONDS] ?: CrossfadeEngine.DEFAULT_ENABLED_SECONDS,
                )
                prefs[KEY_CROSSFADE_SECONDS] = restored
                prefs[KEY_CROSSFADE_LAST_SECONDS] = restored
            } else {
                val current = prefs[KEY_CROSSFADE_SECONDS] ?: 0
                if (current > 0) {
                    prefs[KEY_CROSSFADE_LAST_SECONDS] = CrossfadeEngine.clampEnabledSeconds(current)
                }
                prefs[KEY_CROSSFADE_SECONDS] = 0
            }
        }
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

    suspend fun setDynamicAmbientColorEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DYNAMIC_AMBIENT_COLOR] = enabled }
    }

    suspend fun setGroupSubfoldersAsAlbums(enabled: Boolean) {
        dataStore.edit { it[KEY_GROUP_SUBFOLDERS_AS_ALBUMS] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setSortMode(scope: LibrarySortScope, sortMode: LibrarySortMode) {
        dataStore.edit { prefs ->
            val prefix = "${scope.name}="
            val updated = prefs[KEY_SORT_MODES_BY_BROWSE].orEmpty()
                .filterNot { it.startsWith(prefix) }
                .toMutableSet()
            if (sortMode != LibrarySortMode.DEFAULT) {
                updated.add("$prefix${sortMode.name}")
            }
            prefs[KEY_SORT_MODES_BY_BROWSE] = updated
        }
    }

    suspend fun setEqualizerConfig(config: EqualizerConfig) {
        dataStore.edit { prefs ->
            writeEqualizerConfig(prefs, config)
        }
    }

    suspend fun saveCustomEqualizerPreset(preset: EqualizerPreset, activateConfig: EqualizerConfig? = null) {
        dataStore.edit { prefs ->
            val encoded = encodeCustomPreset(preset)
            val prefix = "${preset.id}|"
            val updated = prefs[KEY_EQ_CUSTOM_PRESETS].orEmpty()
                .filterNot { it.startsWith(prefix) }
                .toMutableSet()
            updated.add(encoded)
            prefs[KEY_EQ_CUSTOM_PRESETS] = updated
            if (activateConfig != null) {
                writeEqualizerConfig(prefs, activateConfig)
            }
        }
    }

    suspend fun deleteCustomEqualizerPreset(presetId: String, updatedConfig: EqualizerConfig? = null) {
        dataStore.edit { prefs ->
            val prefix = "$presetId|"
            prefs[KEY_EQ_CUSTOM_PRESETS] = prefs[KEY_EQ_CUSTOM_PRESETS].orEmpty()
                .filterNot { it.startsWith(prefix) }
                .toSet()
            if (updatedConfig != null) {
                writeEqualizerConfig(prefs, updatedConfig)
            }
        }
    }

    private fun writeEqualizerConfig(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        config: EqualizerConfig,
    ) {
        prefs[KEY_EQ_ENABLED] = config.enabled
        prefs[KEY_EQ_MODE] = config.mode.name
        prefs[KEY_EQ_PREAMP_X10] = (config.preampDb * 10f).roundToInt()
        prefs[KEY_EQ_BANDS] = config.bandGainsDb.joinToString(",") { String.format(java.util.Locale.US, "%.1f", it) }
        prefs[KEY_EQ_PRESET_ID] = config.activePresetId
        prefs[KEY_EQ_PARAMETRIC_NAME] = config.parametricProfileName
        prefs[KEY_EQ_PARAMETRIC_PREAMP_X10] = (config.parametricPreampDb * 10f).roundToInt()
        prefs[KEY_EQ_PARAMETRIC_BANDS] = encodeParametricBands(config.parametricBands)
        prefs[KEY_EQ_BALANCE_X100] = (config.normalizedBalance * 100f).roundToInt().coerceIn(-100, 100)
        prefs[KEY_EQ_MONO] = config.monoEnabled
    }

    suspend fun setExcludedFolders(paths: Set<String>) {
        dataStore.edit { it[KEY_EXCLUDED_FOLDERS] = paths }
    }

    suspend fun addExcludedFolder(normPath: String) {
        if (normPath.isEmpty()) return
        dataStore.edit { prefs ->
            val updated = prefs[KEY_EXCLUDED_FOLDERS].orEmpty()
                .filterNot { PathNormalizer.isUnderRoot(it, normPath) }
                .toMutableSet()
                .apply { add(normPath) }
            prefs[KEY_EXCLUDED_FOLDERS] = updated
        }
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

    suspend fun readBackupSettingsAndEqualizer(): Pair<BackupSettings, BackupEqualizer> {
        val prefs = dataStore.data.first()
        val settings = BackupSettings(
            rootFolder = prefs[KEY_ROOT_FOLDER] ?: DEFAULT_ROOT_FOLDER,
            excludedFolders = prefs[KEY_EXCLUDED_FOLDERS].orEmpty(),
            replayGainMode = ReplayGainMode.entries.firstOrNull { it.name == prefs[KEY_REPLAY_GAIN_MODE] }
                ?: ReplayGainMode.OFF,
            crossfadeSeconds = CrossfadeEngine.clampSeconds(prefs[KEY_CROSSFADE_SECONDS] ?: 0),
            bitPerfectEnabled = prefs[KEY_BIT_PERFECT] ?: false,
            bluetoothAutoResumeEnabled = prefs[KEY_BLUETOOTH_AUTO_RESUME] ?: false,
            onlineLyricsEnabled = prefs[KEY_ONLINE_LYRICS] ?: true,
            neteaseLyricsEnabled = prefs[KEY_NETEASE_LYRICS] ?: false,
            themeMode = AppThemeMode.entries.firstOrNull { it.name == prefs[KEY_THEME_MODE] }
                ?: AppThemeMode.ORANGE_DARK,
            dynamicAmbientColorEnabled = prefs[KEY_DYNAMIC_AMBIENT_COLOR] ?: true,
            groupSubfoldersAsAlbums = prefs[KEY_GROUP_SUBFOLDERS_AS_ALBUMS] ?: true,
            hapticFeedbackEnabled = prefs[KEY_HAPTIC_FEEDBACK] ?: true,
            sortModesByScope = decodeSortModesByScope(prefs),
        )
        val eq = BackupEqualizer(
            config = decodeEqualizerConfig(prefs),
            customPresets = decodeCustomPresets(prefs),
        )
        return settings to eq
    }

    suspend fun restoreBackupSettingsAndEqualizer(settings: BackupSettings, equalizer: BackupEqualizer) {
        dataStore.edit { prefs ->
            prefs[KEY_ROOT_FOLDER] = settings.rootFolder
            prefs[KEY_EXCLUDED_FOLDERS] = settings.excludedFolders
            prefs[KEY_REPLAY_GAIN_MODE] = settings.replayGainMode.name
            val restoredCrossfade = CrossfadeEngine.clampSeconds(settings.crossfadeSeconds)
            prefs[KEY_CROSSFADE_SECONDS] = restoredCrossfade
            if (restoredCrossfade > 0) {
                prefs[KEY_CROSSFADE_LAST_SECONDS] = restoredCrossfade
            }
            prefs[KEY_BIT_PERFECT] = settings.bitPerfectEnabled
            prefs[KEY_BLUETOOTH_AUTO_RESUME] = settings.bluetoothAutoResumeEnabled
            prefs[KEY_ONLINE_LYRICS] = settings.onlineLyricsEnabled
            prefs[KEY_NETEASE_LYRICS] = settings.neteaseLyricsEnabled
            prefs[KEY_THEME_MODE] = settings.themeMode.name
            prefs[KEY_DYNAMIC_AMBIENT_COLOR] = settings.dynamicAmbientColorEnabled
            prefs[KEY_GROUP_SUBFOLDERS_AS_ALBUMS] = settings.groupSubfoldersAsAlbums
            prefs[KEY_HAPTIC_FEEDBACK] = settings.hapticFeedbackEnabled
            prefs[KEY_SORT_MODES_BY_BROWSE] = settings.sortModesByScope
                .filterValues { it != LibrarySortMode.DEFAULT }
                .map { (scope, mode) -> "${scope.name}=${mode.name}" }
                .toSet()
            writeEqualizerConfig(prefs, equalizer.config)
            prefs[KEY_EQ_CUSTOM_PRESETS] = equalizer.customPresets
                .map(::encodeCustomPreset)
                .toSet()
        }
    }

    suspend fun savePlaybackSnapshot(snapshot: LastPlaybackSnapshot) {
        val (windowIds, windowIndex) = trimQueueWindow(
            queueTrackIds = snapshot.queueTrackIds,
            currentIndex = snapshot.currentIndex,
        )
        val encodedIds = windowIds.joinToString(",")
        playbackStore.edit { prefs ->
            if (prefs[KEY_LAST_QUEUE_IDS] != encodedIds) {
                prefs[KEY_LAST_QUEUE_IDS] = encodedIds
            }
            prefs[KEY_LAST_QUEUE_INDEX] = windowIndex
            prefs[KEY_LAST_POSITION_MS] = snapshot.positionMs
            prefs[KEY_SHUFFLE] = snapshot.shuffleEnabled
            prefs[KEY_REPEAT_MODE] = snapshot.repeatMode
        }
    }

    private fun decodePlaybackSnapshot(prefs: Preferences): LastPlaybackSnapshot {
        val ids = prefs[KEY_LAST_QUEUE_IDS]
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            .orEmpty()
        return LastPlaybackSnapshot(
            queueTrackIds = ids,
            currentIndex = prefs[KEY_LAST_QUEUE_INDEX] ?: 0,
            positionMs = prefs[KEY_LAST_POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[KEY_SHUFFLE] ?: false,
            repeatMode = prefs[KEY_REPEAT_MODE] ?: 0,
        )
    }

    companion object {
        const val DEFAULT_ROOT_FOLDER = "Music"
        const val MAX_PERSISTED_QUEUE_IDS = 500

        /**
         * Bounds persisted queue snapshots to a window centered around [currentIndex] so shuffling
         * a 20,000-track library never serializes ~200 KB to DataStore on every skip or pause (M15 H-02).
         */
        internal fun trimQueueWindow(
            queueTrackIds: List<Long>,
            currentIndex: Int,
            maxWindowSize: Int = MAX_PERSISTED_QUEUE_IDS,
        ): Pair<List<Long>, Int> {
            if (queueTrackIds.isEmpty()) return emptyList<Long>() to 0
            val safeIndex = currentIndex.coerceIn(0, queueTrackIds.lastIndex)
            if (queueTrackIds.size <= maxWindowSize || maxWindowSize <= 0) {
                return queueTrackIds to safeIndex
            }
            val half = maxWindowSize / 2
            var start = (safeIndex - half).coerceAtLeast(0)
            val end = (start + maxWindowSize).coerceAtMost(queueTrackIds.size)
            start = (end - maxWindowSize).coerceAtLeast(0)
            return queueTrackIds.subList(start, end) to (safeIndex - start)
        }

        private val KEY_ROOT_FOLDER = stringPreferencesKey("root_folder_path")
        private val KEY_REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
        private val KEY_CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        private val KEY_CROSSFADE_LAST_SECONDS = intPreferencesKey("crossfade_last_seconds")
        private val KEY_BIT_PERFECT = booleanPreferencesKey("bit_perfect_enabled")
        private val KEY_BLUETOOTH_AUTO_RESUME = booleanPreferencesKey("bluetooth_auto_resume")
        private val KEY_ONLINE_LYRICS = booleanPreferencesKey("online_lyrics_enabled")
        private val KEY_NETEASE_LYRICS = booleanPreferencesKey("netease_lyrics_enabled")
        private val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
        private val KEY_DYNAMIC_AMBIENT_COLOR = booleanPreferencesKey("dynamic_ambient_color_enabled")
        private val KEY_SORT_MODES_BY_BROWSE = stringSetPreferencesKey("sort_modes_by_browse_mode")
        private val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        private val KEY_EQ_MODE = stringPreferencesKey("eq_mode")
        private val KEY_EQ_PREAMP_X10 = intPreferencesKey("eq_preamp_x10")
        private val KEY_EQ_BANDS = stringPreferencesKey("eq_bands")
        private val KEY_EQ_PRESET_ID = stringPreferencesKey("eq_preset_id")
        private val KEY_EQ_PARAMETRIC_NAME = stringPreferencesKey("eq_parametric_name")
        private val KEY_EQ_PARAMETRIC_PREAMP_X10 = intPreferencesKey("eq_parametric_preamp_x10")
        private val KEY_EQ_PARAMETRIC_BANDS = stringPreferencesKey("eq_parametric_bands")
        private val KEY_EQ_CUSTOM_PRESETS = stringSetPreferencesKey("eq_custom_presets")
        private val KEY_EQ_BALANCE_X100 = intPreferencesKey("eq_balance_x100")
        private val KEY_EQ_MONO = booleanPreferencesKey("eq_mono_enabled")

        internal fun encodeParametricBands(bands: List<EqualizerBand>): String = bands.joinToString(";") { b ->
            String.format(
                java.util.Locale.US,
                "%s:%.2f:%.2f:%.3f",
                b.type.name,
                b.frequencyHz,
                b.gainDb,
                b.q,
            )
        }

        internal fun decodeParametricBands(raw: String): List<EqualizerBand> {
            if (raw.isBlank()) return emptyList()
            return raw.split(';').mapNotNull { token ->
                val parts = token.split(':')
                if (parts.size != 4) return@mapNotNull null
                val type = BiquadFilterType.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
                val freq = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                val gain = parts[2].toFloatOrNull() ?: return@mapNotNull null
                val q = parts[3].toDoubleOrNull() ?: return@mapNotNull null
                EqualizerBand(frequencyHz = freq, gainDb = gain, q = q, type = type)
            }
        }

        internal fun encodeCustomPreset(preset: EqualizerPreset): String {
            val safeName = preset.name.replace("|", " ").trim().ifBlank { "Custom" }
            val gains = preset.bandGainsDb.joinToString(",") {
                String.format(java.util.Locale.US, "%.1f", it)
            }
            return String.format(
                java.util.Locale.US,
                "%s|%s|%.1f|%s",
                preset.id,
                safeName,
                preset.preampDb,
                gains,
            )
        }

        internal fun decodeCustomPreset(raw: String): EqualizerPreset? {
            val parts = raw.split('|')
            if (parts.size != 4) return null
            val id = parts[0].ifBlank { return null }
            val name = parts[1].ifBlank { return null }
            val preamp = parts[2].toFloatOrNull() ?: return null
            val gains = parts[3].split(',').mapNotNull { it.toFloatOrNull() }
            if (gains.size != EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.size) return null
            return EqualizerPreset(
                id = id,
                name = name,
                isBuiltIn = false,
                mode = EqualizerMode.GRAPHIC_10_BAND,
                preampDb = preamp,
                bandGainsDb = gains,
            )
        }
        private val KEY_EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        private val KEY_LAST_QUEUE_IDS = stringPreferencesKey("last_queue_ids")
        private val KEY_LAST_QUEUE_INDEX = intPreferencesKey("last_queue_index")
        private val KEY_LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        private val KEY_SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        private val KEY_REPEAT_MODE = intPreferencesKey("repeat_mode")
        private val KEY_MS_VERSION = stringPreferencesKey("mediastore_version")
        private val KEY_MS_GENERATION = longPreferencesKey("mediastore_generation")
        private val KEY_METADATA_SCHEMA_VERSION = intPreferencesKey("metadata_schema_version")
        private val KEY_GROUP_SUBFOLDERS_AS_ALBUMS = booleanPreferencesKey("group_subfolders_as_albums")
        private val KEY_HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback_enabled")
    }
}
