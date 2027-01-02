package com.namnh.nichee.domain

import com.namnh.nichee.data.db.FavoriteTrackEntity
import com.namnh.nichee.data.db.FolderAliasEntity
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.data.db.TrackOverrideEntity
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.data.scanner.PathNormalizer
import java.util.Locale

data class BackupSettings(
    val rootFolder: String = LibraryPreferences.DEFAULT_ROOT_FOLDER,
    val excludedFolders: Set<String> = emptySet(),
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val crossfadeSeconds: Int = 0,
    val bitPerfectEnabled: Boolean = false,
    val bluetoothAutoResumeEnabled: Boolean = false,
    val onlineLyricsEnabled: Boolean = true,
    val neteaseLyricsEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.ORANGE_DARK,
    val dynamicAmbientColorEnabled: Boolean = true,
    val groupSubfoldersAsAlbums: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val sortModesByScope: Map<LibrarySortScope, LibrarySortMode> = emptyMap(),
)

data class BackupEqualizer(
    val config: EqualizerConfig = EqualizerConfig(),
    val customPresets: List<EqualizerPreset> = emptyList(),
)

data class BackupPlaylistTrack(
    val stableKey: String,
    val displayTitle: String,
    val displaySubtitle: String,
    val position: Int,
    val addedAtMs: Long,
)

data class BackupPlaylist(
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val tracks: List<BackupPlaylistTrack>,
)

data class NicheeBackupPayload(
    val schemaVersion: Int = BackupPayloadCodec.CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long = 0L,
    val settings: BackupSettings = BackupSettings(),
    val equalizer: BackupEqualizer = BackupEqualizer(),
    val folderAliases: List<FolderAliasEntity> = emptyList(),
    val trackOverrides: List<TrackOverrideEntity> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val playHistory: List<PlayHistoryEntity> = emptyList(),
    val favorites: List<FavoriteTrackEntity> = emptyList(),
) {
    fun summarize(): BackupSummary = BackupSummary(
        playlistCount = playlists.size,
        folderAliasCount = folderAliases.size,
        trackOverrideCount = trackOverrides.size,
        playHistoryCount = playHistory.size,
        customEqPresetCount = equalizer.customPresets.size,
        favoriteCount = favorites.size,
    )
}

data class BackupSummary(
    val playlistCount: Int = 0,
    val folderAliasCount: Int = 0,
    val trackOverrideCount: Int = 0,
    val playHistoryCount: Int = 0,
    val customEqPresetCount: Int = 0,
    val favoriteCount: Int = 0,
)

/**
 * Pure-Kotlin JSON codec for portable offline backups.
 *
 * Guarantees:
 * - Strictly excludes device model, OS version, serials, hardware routes, and storage IDs.
 * - All track references use portable [stableKey]s.
 * - Validates [schemaVersion] and gracefully ignores unknown forward-compatible fields.
 */
object BackupPayloadCodec {

    const val APP_SIGNATURE: String = "nichee"
    const val CURRENT_SCHEMA_VERSION: Int = 1

    fun encode(payload: NicheeBackupPayload, pretty: Boolean = false): String {
        val root = linkedMapOf<String, JsonValue>(
            "app" to JsonValue.Str(APP_SIGNATURE),
            "schemaVersion" to intNum(payload.schemaVersion),
            "exportedAtMs" to longNum(payload.exportedAtMs),
            "settings" to encodeSettings(payload.settings),
            "equalizer" to encodeEqualizer(payload.equalizer),
            "folderAliases" to JsonValue.Arr(payload.folderAliases.map(::encodeFolderAlias)),
            "trackOverrides" to JsonValue.Arr(payload.trackOverrides.map(::encodeTrackOverride)),
            "playlists" to JsonValue.Arr(payload.playlists.map(::encodePlaylist)),
            "playHistory" to JsonValue.Arr(payload.playHistory.map(::encodePlayHistory)),
            "favorites" to JsonValue.Arr(payload.favorites.map(::encodeFavorite)),
        )
        return MinimalJson.stringify(JsonValue.Obj(root), pretty = pretty)
    }

