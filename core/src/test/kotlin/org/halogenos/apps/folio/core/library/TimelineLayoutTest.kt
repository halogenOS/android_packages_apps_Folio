// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineLayoutTest {
    private val newest = LocalDate.of(2026, 10, 5)

    @Test
    fun `wide rows restart at each date and include an unpaired last tile`() {
        val layout = TimelineLayout(
            (1..5).map { TimelineSection(newest.minusDays(it.toLong()), it) },
            GridDensity.LARGE,
        )
        assertEquals(listOf(0, 2, 5, 9, 14), layout.sectionStarts)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 9, 10, 11, 13, 14, 15, 16, 18), layout.rows.map { it.itemIndex })
        assertEquals(TimelineRowKind.WIDE, layout.kindAt(4))
        assertEquals(TimelineRowKind.SQUARE, layout.kindAt(8))
        assertEquals(TimelineRowKind.WIDE, layout.kindAt(13))
        assertEquals(20, layout.itemCount)
    }

    @Test
    fun `square layouts count rows without taking headers for media`() {
        val sections = listOf(TimelineSection(newest, 5), TimelineSection(newest.minusDays(1), 4))
        for (density in listOf(GridDensity.SMALL, GridDensity.MEDIUM)) {
            val layout = TimelineLayout(sections, density)
            assertEquals(listOf(0, 6), layout.sectionStarts)
            assertEquals(11, layout.itemCount)
            assertTrue(layout.rows.none { it.kind == TimelineRowKind.WIDE })
            assertEquals(newest.minusDays(1), layout.rows[layout.rowForItem(10)].date)
        }
    }

    @Test
    fun `cell heights round column remainders up and wide rows to the nearest pixel`() {
        fun heights(density: GridDensity) =
            TimelineLayout(emptyList(), density).cellHeights(107, sidePadding = 2, gap = 3)
        assertEquals(CellHeights(33, 62), heights(GridDensity.MEDIUM))
        assertEquals(CellHeights(24, 62), heights(GridDensity.SMALL))
        assertEquals(CellHeights(50, 62), heights(GridDensity.LARGE))
    }

    @Test
    fun `mixed rows map to offsets without accumulating rounding error`() {
        val layout = TimelineLayout(listOf(TimelineSection(newest, 4)), GridDensity.LARGE)
        val extent = TimelineExtent(layout, listOf(93, 624, 512, 624), gap = 3, bottomPadding = 16)
        assertEquals(1878L, extent.height)
        assertEquals(1378L, extent.scrollRange(500))
        assertEquals(TimelineScrollTarget(2, 97), extent.at(820))
        assertEquals(820L, extent.position(3, 97))
        assertEquals(0L, extent.positionAtFraction(0f, 500))
        assertEquals(1378L, extent.positionAtFraction(1f, 500))
        assertNull(extent.positionAtFraction(Float.NaN, 500))
        assertNull(extent.positionAtFraction(Float.POSITIVE_INFINITY, 500))
    }

    @Test
    fun `an empty timeline has no scroll range`() {
        val extent = TimelineExtent(TimelineLayout(emptyList(), GridDensity.MEDIUM), emptyList(), 3, 16)
        assertEquals(0L, extent.scrollRange(800))
        assertEquals(0L, extent.position(0, 0))
        assertEquals(TimelineScrollTarget(0, 0), extent.at(300))
    }
}
