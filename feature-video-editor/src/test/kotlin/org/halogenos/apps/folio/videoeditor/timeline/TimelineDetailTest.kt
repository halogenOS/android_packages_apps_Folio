// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineDetailTest {
    @Test
    fun meansCoverTheWholeSourceIncludingTheLastGroupOfPictures() {
        val frames = frames(0, 1_000_000, 2_000_000, 3_000_000, 4_000_000, syncUs = longArrayOf(0, 2_000_000))
        val timing = TimelineTiming.of(span(5_000_000), frames)
        assertEquals(1_000_000.0, timing.meanFrameDurationUs, 0.0)
        assertEquals(2_500_000.0, requireNotNull(timing.meanGopDurationUs), 0.0)
    }

    @Test
    fun aSourceWithoutSyncSamplesHasNoGroupThreshold() {
        val timing = TimelineTiming.of(span(120_000), frames(0, 40_000, 80_000))
        assertEquals(40_000.0, timing.meanFrameDurationUs, 0.0)
        assertNull(timing.meanGopDurationUs)
    }

    @Test
    fun thresholdsDependOnSourceWideMeansAndNotTheWindowStart() {
        val timing = TimelineTiming(meanFrameDurationUs = 500_000.0, meanGopDurationUs = 2_000_000.0)
        val first = TimelineDetail(axis(10_000_000, 100f, window(0, 5_000_000)), timing, defaultThresholds)
        val panned = TimelineDetail(axis(10_000_000, 100f, window(5_000_000, 5_000_000)), timing, defaultThresholds)
        assertEquals(10.0, first.pxPerFrame, 0.0)
        assertEquals(40.0, requireNotNull(first.pxPerGop), 0.0)
        assertEquals(first.pxPerFrame, panned.pxPerFrame, 0.0)
        assertEquals(first.pxPerGop, panned.pxPerGop)
        assertEquals(first.frameTicksVisible, panned.frameTicksVisible)
        assertEquals(first.keyframeMarksVisible, panned.keyframeMarksVisible)
    }

    @Test
    fun thresholdsRequireStrictlyWiderFramesAndGroups() {
        val timing = TimelineTiming(meanFrameDurationUs = 300_000.0, meanGopDurationUs = 1_200_000.0)
        val zoomed = axis(10_000_000, 100f, window(0, 5_000_000))
        val detail = TimelineDetail(zoomed, timing, defaultThresholds)
        assertEquals(6.0, detail.pxPerFrame, 0.0)
        assertEquals(24.0, requireNotNull(detail.pxPerGop), 0.0)
        assertFalse(detail.frameTicksVisible)
        assertFalse(detail.keyframeMarksVisible)
        val below = TimelineDetail(zoomed, timing, TimelineDetailThresholds(5.99f, 23.99f))
        assertTrue(below.frameTicksVisible)
        assertTrue(below.keyframeMarksVisible)
    }

    @Test
    fun fitShowsNoFrameOrKeyframeDetails() {
        val timing = TimelineTiming(meanFrameDurationUs = 300_000.0, meanGopDurationUs = 1_200_000.0)
        val detail = TimelineDetail(axis(10_000_000, 250f), timing, defaultThresholds)
        assertTrue(detail.pxPerFrame > 6.0)
        assertTrue(requireNotNull(detail.pxPerGop) > 24.0)
        assertFalse(detail.frameTicksVisible)
        assertFalse(detail.keyframeMarksVisible)
        assertEquals(emptyList<Any>(), detail.snapKeyframes(listOf(at(0))))
    }

    @Test
    fun marksUseFrameTimesAndSyncTimesInTheVisibleRange() {
        val frames = frames(0, 50_000, 100_000, 150_000, 200_000, syncUs = longArrayOf(0, 100_000, 200_000))
        val timing = TimelineTiming(meanFrameDurationUs = 50_000.0, meanGopDurationUs = 100_000.0)
        val marks = TimelineDetail(axis(250_000, 100f, window(50_000, 100_000)), timing, defaultThresholds)
            .rulerMarks(frames)
        assertEquals(
            listOf(50_000L, 100_000L, 150_000L),
            marks.filter { it.kind == TimelineMarkKind.FRAME }.map { it.time.us },
        )
        assertEquals(listOf(100_000L), marks.filter { it.kind == TimelineMarkKind.KEYFRAME }.map { it.time.us })
    }

    @Test
    fun sourceWideMeansGateEachMarkKindIndependently() {
        val frames = frames(0, 50_000, 100_000, 150_000, 200_000, syncUs = longArrayOf(0, 100_000, 200_000))
        val timing = TimelineTiming(meanFrameDurationUs = 50_000.0, meanGopDurationUs = 100_000.0)
        val framesOnly = TimelineDetail(axis(250_000, 20f, window(0, 100_000)), timing, defaultThresholds)
        assertEquals(listOf(TimelineMarkKind.FRAME), framesOnly.rulerMarks(frames).map { it.kind }.distinct())
        val noMarks = TimelineDetail(axis(250_000, 10f, window(0, 100_000)), timing, defaultThresholds)
        assertEquals(emptyList<TimelineRulerMark>(), noMarks.rulerMarks(frames))
    }
}
