// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.core.video.FrameStep
import org.junit.Assert.assertEquals
import org.junit.Test

class TrimEdgeTest {
    private val frames = frames(0, 1_000_000, 2_000_000, 4_000_000)
    private val end = at(5_000_000)

    @Test
    fun eachEdgeStopsOneFrameFromTheOtherEdge() {
        val whole = cuts(5_000_000)
        assertEquals(at(0)..at(4_000_000), TrimEdge.START.limits(frames, whole))
        assertEquals(at(1_000_000)..at(5_000_000), TrimEdge.END.limits(frames, whole))
    }

    @Test
    fun theStartCannotPassTheLastFrameOfTheLastKeptSection() {
        val tailRemoved = cuts(5_000_000, splitsUs = listOf(2_000_000), removed = setOf(interval(2_000_000, 5_000_000)))
        assertEquals(at(0)..at(1_000_000), TrimEdge.START.limits(frames, tailRemoved))
        assertEquals(at(1_000_000)..at(5_000_000), TrimEdge.END.limits(frames, tailRemoved))
    }

    @Test
    fun theEndCannotPassTheFirstFrameOfTheFirstKeptSection() {
        val headRemoved = cuts(5_000_000, splitsUs = listOf(2_000_000), removed = setOf(interval(0, 2_000_000)))
        assertEquals(at(0)..at(4_000_000), TrimEdge.START.limits(frames, headRemoved))
        assertEquals(at(4_000_000)..at(5_000_000), TrimEdge.END.limits(frames, headRemoved))
    }

    @Test
    fun theEndEdgeShowsTheLastFrameBeforeTheEnd() {
        val trimmed = cuts(5_000_000, startUs = 1_000_000, endUs = 4_000_000)
        assertEquals(at(1_000_000), TrimEdge.START.previewTime(frames, trimmed))
        assertEquals(at(2_000_000), TrimEdge.END.previewTime(frames, trimmed))
    }

    @Test
    fun anEdgeMovesToTheGivenTimeAndKeepsTheOtherEdge() {
        val trimmed = cuts(5_000_000, startUs = 1_000_000, endUs = 4_000_000)
        assertEquals(TrimBounds(at(2_000_000), at(4_000_000)), TrimEdge.START.boundsAt(at(2_000_000), trimmed))
        assertEquals(TrimBounds(at(1_000_000), at(2_000_000)), TrimEdge.END.boundsAt(at(2_000_000), trimmed))
    }

    @Test
    fun theEndEdgeMovesAcrossTheExclusiveDurationOneFrameAtATime() {
        assertEquals(at(4_000_000), TrimEdge.END.adjacent(frames, end, at(5_000_000), FrameStep.PREVIOUS))
        assertEquals(at(5_000_000), TrimEdge.END.adjacent(frames, end, at(4_000_000), FrameStep.NEXT))
        assertEquals(at(2_000_000), TrimEdge.END.adjacent(frames, end, at(4_000_000), FrameStep.PREVIOUS))
    }

    @Test
    fun frameStepsStopAtTheOuterLimits() {
        assertEquals(at(0), TrimEdge.START.adjacent(frames, end, at(0), FrameStep.PREVIOUS))
        assertEquals(at(4_000_000), TrimEdge.START.adjacent(frames, end, at(4_000_000), FrameStep.NEXT))
        assertEquals(at(5_000_000), TrimEdge.END.adjacent(frames, end, at(5_000_000), FrameStep.NEXT))
    }

    @Test
    fun theInwardDirectionOfEachEdgePointsIntoTheKeptRange() {
        assertEquals(10f, TrimEdge.START.inwardPx(fromXPx = 100f, toXPx = 110f), 0f)
        assertEquals(10f, TrimEdge.END.inwardPx(fromXPx = 100f, toXPx = 90f), 0f)
    }
}
