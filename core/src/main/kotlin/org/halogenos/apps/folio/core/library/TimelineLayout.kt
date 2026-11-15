// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class GridDensity(val columns: Int, val wideTiles: Boolean) {
    SMALL(columns = 4, wideTiles = false),
    MEDIUM(columns = 3, wideTiles = false),
    LARGE(columns = 2, wideTiles = true),
}

data class TimelineSection(val date: LocalDate?, val count: Int) {
    init {
        require(count > 0) { "A timeline section needs an item" }
    }
}

enum class TimelineRowKind(val aspectRatio: Float) {
    HEADER(1f),
    SQUARE(1f),
    WIDE(1.65f),
}

data class TimelineRow(val itemIndex: Int, val date: LocalDate?, val kind: TimelineRowKind)

data class TimelineScrollTarget(val itemIndex: Int, val offset: Int)

data class CellHeights(val square: Int, val wide: Int)

class TimelineLayout(sections: List<TimelineSection>, density: GridDensity) {
    val columns: Int = density.columns
    val sectionStarts: List<Int>
    val rows: List<TimelineRow>
    val itemCount: Int

    init {
        val starts = mutableListOf<Int>()
        val laidOut = mutableListOf<TimelineRow>()
        var itemIndex = 0
        for (section in sections) {
            starts += itemIndex
            laidOut += TimelineRow(itemIndex++, section.date, TimelineRowKind.HEADER)
            var mediaIndex = 0
            while (mediaIndex < section.count) {
                val wide = density.wideTiles && isWideTile(mediaIndex, section.count)
                laidOut += TimelineRow(
                    itemIndex + mediaIndex,
                    section.date,
                    if (wide) TimelineRowKind.WIDE else TimelineRowKind.SQUARE,
                )
                mediaIndex += if (wide) 1 else minOf(columns, section.count - mediaIndex)
            }
            itemIndex += section.count
        }
        sectionStarts = starts
        rows = laidOut
        itemCount = itemIndex
    }

    fun rowForItem(itemIndex: Int): Int =
        rows.binarySearch { it.itemIndex.compareTo(itemIndex) }.let { if (it >= 0) it else (-it - 2).coerceAtLeast(0) }

    fun kindAt(itemIndex: Int): TimelineRowKind = rows[rowForItem(itemIndex)].kind

    fun cellHeights(width: Int, sidePadding: Int, gap: Int): CellHeights {
        val usable = (width - 2 * sidePadding).coerceAtLeast(columns)
        val cells = (usable - (columns - 1) * gap).coerceAtLeast(columns)
        val square = (cells + columns - 1) / columns
        return CellHeights(square, (usable / TimelineRowKind.WIDE.aspectRatio).roundToInt().coerceAtLeast(1))
    }
}

class TimelineExtent(private val layout: TimelineLayout, rowHeights: List<Int>, gap: Int, bottomPadding: Int) {
    private val starts: LongArray
    val height: Long

    init {
        require(rowHeights.size == layout.rows.size) { "Every timeline row needs a height" }
        require(gap >= 0 && bottomPadding >= 0 && rowHeights.all { it > 0 }) { "Timeline spacing cannot be negative" }
        starts = rowHeights.runningFold(0L) { position, rowHeight -> position + rowHeight + gap }
            .dropLast(1)
            .toLongArray()
        height = rowHeights.sumOf(Int::toLong) + gap.toLong() * (rowHeights.size - 1).coerceAtLeast(0) + bottomPadding
    }

    fun scrollRange(viewport: Int): Long = (height - viewport).coerceAtLeast(0)

    fun position(itemIndex: Int, offset: Int): Long =
        if (starts.isEmpty()) 0L else starts[layout.rowForItem(itemIndex)] + offset

    fun at(position: Long): TimelineScrollTarget {
        if (starts.isEmpty() || position <= 0) return TimelineScrollTarget(0, 0)
        val row = starts.binarySearch(position).let { if (it >= 0) it else (-it - 2).coerceAtLeast(0) }
        return TimelineScrollTarget(layout.rows[row].itemIndex, (position - starts[row]).toInt())
    }

    fun positionAtFraction(fraction: Float, viewport: Int): Long? =
        if (fraction.isFinite()) (fraction.coerceIn(0f, 1f).toDouble() * scrollRange(viewport)).roundToLong()
        else null
}

fun isWideTile(index: Int, count: Int): Boolean = index == 0 || (index == count - 1 && count % 2 == 0)