    fun decode(rawJson: String): Result<NicheeBackupPayload> = runCatching {
        if (rawJson.isBlank()) throw IllegalArgumentException("Backup file is empty")
        val root = MinimalJson.parse(rawJson) as? JsonValue.Obj
            ?: throw IllegalArgumentException("Backup root must be a JSON object")

        val app = root.stringOrNull("app")
        if (app == null || !app.equals(APP_SIGNATURE, ignoreCase = true)) {
            throw IllegalArgumentException("Unsupported or missing backup source: ${app ?: "<missing>"}")
        }

        val schemaVersion = root.intOrNull("schemaVersion")
            ?: throw IllegalArgumentException("Missing schemaVersion field")
        if (schemaVersion < 1 || schemaVersion > CURRENT_SCHEMA_VERSION) {
            throw IllegalArgumentException(
                "Unsupported backup schemaVersion $schemaVersion (supported: 1..$CURRENT_SCHEMA_VERSION)",
            )
        }

        val exportedAtMs = root.longOrDefault("exportedAtMs", 0L).coerceAtLeast(0L)
        val settings = decodeSettings(root.objOrNull("settings"))
        val equalizer = decodeEqualizer(root.objOrNull("equalizer"))
        val folderAliases = root.arrOrEmpty("folderAliases").mapNotNull(::decodeFolderAlias)
        val trackOverrides = root.arrOrEmpty("trackOverrides").mapNotNull(::decodeTrackOverride)
        val playlists = root.arrOrEmpty("playlists").mapNotNull(::decodePlaylist)
        val playHistory = root.arrOrEmpty("playHistory").mapNotNull(::decodePlayHistory)
        val favorites = root.arrOrEmpty("favorites").mapNotNull(::decodeFavorite)

        NicheeBackupPayload(
            schemaVersion = schemaVersion,
            exportedAtMs = exportedAtMs,
            settings = settings,
            equalizer = equalizer,
            folderAliases = folderAliases,
            trackOverrides = trackOverrides,
            playlists = playlists,
            playHistory = playHistory,
            favorites = favorites,
        )
    }

    private fun encodeSettings(s: BackupSettings): JsonValue.Obj {
        val sortObj = LinkedHashMap<String, JsonValue>()
        s.sortModesByScope.entries
            .sortedBy { it.key.name }
            .forEach { (scope, mode) ->
                if (mode != LibrarySortMode.DEFAULT) {
                    sortObj[scope.name] = JsonValue.Str(mode.name)
                }
            }
        return JsonValue.Obj(
            linkedMapOf(
                "rootFolder" to JsonValue.Str(s.rootFolder),
                "excludedFolders" to JsonValue.Arr(s.excludedFolders.sorted().map { JsonValue.Str(it) }),
                "replayGainMode" to JsonValue.Str(s.replayGainMode.name),
                "crossfadeSeconds" to intNum(CrossfadeEngine.clampSeconds(s.crossfadeSeconds)),
                "bitPerfectEnabled" to JsonValue.Bool(s.bitPerfectEnabled),
                "bluetoothAutoResumeEnabled" to JsonValue.Bool(s.bluetoothAutoResumeEnabled),
                "onlineLyricsEnabled" to JsonValue.Bool(s.onlineLyricsEnabled),
                "neteaseLyricsEnabled" to JsonValue.Bool(s.neteaseLyricsEnabled),
                "themeMode" to JsonValue.Str(s.themeMode.name),
                "dynamicAmbientColorEnabled" to JsonValue.Bool(s.dynamicAmbientColorEnabled),
                "groupSubfoldersAsAlbums" to JsonValue.Bool(s.groupSubfoldersAsAlbums),
                "hapticFeedbackEnabled" to JsonValue.Bool(s.hapticFeedbackEnabled),
                "sortModesByScope" to JsonValue.Obj(sortObj),
            ),
        )
    }

