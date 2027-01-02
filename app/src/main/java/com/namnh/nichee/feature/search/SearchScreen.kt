package com.namnh.nichee.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.AlbumRow
import com.namnh.nichee.core.ui.EmptyStateMessage
import com.namnh.nichee.core.ui.TrackRow
import com.namnh.nichee.core.ui.nicheeAmbientBackdrop
import com.namnh.nichee.domain.LibrarySearchResult

@Composable
fun SearchScreen(
    query: String,
    result: LibrarySearchResult,
    activeTrackId: Long?,
    isPlaying: Boolean = false,
    favoriteStableKeys: Set<String> = emptySet(),
    isCompactHeight: Boolean = false,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .nicheeAmbientBackdrop()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = onClearQuery) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.search_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isCompactHeight) 12.dp else 16.dp,
                        vertical = if (isCompactHeight) 6.dp else 12.dp,
                    ),
            )

            when {
                query.isBlank() -> EmptyStateMessage(text = stringResource(R.string.search_empty_prompt))

                result.query == query && result.albums.isEmpty() && result.tracks.isEmpty() -> EmptyStateMessage(
                    text = stringResource(R.string.search_no_results, query.trim()),
                )

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        if (result.albums.isNotEmpty()) {
                            item(key = "header_albums", contentType = "header") {
                                SectionTitle(text = stringResource(R.string.search_section_albums, result.albums.size))
                            }
                            items(
                                items = result.albums,
                                key = { "salb:${it.id}" },
                                contentType = { "album" },
                            ) { album ->
                                AlbumRow(album = album, onClick = { onOpenAlbum(album) })
                            }
                        }

                        if (result.tracks.isNotEmpty()) {
                            item(key = "header_tracks", contentType = "header") {
                                SectionTitle(text = stringResource(R.string.search_section_tracks, result.tracks.size))
                            }
                            itemsIndexed(
                                items = result.tracks,
                                key = { _, track -> "strk:${track.id}" },
                                contentType = { _, _ -> "track" },
                            ) { index, track ->
                                val isCurrent = track.id == activeTrackId
                                TrackRow(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && isPlaying,
                                    isFavorite = track.stableKey in favoriteStableKeys,
                                    onClick = { onPlayTracks(result.tracks, index) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
