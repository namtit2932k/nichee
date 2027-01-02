package com.namnh.nichee.data.library

import com.namnh.nichee.data.db.FavoriteDao
import com.namnh.nichee.data.db.FavoriteTrackEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesRepositoryTest {

    @Test
    fun `toggleFavorite adds and removes tracks in newest-first order and ignores blank keys`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fakeDao = FakeFavoriteDao()
        var nowMs = 1_000L
        val repo = FavoritesRepository(
            favoriteDao = fakeDao,
            repoScope = backgroundScope,
            ioDispatcher = dispatcher,
            clockMs = { nowMs },
        )

        assertFalse(repo.toggleFavorite("   "))
        assertTrue(repo.toggleFavorite("music/album/01.flac"))
        nowMs = 2_000L
        assertTrue(repo.toggleFavorite("vol:1234-5678://music/album/01.flac"))

        val entriesAfterAdd = repo.entriesFlow.first { it.size == 2 }
        assertEquals(
            listOf("vol:1234-5678://music/album/01.flac", "music/album/01.flac"),
            entriesAfterAdd.map { it.stableKey },
        )
        val keysAfterAdd = repo.favoriteKeysFlow.first { it.size == 2 }
        assertTrue("music/album/01.flac" in keysAfterAdd)
        assertTrue("vol:1234-5678://music/album/01.flac" in keysAfterAdd)

        // Toggling an already-favorited track removes it cleanly
        assertFalse(repo.toggleFavorite("music/album/01.flac"))
        val keysAfterRemove = repo.favoriteKeysFlow.first { it.size == 1 }
        assertEquals(setOf("vol:1234-5678://music/album/01.flac"), keysAfterRemove)
    }

    @Test
    fun `setFavorite is idempotent and preserves original addedAtMs, clearAll empties store`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fakeDao = FakeFavoriteDao()
        var nowMs = 5_000L
        val repo = FavoritesRepository(
            favoriteDao = fakeDao,
            repoScope = backgroundScope,
            ioDispatcher = dispatcher,
            clockMs = { nowMs },
        )

        repo.setFavorite("music/a.flac", true)
        nowMs = 9_000L
        // Setting favorite=true again should keep the original timestamp
        repo.setFavorite("music/a.flac", true)

        val entries = repo.entriesFlow.first { it.size == 1 }
        assertEquals(5_000L, entries.single().addedAtMs)

        assertEquals(1, repo.clearAll())
        assertTrue(repo.favoriteKeysFlow.first { it.isEmpty() }.isEmpty())
    }

    private class FakeFavoriteDao : FavoriteDao {
        private val store = MutableStateFlow<Map<String, FavoriteTrackEntity>>(emptyMap())

        override fun observeAll(): Flow<List<FavoriteTrackEntity>> =
            store.map { map -> map.values.sortedByDescending { it.addedAtMs } }

        override suspend fun getAllOnce(): List<FavoriteTrackEntity> =
            store.value.values.sortedByDescending { it.addedAtMs }

        override suspend fun count(): Int = store.value.size

        override suspend fun isFavorite(stableKey: String): Boolean = stableKey in store.value

        override suspend fun upsert(entity: FavoriteTrackEntity) {
            store.value = store.value + (entity.stableKey to entity)
        }

        override suspend fun upsertAll(entities: List<FavoriteTrackEntity>) {
            val next = store.value.toMutableMap()
            entities.forEach { next[it.stableKey] = it }
            store.value = next
        }

        override suspend fun deleteByStableKey(stableKey: String): Int {
            if (stableKey !in store.value) return 0
            store.value = store.value - stableKey
            return 1
        }

        override suspend fun clearAll(): Int {
            val count = store.value.size
            store.value = emptyMap()
            return count
        }
    }
}