    private fun decodeSettings(obj: JsonValue.Obj?): BackupSettings {
        if (obj == null) return BackupSettings()
        val sortModes = buildMap {
            obj.objOrNull("sortModesByScope")?.fields?.forEach { (k, v) ->
                val scope = LibrarySortScope.entries.firstOrNull { it.name == k }
                val modeName = (v as? JsonValue.Str)?.value
                val mode = LibrarySortMode.entries.firstOrNull { it.name == modeName }
                if (scope != null && mode != null && mode != LibrarySortMode.DEFAULT) {
                    put(scope, mode)
                }
            }
        }
        val excluded = obj.arrOrEmpty("excludedFolders")
            .mapNotNull {
                (it as? JsonValue.Str)?.value?.let(PathNormalizer::normalizeRelativePath)?.takeIf { s ->
                    s.isNotEmpty()
                }
            }
            .toSet()
        val rawRootFolder = obj.stringOrNull("rootFolder")
        val normalizedRootFolder = if (rawRootFolder != null) {
            PathNormalizer.normalizeRelativePath(rawRootFolder)
        } else {
            LibraryPreferences.DEFAULT_ROOT_FOLDER
        }

        return BackupSettings(
            rootFolder = normalizedRootFolder,
            excludedFolders = excluded,
            replayGainMode = ReplayGainMode.entries.firstOrNull { it.name == obj.stringOrNull("replayGainMode") }
                ?: ReplayGainMode.OFF,
            crossfadeSeconds = CrossfadeEngine.clampSeconds(obj.intOrNull("crossfadeSeconds") ?: 0),
            bitPerfectEnabled = obj.boolOrDefault("bitPerfectEnabled", false),
            bluetoothAutoResumeEnabled = obj.boolOrDefault("bluetoothAutoResumeEnabled", false),
            onlineLyricsEnabled = obj.boolOrDefault("onlineLyricsEnabled", true),
            neteaseLyricsEnabled = obj.boolOrDefault("neteaseLyricsEnabled", false),
            themeMode = AppThemeMode.entries.firstOrNull { it.name == obj.stringOrNull("themeMode") }
                ?: AppThemeMode.ORANGE_DARK,
            dynamicAmbientColorEnabled = obj.boolOrDefault("dynamicAmbientColorEnabled", true),
            groupSubfoldersAsAlbums = obj.boolOrDefault("groupSubfoldersAsAlbums", true),
            hapticFeedbackEnabled = obj.boolOrDefault("hapticFeedbackEnabled", true),
            sortModesByScope = sortModes,
        )
    }

    private fun encodeEqualizer(eq: BackupEqualizer): JsonValue.Obj {
        val c = eq.config
        return JsonValue.Obj(
            linkedMapOf(
                "enabled" to JsonValue.Bool(c.enabled),
                "mode" to JsonValue.Str(c.mode.name),
                "preampDb" to floatNum(c.preampDb),
                "bandGainsDb" to JsonValue.Arr(c.bandGainsDb.map(::floatNum)),
                "activePresetId" to JsonValue.Str(c.activePresetId),
                "parametricProfileName" to JsonValue.Str(c.parametricProfileName),
                "parametricPreampDb" to floatNum(c.parametricPreampDb),
                "parametricBands" to JsonValue.Arr(c.parametricBands.map(::encodeParametricBand)),
                "balance" to floatNum(c.normalizedBalance),
                "monoEnabled" to JsonValue.Bool(c.monoEnabled),
                "customPresets" to JsonValue.Arr(eq.customPresets.map(::encodeCustomPreset)),
            ),
        )
    }

