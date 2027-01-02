package com.namnh.nichee.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namnh.nichee.R
import com.namnh.nichee.domain.AlphabetIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

const val ALPHABET_FAST_SCROLLER_TAG = "alphabet_fast_scroller"

/**
 * High-refresh-rate (120fps) A-Z fast scroller rail for long Library lists (`All tracks`,
 * `Albums`, `Artists`).
 *
 * Adapts the rendered label count dynamically to the actual viewport height so landscape phones
 * and split-screen viewports never clip or vertically crush letters, while pointer scrubbing
 * still addresses every single section smoothly with a graphicsLayer-positioned bubble.
 */
@Composable
fun AlphabetFastScroller(index: AlphabetIndex, listState: LazyListState, modifier: Modifier = Modifier) {
    val sections = index.sections
    if (sections.size < 2) return

    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val hapticEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val latestSections by rememberUpdatedState(sections)
    val latestListState by rememberUpdatedState(listState)

    val visibleLetter by remember(index, listState) {
        derivedStateOf { index.letterForRow(listState.firstVisibleItemIndex) }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragSectionIndex by remember { mutableIntStateOf(0) }
    var dragYFraction by remember { mutableFloatStateOf(0f) }

    val highlightedIndex = if (isDragging) {
        dragSectionIndex.coerceIn(0, sections.lastIndex)
    } else {
        sections.indexOfFirst { it.letter == visibleLetter }.coerceAtLeast(0)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 6.dp)
            .testTag(ALPHABET_FAST_SCROLLER_TAG),
        contentAlignment = Alignment.CenterEnd,
    ) {
        val availableHeightDp = (maxHeight.value - 8f).coerceAtLeast(0f)
        if (availableHeightDp < 96f) return@BoxWithConstraints

        val density = LocalDensity.current
        val isCompactHeight = maxHeight < 340.dp
        val bubbleSizeDp = if (isCompactHeight) 44.dp else 54.dp
        val railHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val bubbleSizePx = with(density) { bubbleSizeDp.toPx() }
        val slotHeightDp = if (isCompactHeight) 14.5f else 13.5f
        val maxVisibleSlots = (availableHeightDp / slotHeightDp).toInt().coerceAtLeast(3)

        // Subsample rendered labels cleanly so the rail never overflows or overlaps in landscape.
        val displayedSectionIndices = remember(sections.size, maxVisibleSlots) {
            selectDisplayedIndices(totalCount = sections.size, maxSlots = maxVisibleSlots)
        }
        val activeDisplaySlot = remember(displayedSectionIndices, highlightedIndex) {
            displayedSectionIndices.minByOrNull { abs(it - highlightedIndex) } ?: 0
        }

        // Floating letter indicator positioned strictly in graphicsLayer (0 layout passes during drag)
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(tween(100, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(160, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 34.dp)
                .graphicsLayer {
                    val maxTravel = (railHeightPx - bubbleSizePx).coerceAtLeast(0f)
                    translationY = (dragYFraction * railHeightPx - bubbleSizePx * 0.5f)
                        .coerceIn(0f, maxTravel)
                },
        ) {
            val letter = sections.getOrNull(dragSectionIndex)?.letter ?: '#'
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier.size(bubbleSizeDp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = letter.toString(),
                        style = if (isCompactHeight) {
                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                        },
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }

        // Right-edge touch rail (pointer maps smoothly across ALL sections even when labels are subsampled)
        val scrollerDescription = stringResource(R.string.cd_alphabet_fast_scroller)
        val activeLetterLabel = sections.getOrNull(highlightedIndex)?.letter?.toString().orEmpty()
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(26.dp)
                .semantics {
                    contentDescription = scrollerDescription
                    if (activeLetterLabel.isNotEmpty()) {
                        stateDescription = activeLetterLabel
                    }
                }
                .pointerInput(sections.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val count = latestSections.size
                        if (count <= 0) return@awaitEachGesture
                        val height = size.height.toFloat().coerceAtLeast(1f)

                        fun jumpToY(yPx: Float, forceHaptic: Boolean) {
                            val frac = (yPx / height).coerceIn(0f, 1f)
                            val idx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
                            val changed = !isDragging || idx != dragSectionIndex
                            dragYFraction = frac
                            dragSectionIndex = idx
                            if (changed) {
                                if (forceHaptic || isDragging) {
                                    performNicheeHapticTick(view, hapticEnabled)
                                }
                                val targetRow = latestSections[idx].rowIndex
                                scope.launch {
                                    latestListState.scrollToItem(targetRow)
                                }
                            }
                        }

                        isDragging = true
                        down.consume()
                        jumpToY(down.position.y, forceHaptic = true)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUp() || !change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            jumpToY(change.position.y, forceHaptic = false)
                        }
                        isDragging = false
                    }
                },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(20.dp)
                    .padding(end = 2.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (isDragging) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.34f)
                        },
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                displayedSectionIndices.forEach { sectionIndex ->
                    val isSelected = sectionIndex == activeDisplaySlot
                    val labelChar = if (isSelected) {
                        sections[highlightedIndex].letter
                    } else {
                        sections[sectionIndex].letter
                    }
                    Text(
                        text = labelChar.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isSelected) 10.sp else 8.5.sp,
                            lineHeight = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDragging) 0.92f else 0.65f)
                        },
                    )
                }
            }
        }
    }
}

internal fun selectDisplayedIndices(totalCount: Int, maxSlots: Int): List<Int> {
    if (totalCount <= 0) return emptyList()
    if (totalCount <= maxSlots) return (0 until totalCount).toList()
    val slots = maxSlots.coerceAtLeast(2)
    return buildList(slots) {
        for (i in 0 until slots) {
            val idx = ((i.toFloat() / (slots - 1).toFloat()) * (totalCount - 1)).roundToInt()
                .coerceIn(0, totalCount - 1)
            if (isEmpty() || last() != idx) {
                add(idx)
            }
        }
    }
}
