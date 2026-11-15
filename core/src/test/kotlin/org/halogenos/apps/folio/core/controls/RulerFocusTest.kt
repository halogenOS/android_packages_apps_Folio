// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.controls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulerFocusTest {
    @Test
    fun aNewFocusGrowsWhileTheOldOneDecaysWithoutJumping() {
        val focus = RulerFocus(10)
        focus.select(11, 0, 1f)
        assertEquals(1f, focus.amount(10, 0), 0f)
        assertEquals(0f, focus.amount(11, 0), 0f)
        assertTrue(focus.amount(10, 35_000_000) in 0.1f..0.99f)
        assertTrue(focus.amount(11, 35_000_000) in 0.1f..0.99f)
        val retained = focus.amount(11, 35_000_000)
        focus.select(12, 35_000_000, 1f)
        assertEquals(retained, focus.amount(11, 35_000_000), 0f)
        assertTrue(focus.animating(100_000_000))
        assertFalse(focus.animating(300_000_000))
        assertEquals(1f, focus.amount(12, 300_000_000), 0f)
        assertEquals(0f, focus.amount(11, 300_000_000), 0f)
    }

    @Test
    fun aFastSweepLeavesAnOrderedTrailInBothDirections() {
        for (direction in listOf(-1, 1)) {
            val focus = RulerFocus(20)
            focus.dragTo(20, 20 + 8 * direction)
            focus.select(20 + 8 * direction, 100_000_000, 1f)
            val heights = (0..7).map { focus.amount(20 + it * direction, 120_000_000) }
            assertTrue(heights.zipWithNext().all { (older, newer) -> older < newer })
            assertFalse(focus.animating(400_000_000))
        }
    }

    @Test
    fun reducedMotionClearsTheTrailAndKeepsTheSelectionEmphasized() {
        val focus = RulerFocus(10)
        focus.dragTo(10, 16)
        focus.select(16, 0, 1f)
        focus.select(17, 10_000_000, 0f)
        assertFalse(focus.animating(10_000_000))
        assertEquals(1f, focus.amount(17, 10_000_000), 0f)
        assertEquals(0f, focus.amount(16, 10_000_000), 0f)
    }

    @Test
    fun aReversedDragKeepsItsTrailWhenTheSelectionEndsWhereItStarted() {
        val focus = RulerFocus(10)
        focus.dragTo(10, 16)
        focus.dragTo(16, 10)
        focus.select(10, 100_000_000, 1f)
        assertTrue(focus.animating(100_000_000))
        assertEquals(1f, focus.amount(10, 100_000_000), 0f)
        assertTrue((11..16).all { focus.amount(it, 100_000_000) > 0f })
        assertFalse(focus.animating(400_000_000))
    }
}