    private fun decodeEqualizer(obj: JsonValue.Obj?): BackupEqualizer {
        if (obj == null) return BackupEqualizer()
        val parsedBands = obj.arrOrEmpty("bandGainsDb").mapNotNull { (it as? JsonValue.Num)?.value?.toFloat() }
        val graphicBands = if (parsedBands.size == EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.size) {
            parsedBands.map { it.coerceIn(-12f, 12f) }
        } else {
            EqualizerDefaults.FLAT_BANDS
        }
        val parametricBands = obj.arrOrEmpty("parametricBands").mapNotNull(::decodeParametricBand)
        val customPresets = obj.arrOrEmpty("customPresets").mapNotNull(::decodeCustomPreset)
        val config = EqualizerConfig(
            enabled = obj.boolOrDefault("enabled", false),
            mode = EqualizerMode.entries.firstOrNull { it.name == obj.stringOrNull("mode") }
                ?: EqualizerMode.GRAPHIC_10_BAND,
            preampDb = obj.floatOrDefault("preampDb", 0f).coerceIn(-12f, 12f),
            bandGainsDb = graphicBands,
            activePresetId = obj.stringOrNull("activePresetId")?.ifBlank { EqualizerPresets.FLAT_ID }
                ?: EqualizerPresets.FLAT_ID,
            parametricProfileName = obj.stringOrNull("parametricProfileName").orEmpty(),
            parametricPreampDb = obj.floatOrDefault("parametricPreampDb", 0f)
                .coerceIn(EqualizerDefaults.PARAMETRIC_MIN_PREAMP_DB, EqualizerDefaults.MAX_GAIN_DB),
            parametricBands = parametricBands,
            balance = obj.floatOrDefault("balance", 0f).coerceIn(-1f, 1f),
            monoEnabled = obj.boolOrDefault("monoEnabled", false),
        )
        return BackupEqualizer(config = config, customPresets = customPresets)
    }

