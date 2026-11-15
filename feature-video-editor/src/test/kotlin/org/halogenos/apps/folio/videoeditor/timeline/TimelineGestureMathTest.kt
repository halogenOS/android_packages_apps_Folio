// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineGestureMathTest {
    @Test
    fun movementClassifiesTheSnapHoldBoundaryFromPointerTime() {
        assertFalse(timelineMovedAfterHold(downUptimeMs = 100, moveUptimeMs = 399))
        assertTrue(timelineMovedAfterHold(downUptimeMs = 100, moveUptimeMs = 400))
        assertFalse(timelineMovedAfterHold(downUptimeMs = 400, moveUptimeMs = 100))
    }

    @Test
    fun aDoubleTapIsAvailableOnTheRulerOrTheStripWithoutRuler() {
        val part = TimelineHit.Part(cuts(1_000_000).sections.single().source)
        assertEquals(TimelineDoubleTap.RULER, timelineDoubleTap(TimelineHit.Ruler, true, aboveStrip = true))
        assertEquals(TimelineDoubleTap.STRIP, timelineDoubleTap(part, rulerVisible = false, aboveStrip = false))
        assertEquals(TimelineDoubleTap.STRIP, timelineDoubleTap(TimelineHit.Strip, false, aboveStrip = false))
        assertNull(timelineDoubleTap(TimelineHit.Ruler, rulerVisible = false, aboveStrip = true))
        assertNull(timelineDoubleTap(part, rulerVisible = true, aboveStrip = false))
        assertNull(timelineDoubleTap(TimelineHit.Knob, rulerVisible = false, aboveStrip = true))
    }

    @Test
    fun theKnobAreaInsideTheRulerKeepsTheRulerDoubleTap() {
        assertEquals(TimelineDoubleTap.RULER, timelineDoubleTap(TimelineHit.Knob, true, aboveStrip = true))
        assertNull(timelineDoubleTap(TimelineHit.Knob, rulerVisible = true, aboveStrip = false))
    }

    @Test
    fun aPinchKeepsItsAnchorAndPanFollowsTheCentroid() {
        val axis = axis(durationUs = 10_000, widthPx = 500f, window(2_000, 4_000))
        val pinch = TimelinePinch(axis, firstXPx = 100f, secondXPx = 300f, minSpan = span(1))
        val anchor = axis.timeAt(200f)
        val zoomed = pinch.update(firstXPx = 50f, secondXPx = 350f, duration = span(10_000))
        assertEquals(span(2_667), (zoomed as TimelineViewport.Window).span)
        assertEquals(200f, axis(10_000, 500f, zoomed).xAt(anchor), 0.5f)
        assertEquals(window(1_600, 4_000), pinch.update(firstXPx = 150f, secondXPx = 350f, duration = span(10_000)))
        assertEquals(TimelineViewport.Fit, pinch.update(firstXPx = 190f, secondXPx = 210f, duration = span(10_000)))
    }

    @Test
    fun aPinchStopsAtFrameLevel() {
        val timing = TimelineTiming(100.0, null)
        val minimum = frameLevelSpan(span(100_000), timing, FrameScale(500f, 6f))
        val pinch = TimelinePinch(axis(100_000, 500f, window(20_000, 40_000)), 100f, 300f, minimum)
        val zoomed = pinch.update(firstXPx = 0f, secondXPx = 10_000f, duration = span(100_000))
        assertEquals(minimum, (zoomed as TimelineViewport.Window).span)
        assertTrue(TimelineDetail(axis(100_000, 500f, zoomed), timing, defaultThresholds).frameTicksVisible)
    }

    @Test
    fun coincidentFingersPanWithoutZooming() {
        val pinch = TimelinePinch(axis(10_000, 500f, window(2_000, 4_000)), 200f, 200f, minSpan = span(1))
        assertEquals(window(1_600, 4_000), pinch.update(firstXPx = 200f, secondXPx = 300f, duration = span(10_000)))
    }

    @Test
    fun theEdgeSpeedRampsInBothDirectionsAndStopsInside() {
        assertEquals(0f, timelineEdgeScrollSpeed(250f, widthPx = 500f, edgeWidthPx = 50f), 0f)
        assertEquals(-500f, timelineEdgeScrollSpeed(25f, 500f, 50f), 0f)
        assertEquals(500f, timelineEdgeScrollSpeed(475f, 500f, 50f), 0f)
        assertEquals(-1_000f, timelineEdgeScrollSpeed(-20f, 500f, 50f), 0f)
        assertEquals(1_000f, timelineEdgeScrollSpeed(520f, 500f, 50f), 0f)
    }

    @Test
    fun aDoubleTapTogglesBetweenFitAndFrameLevelAroundThePlayhead() {
        val playhead = at(5_000)
        val timing = TimelineTiming(meanFrameDurationUs = 100.0, meanGopDurationUs = null)
        val scale = FrameScale(500f, 10f)
        val zoomed = TimelineViewport.Fit.toggleFrameLevel(playhead, span(10_000), timing, scale)
        val detail = TimelineDetail(axis(10_000, 500f, zoomed), timing, TimelineDetailThresholds(10f, 24f))
        assertTrue(detail.pxPerFrame > 10.0)
        assertTrue(detail.frameTicksVisible)
        assertEquals(250f, axis(10_000, 500f, zoomed).xAt(playhead), 0.5f)
        assertEquals(TimelineViewport.Fit, zoomed.toggleFrameLevel(playhead, span(10_000), timing, scale))
    }
}
