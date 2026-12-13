package com.namnh.nichee.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.domain.LyricsParser
import com.namnh.nichee.domain.LyricsSyncTier
import kotlinx.coroutines.launch

@Composable
fun LyricsPanel(
    track: Track,
    document: LyricsDocument?,
    isLoading: Boolean,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    onRefresh: () -> Unit,
    onManualSearch: suspend (String) -> List<LyricsCandidate>,
    onSelectCandidate: (LyricsCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showManualDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val activeLineIndex = remember(document, positionMs) {
        document?.findActiveLineIndex(positionMs) ?: -1
    }

    LaunchedEffect(activeLineIndex, document) {
        if (document != null && document.tier != LyricsSyncTier.PLAIN && activeLineIndex >= 0) {
            val target = (activeLineIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // Top bar: tier badge + source + manual search + refresh
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val tierLabel = when (document?.tier) {
                    LyricsSyncTier.WORD_SYNCED -> stringResource(R.string.lyrics_tier_word)
                    LyricsSyncTier.LINE_SYNCED -> stringResource(R.string.lyrics_tier_line)
                    LyricsSyncTier.PLAIN -> stringResource(R.string.lyrics_tier_plain)
                    null -> stringResource(R.string.lyrics_title)
                }
                val badgeText = if (document != null) "$tierLabel · ${document.source}" else tierLabel
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showManualDialog = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.lyrics_manual_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.lyrics_reload),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.lyrics_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                document == null || document.lines.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.lyrics_not_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            TextButton(onClick = { showManualDialog = true }) {
                                Text(text = stringResource(R.string.lyrics_manual_search))
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 24.dp, horizontal = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(
                            items = document.lines,
                            key = { idx, line -> "${idx}_${line.startMs}" },
                        ) { index, line ->
                            val isActive = document.tier != LyricsSyncTier.PLAIN && index == activeLineIndex
                            val isPast = document.tier != LyricsSyncTier.PLAIN && activeLineIndex > index
                            val primaryColor = MaterialTheme.colorScheme.primary
                            val onBg = MaterialTheme.colorScheme.onBackground
                            val dimmed = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (isPast) 0.45f else 0.62f,
                            )

                            val rowModifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (document.tier != LyricsSyncTier.PLAIN) {
                                        Modifier.clickable { onSeekTo(line.startMs) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)

                            if (isActive && document.tier == LyricsSyncTier.WORD_SYNCED && line.words.isNotEmpty()) {
                                val activeWordIdx = document.findActiveWordIndex(index, positionMs)
                                val annotated = buildAnnotatedString {
                                    line.words.forEachIndexed { wIdx, word ->
                                        val wordColor = when {
                                            wIdx < activeWordIdx -> primaryColor.copy(alpha = 0.85f)
                                            wIdx == activeWordIdx -> primaryColor
                                            else -> onBg.copy(alpha = 0.42f)
                                        }
                                        val weight = if (wIdx == activeWordIdx) FontWeight.ExtraBold else FontWeight.SemiBold
                                        withStyle(SpanStyle(color = wordColor, fontWeight = weight)) {
                                            append(word.text)
                                        }
                                    }
                                }
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 28.sp),
                                    textAlign = TextAlign.Center,
                                    modifier = rowModifier,
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    style = if (isActive) {
                                        MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 20.sp,
                                            lineHeight = 28.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    } else if (document.tier == LyricsSyncTier.PLAIN) {
                                        MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 24.sp)
                                    } else {
                                        MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 23.sp)
                                    },
                                    color = when {
                                        isActive -> primaryColor
                                        document.tier == LyricsSyncTier.PLAIN -> onBg.copy(alpha = 0.9f)
                                        else -> dimmed
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = rowModifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        ManualLyricsSearchDialog(
            initialQuery = listOf(
                track.effectiveArtist.ifBlank { track.artist },
                LyricsParser.cleanTrackTitleForSearch(track.title),
            ).filter { it.isNotBlank() }.joinToString(" "),
            onDismiss = { showManualDialog = false },
            onSearch = onManualSearch,
            onPick = { candidate ->
                onSelectCandidate(candidate)
                showManualDialog = false
            },
        )
    }
}

@Composable
private fun ManualLyricsSearchDialog(
    initialQuery: String,
    onDismiss: () -> Unit,
    onSearch: suspend (String) -> List<LyricsCandidate>,
    onPick: (LyricsCandidate) -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<LyricsCandidate>>(emptyList()) }
    var hasSearched by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            searching = true
            results = onSearch(q)
            hasSearched = true
            searching = false
        }
    }

    LaunchedEffect(Unit) {
        if (initialQuery.isNotBlank()) runSearch()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.lyrics_manual_search)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(text = stringResource(R.string.lyrics_search_hint)) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = ::runSearch) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.action_search),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                when {
                    searching -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    hasSearched && results.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.lyrics_not_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                        ) {
                            items(results, key = { it.id }) { item ->
                                val tierTag = when (item.tier) {
                                    LyricsSyncTier.WORD_SYNCED -> stringResource(R.string.lyrics_tier_word)
                                    LyricsSyncTier.LINE_SYNCED -> stringResource(R.string.lyrics_tier_line)
                                    LyricsSyncTier.PLAIN -> stringResource(R.string.lyrics_tier_plain)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPick(item) }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOf(item.artist, item.album)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" — ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    val durStr = if (item.durationSec > 0) {
                                        " · ${AudioTextFormatter.formatDuration(item.durationSec * 1000L)}"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "$tierTag · ${item.source}$durStr",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}
