// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import java.time.LocalDate
import java.time.ZoneId
import org.halogenos.apps.folio.core.media.MediaItem

data class TimelineDay(val date: LocalDate?, val items: List<MediaItem>) {
    init {
        require(items.isNotEmpty()) { "A timeline day needs an item" }
    }

    val section: TimelineSection get() = TimelineSection(date, items.size)
}

fun timelineSections(items: List<MediaItem>, zone: ZoneId): List<TimelineDay> =
    items.groupBy { it.captureTime?.atZone(zone)?.toLocalDate() }
        .map { (date, members) -> TimelineDay(date, members) }
        .sortedWith(compareByDescending(nullsFirst<LocalDate>()) { it.date })
