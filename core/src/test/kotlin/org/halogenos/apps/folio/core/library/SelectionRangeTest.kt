// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionRangeTest {
    private val keys = listOf("a", "b", "c", "d", "e", "f")

    @Test
    fun `extending and retracting keeps the selection outside the range`() {
        val range = SelectionRange(keys, setOf("e"), anchor = 1)
        assertEquals(setOf("b", "c", "d", "e"), range.extendTo(4))
        assertEquals(setOf("b", "c", "e"), range.extendTo(2))
        assertEquals(setOf("a", "b", "e"), range.extendTo(0))
    }

    @Test
    fun `starting on a selected item deselects and retracting restores the baseline`() {
        val range = SelectionRange(keys, setOf("a", "b", "c", "e"), anchor = 1)
        assertEquals(setOf("a", "e"), range.extendTo(3))
        assertEquals(setOf("a", "c", "e"), range.extendTo(1))
        assertEquals(setOf("c", "e"), range.extendTo(0))
    }

    @Test
    fun `scrolling speeds up toward either edge and stops in the middle`() {
        val scroll = EdgeScroll(viewportHeight = 800f, edgeZone = 72f, maximumSpeed = 1_200f)
        assertEquals(0f, scroll.speedAt(400f))
        assertTrue(scroll.speedAt(36f) < scroll.speedAt(60f))
        assertTrue(scroll.speedAt(4f) < scroll.speedAt(36f))
        assertEquals(-scroll.speedAt(4f), scroll.speedAt(796f))
        assertEquals(-1_200f, scroll.speedAt(-20f))
        assertEquals(1_200f, scroll.speedAt(820f))
    }

    @Test
    fun `small viewports scroll from either half`() {
        assertEquals(0f, EdgeScroll(100f, 72f, 1_200f).speedAt(50f))
        assertEquals(-1_200f, EdgeScroll(100f, 72f, 1_200f).speedAt(0f))
    }

    @Test
    fun `an edge scroll refuses invalid zones and positions`() {
        for (value in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { EdgeScroll(value, 72f, 1_200f) }
            assertThrows(IllegalArgumentException::class.java) { EdgeScroll(800f, value, 1_200f) }
            assertThrows(IllegalArgumentException::class.java) { EdgeScroll(800f, 72f, value) }
        }
        for (value in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { EdgeScroll(800f, 72f, 1_200f).speedAt(value) }
        }
    }
}
