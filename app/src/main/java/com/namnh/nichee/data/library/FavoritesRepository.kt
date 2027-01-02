package com.namnh.nichee.data.library

import com.namnh.nichee.data.db.FavoriteDao
import com.namnh.nichee.data.db.FavoriteTrackEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Offline repository for favorited tracks backed by Room `favorite_tracks`.
 * Serializes mutations through a [Mutex] so rapid double-taps on the heart button never race.
 */
class FavoritesRepository(
    private val favoriteDao: FavoriteDao,
    repoScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val writeMutex = Mutex()

    val entriesFlow: Flow<List<FavoriteTrackEntity>> =
        favoriteDao.observeAll()
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    val favoriteKeysFlow: Flow<Set<String>> =
        entriesFlow
            .map { entries -> entries.mapTo(LinkedHashSet(entries.size)) { it.stableKey } as Set<String> }
            .distinctUntilChanged()
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    /**
     * Toggles favorite state for [stableKey] and returns the new state (`true` = favorited).
     */
    suspend fun toggleFavorite(stableKey: String): Boolean {
        val cleanKey = stableKey.trim()
        if (cleanKey.isEmpty()) return false
        return withContext(ioDispatcher) {
            writeMutex.withLock {
                if (favoriteDao.isFavorite(cleanKey)) {
                    favoriteDao.deleteByStableKey(cleanKey)
                    false
                } else {
                    favoriteDao.upsert(FavoriteTrackEntity(stableKey = cleanKey, addedAtMs = clockMs()))
                    true
                }
            }
        }
    }

    suspend fun setFavorite(stableKey: String, favorite: Boolean) {
        val cleanKey = stableKey.trim()
        if (cleanKey.isEmpty()) return
        withContext(ioDispatcher) {
            writeMutex.withLock {
                if (favorite) {
                    if (!favoriteDao.isFavorite(cleanKey)) {
                        favoriteDao.upsert(FavoriteTrackEntity(stableKey = cleanKey, addedAtMs = clockMs()))
                    }
                } else {
                    favoriteDao.deleteByStableKey(cleanKey)
                }
            }
        }
    }

    suspend fun clearAll(): Int = withContext(ioDispatcher) {
        writeMutex.withLock {
            favoriteDao.clearAll()
        }
    }
}
