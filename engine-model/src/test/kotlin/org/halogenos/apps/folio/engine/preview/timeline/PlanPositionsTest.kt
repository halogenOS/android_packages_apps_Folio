// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlanPositionsTest {
    private val kept = keep(span(0, 300), span(500, 800))

    @Test
    fun `source positions reach every frame and end past the start of the last`() {
        val positions = PlanPositions.Source(kept)
        assertEquals(10, positions.frames.count)
        assertEquals(SourceTime(200), positions.snap(SourceTime(150)))
        assertEquals(SourceTime(950), positions.endPosition(SourceTime(950)))
        assertNull(positions.endPosition(SourceTime(900)))
    }

    @Test
    fun `result positions reach only kept frames`() {
        val positions = PlanPositions.Result(kept)
        assertEquals(6, positions.frames.count)
        assertEquals(SourceTime(500), positions.sourceOf(ResultTime(300)))
        assertEquals(SourceTime(200), positions.frames.at(positions.sourceOf(ResultTime(250))).time)
        assertEquals(ResultTime(300), positions.positionOf(SourceTime(500)))
        assertEquals(ResultTime(300), positions.snap(ResultTime(250)))
    }

    @Test
    fun `a removed source time takes the nearest result time`() {
        val positions = PlanPositions.Result(kept)
        assertEquals(ResultTime(300), positions.positionOf(SourceTime(400)))
        assertEquals(ResultTime(600), positions.positionOf(SourceTime(900)))
    }

    @Test
    fun `the result ends after the start of its last kept frame`() {
        val positions = PlanPositions.Result(kept)
        assertNull(positions.endPosition(ResultTime(500)))
        assertEquals(ResultTime(550), positions.endPosition(ResultTime(550)))
    }

    @Test
    fun `positions follow a new cut of the same source and stay for the same one`() {
        val positions = PlanPositions.Result(kept)
        assertSame(positions, positions.following(kept.timeline, cap = null))
        val following = positions.following(ResultTimeline.of(cut(span(0, 1_000))), cap = null)
        assertEquals(10, following.frames.count)
        assertSame(kept.source, following.kept.source)
    }
}
