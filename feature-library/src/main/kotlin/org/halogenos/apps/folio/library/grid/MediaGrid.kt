// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.grid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.halogenos.apps.folio.core.library.GridDensity
import org.halogenos.apps.folio.core.library.TimelineDay
import org.halogenos.apps.folio.core.library.TimelineLayout
import org.halogenos.apps.folio.core.library.TimelineRowKind
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache

internal class GridSelection(val selected: Set<MediaKey>, val selecting: Boolean, val dragEnabled: Boolean)

@Composable
internal fun MediaGrid(
    days: List<TimelineDay>,
    density: GridDensity,
    thumbnails: ThumbnailCache,
    selection: GridSelection,
    fastScroll: Boolean,
    onOpen: (MediaItem) -> Unit,
    onToggle: (MediaItem) -> Unit,
    onSelectionStart: () -> Unit,
    onSelectRange: (Set<MediaKey>) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
) {
    val locale = LocalConfiguration.current.locales[0]
    val items = remember(days) { days.flatMap(TimelineDay::items) }
    val layout = remember(days, density) { TimelineLayout(days.map(TimelineDay::section), density) }
    val unknownDate = stringResource(R.string.unknown_date)
    val headerFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val positionFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val headers = remember(days, headerFormat, unknownDate) {
        days.map { it.date?.format(headerFormat) ?: unknownDate }
    }
    val headerStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    val keys = remember(items) { items.map(MediaItem::key) }
    val byKey = remember(items) { items.associateBy(MediaItem::key) }
    val dragSelection = rememberDragSelection(
        state = state,
        keys = keys,
        selected = selection.selected,
        selecting = selection.selecting,
        enabled = selection.dragEnabled,
        horizontalPadding = with(LocalDensity.current) { TimelineSpacing.side.roundToPx() },
        onSelectionStart = onSelectionStart,
        onSelectionChange = onSelectRange,
        onLongPress = { key -> byKey[key]?.let(onToggle) },
    )
    TimelineScroller(
        layout = layout,
        state = state,
        headers = headers,
        dateLabel = { date: LocalDate? -> date?.format(positionFormat) ?: unknownDate },
        headerStyle = headerStyle,
        enabled = fastScroll && !selection.selecting,
        modifier = modifier,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(layout.columns),
            state = state,
            modifier = Modifier.fillMaxSize().dragSelection(dragSelection),
            contentPadding = PaddingValues(
                start = TimelineSpacing.side,
                end = TimelineSpacing.side,
                bottom = TimelineSpacing.bottom,
            ),
            verticalArrangement = Arrangement.spacedBy(TimelineSpacing.gap),
            horizontalArrangement = Arrangement.spacedBy(TimelineSpacing.gap),
        ) {
            days.forEachIndexed { section, day ->
                val first = layout.sectionStarts[section] + 1
                item(
                    key = "day:${day.date}",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = TimelineRowKind.HEADER,
                ) {
                    Text(
                        headers[section],
                        Modifier.fillMaxWidth().semantics { heading() }.padding(
                            start = TimelineSpacing.headerStart,
                            top = TimelineSpacing.headerTop,
                            bottom = TimelineSpacing.headerBottom,
                        ),
                        style = headerStyle,
                    )
                }
                itemsIndexed(
                    day.items,
                    key = { _, item -> item.key.row.id },
                    contentType = { _, _ -> TimelineRowKind.SQUARE },
                    span = { index, _ ->
                        GridItemSpan(if (layout.kindAt(first + index) == TimelineRowKind.WIDE) maxLineSpan else 1)
                    },
                ) { index, item ->
                    val selected = item.key in selection.selected
                    MediaTile(
                        item = item,
                        kind = layout.kindAt(first + index),
                        thumbnails = thumbnails,
                        selected = selected,
                        selecting = selection.selecting,
                        onClick = { if (selection.selecting) onToggle(item) else onOpen(item) },
                        onLongClick = { onToggle(item) },
                    )
                }
            }
        }
    }
}