    private fun encodeParametricBand(band: EqualizerBand): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "type" to JsonValue.Str(band.type.name),
            "frequencyHz" to doubleNum(band.frequencyHz),
            "gainDb" to floatNum(band.gainDb),
            "q" to doubleNum(band.q),
        ),
    )

    private fun decodeParametricBand(value: JsonValue): EqualizerBand? {
        val obj = value as? JsonValue.Obj ?: return null
        val type = BiquadFilterType.entries.firstOrNull { it.name == obj.stringOrNull("type") } ?: return null
        val freq = obj.doubleOrNull("frequencyHz")?.takeIf { it in 10.0..24_000.0 } ?: return null
        val gain = obj.floatOrNull("gainDb")?.coerceIn(-24f, 24f) ?: return null
        val q = obj.doubleOrNull("q")?.takeIf { it in 0.1..20.0 } ?: return null
        return EqualizerBand(frequencyHz = freq, gainDb = gain, q = q, type = type)
    }

    private fun encodeCustomPreset(preset: EqualizerPreset): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "id" to JsonValue.Str(preset.id),
            "name" to JsonValue.Str(preset.name),
            "preampDb" to floatNum(preset.preampDb),
            "bandGainsDb" to JsonValue.Arr(preset.bandGainsDb.map(::floatNum)),
        ),
    )

    private fun decodeCustomPreset(value: JsonValue): EqualizerPreset? {
        val obj = value as? JsonValue.Obj ?: return null
        val id = obj.stringOrNull("id")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val name = obj.stringOrNull("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val preamp = obj.floatOrDefault("preampDb", 0f).coerceIn(-12f, 12f)
        val gains = obj.arrOrEmpty("bandGainsDb").mapNotNull { (it as? JsonValue.Num)?.value?.toFloat() }
        if (gains.size != EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.size) return null
        return EqualizerPreset(
            id = id,
            name = name,
            isBuiltIn = false,
            mode = EqualizerMode.GRAPHIC_10_BAND,
            preampDb = preamp,
            bandGainsDb = gains.map { it.coerceIn(-12f, 12f) },
        )
    }

    private fun encodeFolderAlias(alias: FolderAliasEntity): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "folderPath" to JsonValue.Str(alias.folderPath),
            "displayName" to JsonValue.Str(alias.displayName),
            "updatedAtMs" to longNum(alias.updatedAtMs),
        ),
    )

    private fun decodeFolderAlias(value: JsonValue): FolderAliasEntity? {
        val obj = value as? JsonValue.Obj ?: return null
        val path = obj.stringOrNull("folderPath")
            ?.let(PathNormalizer::normalizeRelativePath)
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val name = obj.stringOrNull("displayName")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val updated = obj.longOrDefault("updatedAtMs", 0L).coerceAtLeast(0L)
        return FolderAliasEntity(folderPath = path, displayName = name, updatedAtMs = updated)
    }

    private fun encodeTrackOverride(entity: TrackOverrideEntity): JsonValue.Obj {
        val fields = linkedMapOf<String, JsonValue>(
            "stableKey" to JsonValue.Str(entity.stableKey),
        )
        entity.title?.let { fields["title"] = JsonValue.Str(it) }
        entity.artist?.let { fields["artist"] = JsonValue.Str(it) }
        entity.album?.let { fields["album"] = JsonValue.Str(it) }
        entity.albumArtist?.let { fields["albumArtist"] = JsonValue.Str(it) }
        entity.genre?.let { fields["genre"] = JsonValue.Str(it) }
        entity.year?.let { fields["year"] = intNum(it) }
        entity.trackNumber?.let { fields["trackNumber"] = intNum(it) }
        fields["updatedAtMs"] = longNum(entity.updatedAtMs)
        return JsonValue.Obj(fields)
    }

    private fun decodeTrackOverride(value: JsonValue): TrackOverrideEntity? {
        val obj = value as? JsonValue.Obj ?: return null
        val key = obj.stringOrNull("stableKey")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return TrackOverrideEntity(
            stableKey = key,
            title = obj.stringOrNull("title"),
            artist = obj.stringOrNull("artist"),
            album = obj.stringOrNull("album"),
            albumArtist = obj.stringOrNull("albumArtist"),
            genre = obj.stringOrNull("genre"),
            year = obj.intOrNull("year"),
            trackNumber = obj.intOrNull("trackNumber"),
            updatedAtMs = obj.longOrDefault("updatedAtMs", 0L).coerceAtLeast(0L),
        )
    }

    private fun encodePlaylist(playlist: BackupPlaylist): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "name" to JsonValue.Str(playlist.name),
            "createdAtMs" to longNum(playlist.createdAtMs),
            "updatedAtMs" to longNum(playlist.updatedAtMs),
            "tracks" to JsonValue.Arr(playlist.tracks.map(::encodePlaylistTrack)),
        ),
    )

    private fun decodePlaylist(value: JsonValue): BackupPlaylist? {
        val obj = value as? JsonValue.Obj ?: return null
        val name = obj.stringOrNull("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val created = obj.longOrDefault("createdAtMs", 0L).coerceAtLeast(0L)
        val updated = obj.longOrDefault("updatedAtMs", created).coerceAtLeast(0L)
        val tracks = obj.arrOrEmpty("tracks").mapIndexedNotNull { idx, item ->
            decodePlaylistTrack(item, fallbackPosition = idx)
        }
        return BackupPlaylist(name = name, createdAtMs = created, updatedAtMs = updated, tracks = tracks)
    }

    private fun encodePlaylistTrack(track: BackupPlaylistTrack): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "stableKey" to JsonValue.Str(track.stableKey),
            "displayTitle" to JsonValue.Str(track.displayTitle),
            "displaySubtitle" to JsonValue.Str(track.displaySubtitle),
            "position" to intNum(track.position),
            "addedAtMs" to longNum(track.addedAtMs),
        ),
    )

    private fun decodePlaylistTrack(value: JsonValue, fallbackPosition: Int): BackupPlaylistTrack? {
        val obj = value as? JsonValue.Obj ?: return null
        val key = obj.stringOrNull("stableKey")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return BackupPlaylistTrack(
            stableKey = key,
            displayTitle = obj.stringOrNull("displayTitle").orEmpty(),
            displaySubtitle = obj.stringOrNull("displaySubtitle").orEmpty(),
            position = obj.intOrNull("position")?.coerceAtLeast(0) ?: fallbackPosition,
            addedAtMs = obj.longOrDefault("addedAtMs", 0L).coerceAtLeast(0L),
        )
    }

    private fun encodePlayHistory(entity: PlayHistoryEntity): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "stableKey" to JsonValue.Str(entity.stableKey),
            "playCount" to intNum(entity.playCount),
            "lastPlayedAtMs" to longNum(entity.lastPlayedAtMs),
            "totalPlayedMs" to longNum(entity.totalPlayedMs),
        ),
    )

    private fun decodePlayHistory(value: JsonValue): PlayHistoryEntity? {
        val obj = value as? JsonValue.Obj ?: return null
        val key = obj.stringOrNull("stableKey")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val count = obj.intOrNull("playCount")?.takeIf { it > 0 } ?: return null
        val lastPlayed = obj.longOrDefault("lastPlayedAtMs", 0L).coerceAtLeast(0L)
        val totalMs = obj.longOrDefault("totalPlayedMs", 0L).coerceAtLeast(0L)
        return PlayHistoryEntity(
            stableKey = key,
            playCount = count,
            lastPlayedAtMs = lastPlayed,
            totalPlayedMs = totalMs,
        )
    }

    private fun encodeFavorite(entity: FavoriteTrackEntity): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "stableKey" to JsonValue.Str(entity.stableKey),
            "addedAtMs" to longNum(entity.addedAtMs),
        ),
    )

    private fun decodeFavorite(value: JsonValue): FavoriteTrackEntity? {
        val obj = value as? JsonValue.Obj ?: return null
        val key = obj.stringOrNull("stableKey")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val addedAt = obj.longOrDefault("addedAtMs", 0L).coerceAtLeast(0L)
        return FavoriteTrackEntity(stableKey = key, addedAtMs = addedAt)
    }

    private fun intNum(value: Int): JsonValue.Num = JsonValue.Num(value.toDouble(), value.toString())
    private fun longNum(value: Long): JsonValue.Num = JsonValue.Num(value.toDouble(), value.toString())
    private fun floatNum(value: Float): JsonValue.Num =
        JsonValue.Num(value.toDouble(), String.format(Locale.US, "%.2f", value))
    private fun doubleNum(value: Double): JsonValue.Num = JsonValue.Num(value, String.format(Locale.US, "%.3f", value))

    private fun JsonValue.Obj.objOrNull(key: String): JsonValue.Obj? = fields[key] as? JsonValue.Obj
    private fun JsonValue.Obj.arrOrEmpty(key: String): List<JsonValue> =
        (fields[key] as? JsonValue.Arr)?.items.orEmpty()
    private fun JsonValue.Obj.stringOrNull(key: String): String? = (fields[key] as? JsonValue.Str)?.value
    private fun JsonValue.Obj.boolOrDefault(key: String, default: Boolean): Boolean =
        (fields[key] as? JsonValue.Bool)?.value ?: default
    private fun JsonValue.Obj.intOrNull(key: String): Int? = (fields[key] as? JsonValue.Num)?.let {
        it.raw.toIntOrNull()
            ?: it.value.takeIf { d ->
                d.isFinite() && d % 1.0 == 0.0 && d >= Int.MIN_VALUE && d <= Int.MAX_VALUE
            }?.toInt()
    }
    private fun JsonValue.Obj.longOrDefault(key: String, default: Long): Long =
        (fields[key] as? JsonValue.Num)?.let { it.raw.toLongOrNull() ?: it.value.toLong() } ?: default
    private fun JsonValue.Obj.floatOrNull(key: String): Float? = (fields[key] as? JsonValue.Num)?.value?.toFloat()
    private fun JsonValue.Obj.floatOrDefault(key: String, default: Float): Float = floatOrNull(key) ?: default
    private fun JsonValue.Obj.doubleOrNull(key: String): Double? = (fields[key] as? JsonValue.Num)?.value
}
