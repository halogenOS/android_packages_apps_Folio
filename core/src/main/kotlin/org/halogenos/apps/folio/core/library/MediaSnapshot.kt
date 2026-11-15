// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import java.time.Instant
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaRow

val mediaOrder: Comparator<MediaItem> =
    compareBy<MediaItem, Instant?>(nullsLast(reverseOrder())) { it.captureTime }.thenBy { it.key.row.id }

class MediaSnapshot private constructor(val items: List<MediaItem>, private val byRow: Map<MediaRow, MediaItem>) {
    operator fun get(key: MediaKey): MediaItem? = byRow[key.row]

    operator fun contains(key: MediaKey): Boolean = key.row in byRow

    fun updated(changed: Collection<MediaItem>, removed: Set<MediaRow>): MediaSnapshot {
        val incoming = changed.associateBy { it.key.row }
        val replaced = removed + incoming.keys
        val kept = items.filter { it.key.row !in replaced }
        return MediaSnapshot(merged(kept, incoming.values.sortedWith(mediaOrder)), byRow - replaced + incoming)
    }

    companion object {
        val EMPTY = MediaSnapshot(emptyList(), emptyMap())

        fun of(items: Collection<MediaItem>): MediaSnapshot {
            val byRow = items.associateBy { it.key.row }
            return MediaSnapshot(byRow.values.sortedWith(mediaOrder), byRow)
        }

        private fun merged(first: List<MediaItem>, second: List<MediaItem>): List<MediaItem> {
            val result = ArrayList<MediaItem>(first.size + second.size)
            var left = 0
            var right = 0
            while (left < first.size || right < second.size) {
                val takeLeft = right == second.size ||
                    (left < first.size && mediaOrder.compare(first[left], second[right]) <= 0)
                result += if (takeLeft) first[left++] else second[right++]
            }
            return result
        }
    }
}
