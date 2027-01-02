package com.namnh.nichee.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.domain.FolderAlbumGrouper
import com.namnh.nichee.domain.LibrarySearchEngine
import com.namnh.nichee.domain.LibrarySearchResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val libraryRepository: LibraryRepository,
    initialLooseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val looseTracksLabelFlow = MutableStateFlow(initialLooseTracksLabel)

    private val _uiState = MutableStateFlow(LibrarySearchResult())
    val uiState: StateFlow<LibrarySearchResult> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val searchIndexFlow = combine(
                libraryRepository.rootFolderFlow,
                libraryRepository.libraryTracksFlow,
                libraryRepository.overriddenTrackIdsFlow,
                looseTracksLabelFlow,
            ) { rootFolder, tracks, overriddenIds, looseLabel ->
                LibrarySearchEngine.buildIndex(
                    rootFolder = rootFolder,
                    tracks = tracks,
                    looseTracksLabel = looseLabel,
                    overriddenTrackIds = overriddenIds,
                )
            }

            val debouncedQuery = _query
                .debounce { q -> if (q.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
                .distinctUntilChanged()

            // Defer building the 20k-track search index until the user actually types a query
            // so cold start and normal Library browsing allocate zero search index memory.
            debouncedQuery
                .map { it.isNotBlank() }
                .distinctUntilChanged()
                .flatMapLatest { hasQuery ->
                    if (!hasQuery) {
                        flowOf(LibrarySearchResult())
                    } else {
                        combine(debouncedQuery, searchIndexFlow) { q, index -> q to index }
                            .mapLatest { (q, index) -> LibrarySearchEngine.searchIndex(query = q, index = index) }
                    }
                }
                .flowOn(defaultDispatcher)
                .collect { result ->
                    _uiState.value = result
                }
        }
    }

    fun updateLooseTracksLabel(label: String) {
        if (looseTracksLabelFlow.value != label) {
            looseTracksLabelFlow.value = label
        }
    }

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    fun clearQuery() {
        _query.value = ""
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 120L
    }
}
