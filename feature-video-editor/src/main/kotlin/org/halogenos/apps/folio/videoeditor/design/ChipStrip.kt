// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

private val DividerWidth = 1.dp

@Composable
internal fun <T> ChipStrip(
    chips: List<T>,
    modifier: Modifier = Modifier,
    selected: T? = null,
    chip: @Composable (T) -> Unit,
) {
    val state = rememberLazyListState()
    val fade = with(LocalDensity.current) { EditorSpacing.StripFade.roundToPx() }
    val selectedIndex = chips.indexOf(selected)
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) state.reveal(selectedIndex, fade)
    }
    LazyRow(
        modifier = modifier.fillMaxWidth().fadingEdges(state, FadeAxis.HORIZONTAL, EditorSpacing.StripFade),
        state = state,
        contentPadding = PaddingValues(horizontal = EditorSpacing.Margin),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(chips) { chip(it) }
    }
}

@Composable
internal fun StripDivider() {
    Box(Modifier.height(EditorSpacing.IconSize).width(DividerWidth).background(EditorColors.hairline))
}

internal fun revealDelta(offset: Int, size: Int, start: Int, end: Int): Int = when {
    offset < start -> offset - start
    offset + size > end -> offset + size - end
    else -> 0
}

private suspend fun LazyListState.reveal(index: Int, fade: Int) {
    val info = snapshotFlow { layoutInfo }.first { it.viewportSize != IntSize.Zero }
    val start = info.viewportStartOffset + maxOf(info.beforeContentPadding, fade)
    val end = info.viewportEndOffset - maxOf(info.afterContentPadding, fade)
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        ?: return animateScrollToItem(index, -start)
    val delta = revealDelta(item.offset, item.size, start, end)
    if (delta != 0) animateScrollBy(delta.toFloat())
}
