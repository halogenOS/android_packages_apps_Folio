// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.core.video.MediaDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineViewportTest {
    private val ten = span(10_000)

    @Test
    fun fitCoversTheSourceAndRevealDoesNotMoveIt() {
        val fit = TimelineViewport.Fit
        assertEquals(interval(0, 10_000), fit.visibleRange(ten))
        assertEquals(fit, fit.reveal(at(9_000), ten))
        assertEquals(fit, fit.panBy(4_000, ten))
    }

    @Test
    fun savedWindowRoundTripsWithoutAnyWidth() {
        val original = window(2_000, 3_000)
        assertEquals(original, TimelineViewport.ofSaved(original.toSaved()))
        assertEquals(TimelineViewport.Fit, TimelineViewport.ofSaved(TimelineViewport.Fit.toSaved()))
        assertNull(TimelineViewport.ofSaved(longArrayOf(0)))
        assertNull(TimelineViewport.ofSaved(longArrayOf(-1, 10)))
        assertNull(TimelineViewport.ofSaved(longArrayOf(0, 0)))
        assertThrows(IllegalArgumentException::class.java) { window(5, 0) }
    }

    @Test
    fun panClampsAtBothEndsWithoutOverflowing() {
        val viewport = window(2_000, 4_000)
        assertEquals(window(3_000, 4_000), viewport.panBy(1_000, ten))
        assertEquals(window(6_000, 4_000), viewport.panBy(Long.MAX_VALUE, ten))
        assertEquals(window(0, 4_000), viewport.panBy(Long.MIN_VALUE, ten))
    }

    @Test
    fun revealMovesByWholeWindowsOnlyWhenTheTargetIsOutside() {
        val viewport = window(2_000, 4_000)
        assertEquals(viewport, viewport.reveal(at(2_000), ten))
        assertEquals(viewport, viewport.reveal(at(6_000), ten))
        assertEquals(window(0, 4_000), viewport.reveal(at(1_000), ten))
        assertEquals(window(6_000, 4_000), viewport.reveal(at(7_000), ten))
        assertEquals(window(6_000, 4_000), viewport.reveal(at(20_000), ten))
    }

    @Test
    fun playbackRevealsOnlyAnEdgeCrossingFromTheCurrentWindow() {
        val viewport = window(2_000, 4_000)
        assertEquals(viewport, viewport.following(ShownPosition.Played(null, at(7_000)), ten))
        assertEquals(viewport, viewport.playbackReveal(at(1_000), at(7_000), ten))
        val revealed = viewport.playbackReveal(at(5_000), at(6_500), ten)
        assertEquals(window(6_000, 4_000), revealed)
        assertEquals(revealed, revealed.playbackReveal(at(6_500), at(7_000), ten))
        assertEquals(viewport, viewport.playbackReveal(at(5_000), at(5_000), ten))
    }

    @Test
    fun aRequestedPositionIsRevealedWhereverItWas() {
        assertEquals(window(6_000, 4_000), window(2_000, 4_000).following(ShownPosition.Requested(at(7_000)), ten))
    }

    @Test
    fun frameLevelUsesTheMeanFrameDurationAndKeepsItsAnchor() {
        val anchor = at(50_000_000)
        val timing = TimelineTiming(
            meanFrameDurationUs = MediaDuration.ofSeconds(1).us / 30.0,
            meanGopDurationUs = null,
        )
        val viewport = TimelineViewport.Fit.frameLevel(anchor, span(100_000_000), timing, FrameScale(300f, 6f))
        val axis = axis(100_000_000, 300f, viewport)
        val detail = TimelineDetail(axis, timing, defaultThresholds)
        assertEquals(6.0, detail.pxPerFrame, 0.001)
        assertTrue(detail.frameTicksVisible)
        assertEquals(150f, axis.xAt(anchor), 0.001f)
    }

    @Test
    fun frameLevelKeepsTicksVisibleAtAnExactIntegerSpan() {
        val timing = TimelineTiming(meanFrameDurationUs = 1_000.0, meanGopDurationUs = null)
        val viewport = TimelineViewport.Fit.frameLevel(at(0), span(100_000), timing, FrameScale(300f, 6f))
        val detail = TimelineDetail(axis(100_000, 300f, viewport), timing, defaultThresholds)
        assertEquals(MediaDuration(49_999), (viewport as TimelineViewport.Window).span)
        assertTrue(detail.pxPerFrame > 6.0)
        assertTrue(detail.frameTicksVisible)
    }

    @Test
    fun restoredStateIsClampedToANewDurationAndMinimumSpan() {
        assertEquals(window(2_000, 8_000), window(9_000, 8_000).coerceIn(ten, minSpan = span(4_000)))
        assertEquals(window(6_000, 4_000), window(9_000, 1_000).coerceIn(ten, minSpan = span(4_000)))
        assertEquals(window(0, 4_000), window(0, 1).coerceIn(ten, span(4_000)))
        assertEquals(TimelineViewport.Fit, window(1, 1).coerceIn(ten, span(20_000)))
    }
}
