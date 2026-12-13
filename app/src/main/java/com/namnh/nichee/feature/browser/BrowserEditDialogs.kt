package com.namnh.nichee.feature.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.Track

@Composable
fun FolderActionsDialog(
    folder: FolderNode,
    onRenameClick: () -> Unit,
    onExcludeClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = folder.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ActionMenuRow(
                    icon = Icons.Rounded.Edit,
                    label = stringResource(R.string.folder_action_rename),
                    onClick = onRenameClick,
                )
                ActionMenuRow(
                    icon = Icons.Rounded.VisibilityOff,
                    label = stringResource(R.string.folder_action_exclude),
                    onClick = onExcludeClick,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ActionMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
fun RenameFolderDialog(
    folder: FolderNode,
    hasCustomAlias: Boolean,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var nameInput by remember(folder.path) { mutableStateOf(folder.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.folder_action_rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.edit_field_folder_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.edit_local_only_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(nameInput)
                    onDismiss()
                },
                enabled = nameInput.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (hasCustomAlias) {
                    TextButton(
                        onClick = {
                            onReset()
                            onDismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.action_reset))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

@Composable
fun EditAlbumDialog(
    album: Album,
    hasOverrides: Boolean,
    onSave: (title: String, artist: String, year: Int, genre: String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstTrack = album.tracks.firstOrNull()
    var titleInput by remember(album.id) { mutableStateOf(album.title) }
    var artistInput by remember(album.id) { mutableStateOf(album.artistName) }
    var yearInput by remember(album.id) {
        mutableStateOf(if (album.year > 0) album.year.toString() else "")
    }
    var genreInput by remember(album.id) { mutableStateOf(firstTrack?.genre.orEmpty()) }

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.edit_album_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.edit_field_album)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = artistInput,
                    onValueChange = { artistInput = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.edit_field_artist)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = yearInput,
                        onValueChange = { next -> yearInput = next.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(text = stringResource(R.string.edit_field_year)) },
                        modifier = Modifier.weight(0.42f),
                    )
                    OutlinedTextField(
                        value = genreInput,
                        onValueChange = { genreInput = it },
                        singleLine = true,
                        label = { Text(text = stringResource(R.string.edit_field_genre)) },
                        modifier = Modifier.weight(0.58f),
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.edit_local_only_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        titleInput,
                        artistInput,
                        yearInput.toIntOrNull() ?: 0,
                        genreInput,
                    )
                    onDismiss()
                },
                enabled = titleInput.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (hasOverrides) {
                    TextButton(
                        onClick = {
                            onReset()
                            onDismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.action_reset))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

@Composable
fun EditTrackDialog(
    track: Track,
    hasOverride: Boolean,
    onSave: (title: String, artist: String, album: String, year: Int, genre: String, trackNumber: Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var titleInput by remember(track.id) { mutableStateOf(track.title) }
    var artistInput by remember(track.id) { mutableStateOf(track.effectiveArtist) }
    var albumInput by remember(track.id) { mutableStateOf(track.album) }
    var yearInput by remember(track.id) {
        mutableStateOf(if (track.year > 0) track.year.toString() else "")
    }
    var trackNumInput by remember(track.id) {
        mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "")
    }
    var genreInput by remember(track.id) { mutableStateOf(track.genre) }

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.edit_track_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.edit_field_title)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = artistInput,
                    onValueChange = { artistInput = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.edit_field_artist)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = albumInput,
                    onValueChange = { albumInput = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.edit_field_album)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = yearInput,
                        onValueChange = { next -> yearInput = next.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(text = stringResource(R.string.edit_field_year)) },
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = trackNumInput,
                        onValueChange = { next -> trackNumInput = next.filter { it.isDigit() }.take(3) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(text = stringResource(R.string.edit_field_track_number)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = genreInput,
                    onValueChange = { genreInput = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.edit_field_genre)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.edit_local_only_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        titleInput,
                        artistInput,
                        albumInput,
                        yearInput.toIntOrNull() ?: 0,
                        genreInput,
                        trackNumInput.toIntOrNull() ?: 0,
                    )
                    onDismiss()
                },
                enabled = titleInput.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (hasOverride) {
                    TextButton(
                        onClick = {
                            onReset()
                            onDismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.action_reset))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        },
    )
}
