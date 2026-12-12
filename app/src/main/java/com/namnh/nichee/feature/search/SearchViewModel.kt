package com.namnh.nichee.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.domain.FolderAlbumGrouper
import com.namnh.nichee.domain.LibrarySearchEngine
import com.namnh.nichee.domain.LibrarySearchResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

class SearchViewModel(
    private val libraryRepository: LibraryRepository,
    private val looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _uiState = MutableStateFlow(LibrarySearchResult())
    val uiState: StateFlow<LibrarySearchResult> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                _query,
                libraryRepository.rootFolderFlow,
                libraryRepository.libraryTracksFlow,
            ) { q, rootFolder, tracks ->
                LibrarySearchEngine.search(
                    query = q,
                    rootFolder = rootFolder,
                    tracks = tracks,
                    looseTracksLabel = looseTracksLabel,
                )
            }
                .flowOn(defaultDispatcher)
                .collect { result ->
                    _uiState.value = result
                }
        }
    }

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    fun clearQuery() {
        _query.value = ""
    }
}
