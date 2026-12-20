package com.namnh.nichee.data.library

import com.namnh.nichee.data.db.PlayHistoryDao
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.domain.ListeningStatsAssembler
import com.namnh.nichee.domain.ListeningStatsSummary
import com.namnh.nichee.domain.PlayCommitEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext

/**
 * Offline repository for listening history and playback stats backed by Room `play_history`.
 */
class PlayHistoryRepository(
    private val playHistoryDao: PlayHistoryDao,
    repoScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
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

    suspend fun applyCommitEvent(event: PlayCommitEvent) = withContext(ioDispatcher) {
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

    suspend fun clearHistory(): Int = withContext(ioDispatcher) {
        playHistoryDao.clearAll()
    }
}
