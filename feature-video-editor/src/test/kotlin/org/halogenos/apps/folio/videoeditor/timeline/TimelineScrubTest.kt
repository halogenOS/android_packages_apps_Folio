// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineScrubTest {
    private val frameStarts = longArrayOf(0, 1_000_000, 2_000_000, 4_000_000)
    private val duration = span(4_000_000)

    private fun frameBoundary(time: SourceTime) = at(frameStarts.firstOrNull { it >= time.us } ?: frameStarts.last())

    @Test
    fun progressSelectsTheFirstFrameAtOrAfterTheRequestedTime() {
        assertEquals(at(2_000_000), scrubTimeAt(0.3f, duration, ::frameBoundary))
    }

    @Test
    fun progressRoundedPastAFrameStillSelectsThatFrame() {
        val nearby = longArrayOf(31_966_667, 32_000_000, 32_033_333)
        assertEquals(
            at(32_000_000),
            scrubTimeAt(32f / 48f, span(48_000_000)) { time -> at(nearby.first { it >= time.us }) },
        )
    }

    @Test
    fun progressClampsToTheFirstAndLastFrames() {
        assertEquals(at(0), scrubTimeAt(-1f, duration, ::frameBoundary))
        assertEquals(at(4_000_000), scrubTimeAt(2f, duration, ::frameBoundary))
    }

    @Test
    fun nonFiniteProgressHasNoTarget() {
        assertNull(scrubTimeAt(Float.NaN, duration, ::frameBoundary))
        assertNull(scrubTimeAt(Float.POSITIVE_INFINITY, duration, ::frameBoundary))
    }

    @Test
    fun aStepBackFromThePlaybackEndShowsTheLastFrameAndAStepForwardStaysThere() {
        val frames = frames(*frameStarts)
        assertEquals(at(4_000_000), adjacentPlayheadFrame(frames, at(5_000_000), FrameStep.PREVIOUS))
        assertEquals(at(5_000_000), adjacentPlayheadFrame(frames, at(5_000_000), FrameStep.NEXT))
        assertEquals(at(4_000_000), adjacentPlayheadFrame(frames, at(4_000_000), FrameStep.NEXT))
        assertEquals(at(4_000_000), adjacentPlayheadFrame(frames, at(4_500_000), FrameStep.PREVIOUS))
        assertEquals(at(1_000_000), adjacentPlayheadFrame(frames, at(2_000_000), FrameStep.PREVIOUS))
    }
}
