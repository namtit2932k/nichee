package com.namnh.nichee.data.library

import android.os.SystemClock
import android.util.Log
import com.namnh.nichee.data.db.PlayHistoryDao
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.domain.ListeningStatsAssembler
import com.namnh.nichee.domain.ListeningStatsSummary
import com.namnh.nichee.domain.LiveListeningSession
import com.namnh.nichee.domain.PlayCommitEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Offline repository for listening history and playback stats backed by Room `play_history`.
 * Also exposes a lightweight live playback session snapshot so History UI's Listening Time ticks
 * smoothly in sync with Now Playing without polling the database.
 */
class PlayHistoryRepository(
    private val playHistoryDao: PlayHistoryDao,
    repoScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val writeMutex = Mutex()
    private val _liveSession = MutableStateFlow(LiveListeningSession())
    val liveSessionFlow: StateFlow<LiveListeningSession> = _liveSession.asStateFlow()

    private val _inFlightDeltaMs = MutableStateFlow(0L)
    val inFlightDeltaMsFlow: StateFlow<Long> = _inFlightDeltaMs.asStateFlow()

    val entriesFlow: Flow<List<PlayHistoryEntity>> =
        playHistoryDao.observeAll()
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    val summaryFlow: Flow<ListeningStatsSummary> =
        entriesFlow
            .map { ListeningStatsAssembler.summarize(it) }
            .distinctUntilChanged()
            .flowOn(defaultDispatcher)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    fun updateLiveSession(session: LiveListeningSession) {
        _liveSession.value = session
    }

    /**
     * Bridges the async DB write with [_inFlightDeltaMs] so live listening time never dips
     * for a frame between PlayHistoryTracker committing and Room's Flow emitting.
     */
    fun commitEventAsync(scope: CoroutineScope, event: PlayCommitEvent) {
        val delta = when (event) {
            is PlayCommitEvent.RecordPlay -> event.deltaPlayedMs.coerceAtLeast(0L)
            is PlayCommitEvent.AddListeningTime -> event.deltaPlayedMs.coerceAtLeast(0L)
        }
        if (delta > 0L) {
            _inFlightDeltaMs.update { it + delta }
        }
        scope.launch(ioDispatcher) {
            try {
                applyCommitEvent(event)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PlayHistoryRepository", "Failed to persist play history event: ${e.message}")
            } finally {
                if (delta > 0L) {
                    _inFlightDeltaMs.update { (it - delta).coerceAtLeast(0L) }
                }
            }
        }
    }

    suspend fun applyCommitEvent(event: PlayCommitEvent) = withContext(ioDispatcher) {
        writeMutex.withLock {
            when (event) {
                is PlayCommitEvent.RecordPlay -> playHistoryDao.recordPlay(
                    stableKey = event.stableKey,
                    playedAtMs = event.playedAtMs,
                    deltaPlayedMs = event.deltaPlayedMs,
                )
                is PlayCommitEvent.AddListeningTime -> playHistoryDao.addListeningTime(
                    stableKey = event.stableKey,
                    deltaPlayedMs = event.deltaPlayedMs,
                )
            }
        }
    }

    suspend fun clearHistory(): Int = withContext(ioDispatcher) {
        writeMutex.withLock {
            val deleted = playHistoryDao.clearAll()
            val nowElapsed = SystemClock.elapsedRealtime()
            _liveSession.update { current ->
                if (current.isPlaying) {
                    LiveListeningSession(
                        isPlaying = true,
                        uncommittedBaseMs = 0L,
                        startedAtElapsedMs = nowElapsed,
                    )
                } else {
                    LiveListeningSession()
                }
            }
            deleted
        }
    }
}
