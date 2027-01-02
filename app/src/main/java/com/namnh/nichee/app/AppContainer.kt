package com.namnh.nichee.app

import android.content.Context
import com.namnh.nichee.data.db.NicheeDatabase
import com.namnh.nichee.data.library.BackupRestoreRepository
import com.namnh.nichee.data.library.DiagnosticsExportRepository
import com.namnh.nichee.data.library.FavoritesRepository
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.data.library.PlayHistoryRepository
import com.namnh.nichee.data.library.PlaylistRepository
import com.namnh.nichee.data.lyrics.LyricsRepository
import com.namnh.nichee.data.scanner.AudioMetadataReader
import com.namnh.nichee.data.scanner.MediaStoreScanner
import com.namnh.nichee.playback.EqualizerSinkController
import com.namnh.nichee.playback.PlaybackController
import com.namnh.nichee.playback.SleepTimerController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Manual dependency container for the application.
 * Holds shared dispatchers, database, preferences, and repositories without a DI framework.
 */
class AppContainer(
    private val appContext: Context? = null,
    val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val context: Context
        get() = checkNotNull(appContext) { "AppContainer requires an Application Context." }

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + defaultDispatcher)

    val equalizerSinkController: EqualizerSinkController = EqualizerSinkController()

    val sleepTimerController: SleepTimerController = SleepTimerController()

    val userScrubbingFlow: MutableStateFlow<Boolean> = MutableStateFlow(false)

    val database: NicheeDatabase by lazy { NicheeDatabase.create(context) }

    val libraryPreferences: LibraryPreferences by lazy { LibraryPreferences(context) }

    private val audioMetadataReader: AudioMetadataReader by lazy { AudioMetadataReader(context) }

    private val mediaStoreScanner: MediaStoreScanner by lazy {
        MediaStoreScanner(
            context = context,
            trackDao = database.trackDao(),
            metadataReader = audioMetadataReader,
            ioDispatcher = ioDispatcher,
        )
    }

    val libraryRepository: LibraryRepository by lazy {
        LibraryRepository(
            trackDao = database.trackDao(),
            metadataOverrideDao = database.metadataOverrideDao(),
            scanner = mediaStoreScanner,
            preferences = libraryPreferences,
            repoScope = appScope,
            defaultDispatcher = defaultDispatcher,
        )
    }

    val playlistRepository: PlaylistRepository by lazy {
        PlaylistRepository(
            context = context,
            playlistDao = database.playlistDao(),
            libraryRepository = libraryRepository,
            repoScope = appScope,
            ioDispatcher = ioDispatcher,
            defaultDispatcher = defaultDispatcher,
        )
    }

    val playHistoryRepository: PlayHistoryRepository by lazy {
        PlayHistoryRepository(
            playHistoryDao = database.playHistoryDao(),
            repoScope = appScope,
            ioDispatcher = ioDispatcher,
            defaultDispatcher = defaultDispatcher,
        )
    }

    val favoritesRepository: FavoritesRepository by lazy {
        FavoritesRepository(
            favoriteDao = database.favoriteDao(),
            repoScope = appScope,
            ioDispatcher = ioDispatcher,
        )
    }

    val backupRestoreRepository: BackupRestoreRepository by lazy {
        BackupRestoreRepository(
            context = context,
            database = database,
            preferences = libraryPreferences,
            equalizerSinkController = equalizerSinkController,
            ioDispatcher = ioDispatcher,
        )
    }

    val diagnosticsExportRepository: DiagnosticsExportRepository by lazy {
        DiagnosticsExportRepository(
            context = context,
            database = database,
            preferences = libraryPreferences,
            equalizerSinkController = equalizerSinkController,
            ioDispatcher = ioDispatcher,
        )
    }

    val lyricsRepository: LyricsRepository by lazy {
        LyricsRepository(
            context = context,
            lyricsDao = database.lyricsDao(),
            preferences = libraryPreferences,
            ioDispatcher = ioDispatcher,
        )
    }

    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = context,
            defaultDispatcher = defaultDispatcher,
        )
    }
}
