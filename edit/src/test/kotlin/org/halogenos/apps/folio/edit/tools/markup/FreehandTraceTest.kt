// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.markup

import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreehandTraceTest {
    @Test
    fun `a long trace stays below the stroke limit and keeps its ends`() {
        val points = (0..9_999).map { MarkupPoint(it, it) }
        val trace = FreehandTrace(points.first())
        points.drop(1).forEach { trace += it }

        assertTrue(trace.points.size <= MarkupModule.MAX_STROKE_POINTS)
        assertEquals(points.first(), trace.points.first())
        assertEquals(points.last(), trace.points.last())
    }

    @Test
    fun `the kept points are spread evenly over the trace`() {
        val points = (0..999).map { MarkupPoint(it, 0) }
        val trace = FreehandTrace(points.first())
        points.drop(1).forEach { trace += it }

        val gaps = trace.points.dropLast(1).zipWithNext { a, b -> b.x - a.x }.toSet()
        assertEquals(1, gaps.size)
    }
}
