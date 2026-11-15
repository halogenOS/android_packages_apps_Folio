// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameIndexTest {
    private fun at(us: Long) = SourceTime(us)

    private fun FrameIndex.indexAt(us: Long) = at(at(us)).index

    private fun FrameIndex.after(us: Long) = adjacent(at(at(us)), FrameStep.NEXT)

    @Test
    fun `preroll and terminal packets are no frames`() {
        val times = longArrayOf(-16_667, 0, 16_667, 33_333, 50_000, 66_667)
        val frames = FrameIndex.of(times, presentationEnd = at(50_000))
        assertEquals(3, frames.count)
        assertEquals(at(33_333), frames.at(at(Long.MAX_VALUE)).time)
        assertEquals(at(50_000), frames.editBoundary(at(49_999), at(50_000)))
    }

    @Test
    fun `only positions after the last frame start have no frame at or after them`() {
        val index = FrameIndex.of(longArrayOf(0, 33_333, 66_667))
        assertEquals(at(66_667), index.atOrAfter(at(66_667))?.time)
        assertNull(index.atOrAfter(at(66_668)))
        assertEquals(at(100_000), index.editBoundary(at(66_668), at(100_000)))
    }

    @Test
    fun `the last kept frame starts before the end of the kept range`() {
        val index = FrameIndex.of(longArrayOf(0, 1_000_000, 2_000_000, 3_000_000))
        assertEquals(at(1_000_000), index.lastKeptFrame(at(2_000_000), sourceEnd = at(4_000_000)))
        assertEquals(at(2_000_000), index.lastKeptFrame(at(2_500_000), sourceEnd = at(4_000_000)))
        assertEquals(at(3_000_000), index.lastKeptFrame(at(4_000_000), sourceEnd = at(4_000_000)))
        assertEquals(at(0), index.lastKeptFrame(at(1), sourceEnd = at(4_000_000)))
    }

    @Test
    fun `an end outside the video has no last kept frame`() {
        val index = FrameIndex.of(longArrayOf(0, 1_000_000))
        assertThrows(IllegalArgumentException::class.java) { index.lastKeptFrame(at(0), sourceEnd = at(2_000_000)) }
        assertThrows(IllegalArgumentException::class.java) {
            index.lastKeptFrame(at(2_000_001), sourceEnd = at(2_000_000))
        }
    }

    @Test
    fun `a playback position in milliseconds keeps the frame whose time it truncates`() {
        val index = FrameIndex.of(longArrayOf(0, 33_333, 66_667, 133_333, 200_000))
        fun indexAt(milliseconds: Int) =
            index.atPlaybackPosition(SourceTime.START + MediaDuration.ofMilliseconds(milliseconds.toLong())).index
        assertEquals(0, indexAt(32))
        assertEquals(1, indexAt(33))
        assertEquals(1, indexAt(65))
        assertEquals(2, indexAt(66))
        assertEquals(2, indexAt(132))
        assertEquals(3, indexAt(133))
        assertEquals(4, indexAt(Int.MAX_VALUE))
    }

    @Test
    fun `presentation order survives reordered samples and variable frame durations`() {
        val index = FrameIndex.of(longArrayOf(0, 100_000, 33_333, 66_667, 200_000, 150_000))
        assertEquals(6, index.count)
        assertEquals(at(33_333), index.after(0).time)
        assertEquals(at(150_000), index.after(100_000).time)
        assertEquals(at(100_000), index.adjacent(index.at(at(150_000)), FrameStep.PREVIOUS).time)
        assertEquals(1, index.indexAt(60_000))
        assertEquals(4, index.indexAt(190_000))
        assertEquals(2, index.atOrAfter(at(50_000))?.index)
        assertEquals(0, index.adjacent(index.at(at(0)), FrameStep.PREVIOUS).index)
        assertEquals(5, index.adjacent(index.last, FrameStep.NEXT).index)
    }

    @Test
    fun `sub-millisecond times stay distinct frames`() {
        val index = FrameIndex.of(longArrayOf(0, 500, 1_000))
        assertEquals(at(500), index.after(0).time)
        assertEquals(1, index.atOrAfter(at(500))?.index)
    }

    @Test
    fun `frames starting in a range include its start and exclude its end`() {
        val index = FrameIndex.of(longArrayOf(0, 100, 200, 300))
        assertEquals(1..2, index.startingIn(SourceInterval(at(100), at(300))))
        assertEquals(1..3, index.startingIn(SourceInterval(at(50), at(1_000))))
        assertTrue(index.startingIn(SourceInterval(at(110), at(190))).isEmpty())
    }

    @Test
    fun `keyframes follow presentation order when decode order differs`() {
        val index = FrameIndex.of(
            longArrayOf(0, 100_000, 33_333, 66_667, 200_000, 133_333, 166_667),
            syncTimes = longArrayOf(200_000, 0, 0),
        )
        assertEquals(at(0), index.keyframeAtOrBefore(at(0)))
        assertEquals(at(0), index.keyframeAtOrBefore(at(166_667)))
        assertEquals(at(200_000), index.keyframeAtOrBefore(at(200_000)))
        assertEquals(at(200_000), index.keyframeAtOrBefore(at(Long.MAX_VALUE)))
        assertEquals(listOf(at(0), at(200_000)), index.keyframes(at(0), at(200_000)))
    }

    @Test
    fun `an index without sync frames has no keyframes`() {
        val index = FrameIndex.of(longArrayOf(0, 33_333, 66_667))
        assertEquals(emptyList<SourceTime>(), index.keyframes(at(0), at(Long.MAX_VALUE)))
        assertEquals(emptyList<SourceTime>(), index.keyframes(at(33_333), at(33_333)))
    }

    @Test
    fun `keyframes outside the presentation interval are no decode starts`() {
        val index = FrameIndex.of(
            longArrayOf(-33_333, 0, 33_333, 66_667, 100_000),
            presentationEnd = at(100_000),
            syncTimes = longArrayOf(-33_333, 33_333, 100_000),
        )
        assertNull(index.keyframeAtOrBefore(at(0)))
        assertEquals(at(33_333), index.keyframeAtOrBefore(at(66_667)))
        assertEquals(listOf(at(33_333)), index.keyframes(at(0), at(Long.MAX_VALUE)))
        assertNull(FrameIndex.of(longArrayOf(0, 33_333)).keyframeAtOrBefore(at(33_333)))
    }

    @Test
    fun `keyframe ranges include both ends`() {
        val index = FrameIndex.of(LongArray(5) { it * 10_000L }, syncTimes = longArrayOf(40_000, 0, 20_000))
        assertEquals(listOf(at(20_000)), index.keyframes(at(20_000), at(20_000)))
        assertEquals(listOf(at(20_000)), index.keyframes(at(1), at(20_000)))
        assertEquals(listOf(at(20_000)), index.keyframes(at(20_000), at(39_999)))
        assertEquals(listOf(at(20_000), at(40_000)), index.keyframes(at(20_000), at(40_000)))
        assertEquals(listOf(at(0), at(20_000), at(40_000)), index.keyframes(at(0), at(Long.MAX_VALUE)))
        assertEquals(emptyList<SourceTime>(), index.keyframes(at(1), at(19_999)))
        assertEquals(emptyList<SourceTime>(), index.keyframes(at(30_000), at(20_000)))
    }

    @Test
    fun `duplicate times make one frame and positions stay within the video`() {
        val index = FrameIndex.of(longArrayOf(80_000, 0, 40_000, 40_000, -1))
        assertEquals(3, index.count)
        assertEquals(0, index.indexAt(0))
        assertEquals(2, index.indexAt(Long.MAX_VALUE))
        assertEquals(at(40_000), index.after(0).time)
    }
}
