// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.junit.Assert.assertEquals
import org.junit.Test

class TrimDragTest {
    private val frames = frames(*LongArray(50) { it * 100_000L })
    private val axis = axis(durationUs = 5_000_000, widthPx = 500f)
    private val scrolled = axis(5_000_000, 500f, window(1_000_000, 4_000_000))

    private fun drag(
        cuts: VideoCuts,
        edge: TrimEdge,
        playhead: SourceTime = at(0),
        keyframes: List<SourceTime> = emptyList(),
        snapping: Boolean = true,
        grabOffsetPx: Float = 0f,
    ) = TrimDrag(
        frames,
        cuts,
        edge,
        axis,
        axis.xAt(edge.timeOf(cuts)) + grabOffsetPx,
        if (snapping) TrimSnapping.Snapping(playhead, keyframes, radiusPx = 10f) else TrimSnapping.Free,
    )

    @Test
    fun smallMovesInsideTheSnapRadiusStayOnTheTargetWithOneTick() {
        val drag = drag(cuts(5_000_000, splitsUs = listOf(2_000_000)), TrimEdge.START)
        val steps = listOf(195f, 198f, 202f, 205f, 198f).map { drag.moveAt(it, axis) }
        assertEquals(List(5) { at(2_000_000) }, steps.map { it.time })
        assertEquals(listOf(TimelineHaptic.SNAP), steps.flatMap { it.haptics })
    }

    @Test
    fun aLargeMovePastTheEndStopsTheStartOneFrameBeforeIt() {
        val step = drag(cuts(5_000_000, endUs = 3_000_000), TrimEdge.START).moveAt(1_000f, axis)
        assertEquals(at(2_900_000), step.time)
        assertEquals(listOf(TimelineHaptic.TRIM_LIMIT), step.haptics)
    }

    @Test
    fun aLargeMovePastTheStartStopsTheEndOneFrameAfterIt() {
        val drag = drag(cuts(5_000_000, startUs = 1_000_000), TrimEdge.END, playhead = at(4_000_000))
        val step = drag.moveAt(-500f, axis)
        assertEquals(at(1_100_000), step.time)
        assertEquals(listOf(TimelineHaptic.TRIM_LIMIT), step.haptics)
    }

    @Test
    fun keyframesAreNearestSnapTargetsWithoutMovingCuts() {
        val split = cuts(5_000_000, splitsUs = listOf(2_000_000))
        val drag = drag(split, TrimEdge.START, keyframes = listOf(at(1_000_000)))
        assertEquals(at(1_000_000), drag.moveAt(103f, axis).time)
        assertEquals(listOf(at(2_000_000)), split.splits)
    }

    @Test
    fun aDragWithoutSnappingLeavesTheRequestedTimeAlone() {
        val drag = drag(cuts(5_000_000, splitsUs = listOf(2_000_000)), TrimEdge.START, snapping = false)
        val step = drag.moveAt(203f, axis)
        assertEquals(at(2_030_000), step.time)
        assertEquals(emptyList<TimelineHaptic>(), step.haptics)
    }

    @Test
    fun theLiveAxisMappingIncludesTheViewportShift() {
        val step = drag(cuts(5_000_000), TrimEdge.START).moveAt(100f, scrolled)
        assertEquals(at(1_800_000), step.time)
        assertEquals(scrolled.timeAt(100f), step.time)
    }

    @Test
    fun anOffCentreGrabMovesOnlyByTheFingerDeltaOnEitherAxis() {
        val drag = drag(cuts(5_000_000), TrimEdge.START, grabOffsetPx = 20f)
        assertEquals(at(100_000), drag.moveAt(30f, axis).time)
        assertEquals(at(1_600_000), drag.moveAt(100f, scrolled).time)
    }

    @Test
    fun theTimeWhereTheDragStartedIsNotASnapTarget() {
        val atCut = cuts(5_000_000, startUs = 2_000_000, splitsUs = listOf(2_000_000))
        val step = drag(atCut, TrimEdge.START, playhead = at(4_000_000)).moveAt(203f, axis)
        assertEquals(at(2_030_000), step.time)
        assertEquals(emptyList<TimelineHaptic>(), step.haptics)
    }
}
