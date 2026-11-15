// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoSplitTest {
    private val frames = FrameIndex.of(everySecond(10))
    private val video = cutsOf(seconds(10))

    private fun VideoCuts.splitAt(timeUs: Long, index: FrameIndex = frames) = splitAt(index, SourceTime(timeUs))

    private fun VideoCuts.split(timeUs: Long) = split(splits(timeUs))

    private fun splits(timeUs: Long) = SplitResult.Splits(SourceTime(timeUs))

    private fun blocked(blocker: SplitBlocker) = SplitResult.Blocked(blocker)

    @Test
    fun `a frame inside a kept part splits at that frame`() {
        assertEquals(splits(seconds(5)), video.splitAt(seconds(5)))
    }

    @Test
    fun `a position between frames resolves to the next frame`() {
        assertEquals(splits(seconds(6)), video.splitAt(seconds(5) + 1))
    }

    @Test
    fun `an existing cut is reported`() {
        assertEquals(blocked(SplitBlocker.AT_CUT), video.split(seconds(5)).splitAt(seconds(5)))
    }

    @Test
    fun `both outer ends are reported`() {
        val trimmed = video.copy(start = source(seconds(2)), end = source(seconds(8)))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), trimmed.splitAt(seconds(2)))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), trimmed.splitAt(seconds(8)))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), video.splitAt(0))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), video.splitAt(seconds(10)))
    }

    @Test
    fun `a position after the last frame start is the outer end of an untrimmed video`() {
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), video.splitAt(seconds(9) + 500_000))
    }

    @Test
    fun `a removed part is reported`() {
        val cuts = video.split(seconds(3)).split(seconds(6)).removing(sourceSpan(seconds(3), seconds(6)))
        assertEquals(blocked(SplitBlocker.IN_REMOVED), cuts.splitAt(seconds(4)))
    }

    @Test
    fun `positions beyond either trimmed end are outside the kept range`() {
        val trimmed = video.copy(start = source(seconds(2)), end = source(seconds(8)))
        assertEquals(blocked(SplitBlocker.OUTSIDE_KEPT), trimmed.splitAt(seconds(1)))
        assertEquals(blocked(SplitBlocker.OUTSIDE_KEPT), trimmed.splitAt(seconds(9)))
        assertEquals(blocked(SplitBlocker.OUTSIDE_KEPT), trimmed.splitAt(seconds(9) + 500_000))
    }

    @Test
    fun `a cut outside the kept range is reported as a cut`() {
        assertEquals(
            blocked(SplitBlocker.AT_CUT),
            video.split(seconds(1)).copy(start = source(seconds(2))).splitAt(seconds(1)),
        )
    }

    @Test
    fun `the start of a removed part is reported as a cut`() {
        val cuts = video.split(seconds(3)).split(seconds(6)).removing(sourceSpan(seconds(3), seconds(6)))
        assertEquals(blocked(SplitBlocker.AT_CUT), cuts.splitAt(seconds(3)))
    }

    @Test
    fun `the outer start of a removed first part is reported as the outer end`() {
        val cuts = video.split(seconds(3)).removing(sourceSpan(0, seconds(3)))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), cuts.splitAt(0))
    }

    @Test
    fun `the first frame after an outer start without a frame is the outer end`() {
        val late = FrameIndex.of(LongArray(10) { seconds(it.toLong()) + 500_000 })
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), video.splitAt(500_000, late))
        assertEquals(blocked(SplitBlocker.AT_OUTER_END), video.splitAt(200_000, late))
        assertEquals(splits(1_500_000), video.splitAt(1_500_000, late))
    }

    @Test
    fun `the first frame after a cut between frames is reported as the cut`() {
        val cuts = video.split(seconds(4) + 500_000)
        assertEquals(blocked(SplitBlocker.AT_CUT), cuts.splitAt(seconds(5)))
        assertEquals(splits(seconds(6)), cuts.splitAt(seconds(6)))
    }

    @Test
    fun `each part between many cuts needs a frame on each side`() {
        val cuts = video.copy(splits = (1L..9L).map { source(seconds(it) - 500_000) })
        for (frame in 1L..9L) assertEquals(blocked(SplitBlocker.AT_CUT), cuts.splitAt(seconds(frame)))
        val fine = FrameIndex.of(LongArray(40) { it * 250_000L })
        val removed = cuts.removing(sourceSpan(seconds(4) - 500_000, seconds(5) - 500_000))
        assertEquals(blocked(SplitBlocker.IN_REMOVED), removed.splitAt(seconds(4), fine))
        assertEquals(splits(seconds(5)), removed.splitAt(seconds(5), fine))
    }

    @Test
    fun `a split keeps the cuts in order`() {
        assertEquals(listOf(source(seconds(3)), source(seconds(6))), video.split(seconds(6)).split(seconds(3)).splits)
    }
}
