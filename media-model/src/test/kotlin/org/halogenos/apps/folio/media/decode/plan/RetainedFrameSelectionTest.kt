// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.plan

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.TimelineSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RetainedFrameSelectionTest {
    private fun interval(start: Long, end: Long) = SourceInterval(SourceTime(start), SourceTime(end))

    private fun timeline(start: Long, end: Long) = ResultTimeline.of(CutPlan(listOf(interval(start, end))))

    private fun results(vararg us: Long) = us.map(::ResultTime)

    private fun retained(us: Long, first: Boolean = false) = DecodedRole.Retained(ResultTime(us), first)

    private fun retainedFrames(plan: DecodePlan) = RetainedFrameSelection(timeline(100, 300), results(0, 100), plan)

    @Test
    fun aRangeFinishesOnlyAfterItsDiscardedAndRetainedOutputs() {
        val ranges = DecodeRanges(listOf(DecodeRange(syncUs = 0, discarded = 2, retained = 2)))

        ranges.output(retainedFrame = false)
        ranges.output(retainedFrame = true)
        ranges.output(retainedFrame = false)
        assertFalse(ranges.finished)
        ranges.output(retainedFrame = true)

        assertTrue(ranges.finished)
    }

    @Test
    fun decodedTimesMeetTheNearestExpectedFrameAtHalfSpeed() {
        val timeline = ResultTimeline(listOf(TimelineSpan(interval(0, 200_000), ResultTime.START, Rate(50))))
        val expected = timeline.expectedFrames(FrameIndex.of(longArrayOf(0, 33_333, 66_666, 100_000)), null)
        val frames = RetainedFrameSelection(timeline, expected, DecodePlan.Full)

        assertEquals(retained(0, first = true), frames.frame(0))
        assertEquals(retained(66_666), frames.frame(33_333))
        assertEquals(retained(133_332), frames.frame(66_667))
        assertEquals(retained(200_000), frames.frame(100_000))
    }

    @Test
    fun aFrameOutOfOrderIsAMismatchWhenSkippingAndADeviationOfAFullDecode() {
        val skipping = retainedFrames(DecodePlan.Ranges(listOf(DecodeRange(0, discarded = 1, retained = 2))))
        skipping.frame(0)
        assertEquals(
            DecodeDeviation.REORDERED,
            assertThrows(DecodeMismatch::class.java) { skipping.frame(200) }.deviation,
        )

        val full = retainedFrames(DecodePlan.Full)
        full.frame(0)
        assertThrows(FullDecodeDeviation::class.java) { full.frame(200) }
    }

    @Test
    fun aFrameDroppedByTheCapCountsTowardItsRangeButNotTowardRetainedFrames() {
        val frames = RetainedFrameSelection(
            timeline(0, 100_001),
            results(0, 33_333, 66_667, 100_000),
            DecodePlan.Ranges(listOf(DecodeRange(syncUs = 0, discarded = 0, retained = 7))),
        )

        assertEquals(retained(0, first = true), frames.frame(0))
        assertEquals(DecodedRole.Dropped, frames.frame(16_667))
        assertEquals(retained(33_333), frames.frame(33_333))
        assertEquals(DecodedRole.Dropped, frames.frame(50_000))
        assertEquals(retained(66_667), frames.frame(66_667))
        assertEquals(DecodedRole.Dropped, frames.frame(83_333))
        assertEquals(retained(100_000), frames.frame(100_000))
        assertTrue(frames.ended(endOfStream = false))
    }

    @Test
    fun aFullDecodeEndsWithItsEndOfStreamOnceEveryRetainedFrameArrived() {
        val full = retainedFrames(DecodePlan.Full)
        assertEquals(DecodedRole.Discarded, full.frame(0))
        assertEquals(retained(0, first = true), full.frame(100))
        assertFalse(full.ended(endOfStream = false))
        assertEquals(retained(100), full.frame(200))
        assertTrue(full.ended(endOfStream = true))

        val short = retainedFrames(DecodePlan.Full)
        short.frame(100)
        assertThrows(FullDecodeDeviation::class.java) { short.ended(endOfStream = true) }
    }

    @Test
    fun aFullDecodeDiscardsSourceFramesAfterItsLastRetainedFrame() {
        val full = retainedFrames(DecodePlan.Full)
        full.frame(100)
        full.frame(200)

        assertEquals(DecodedRole.Discarded, full.frame(250))
        assertTrue(full.ended(endOfStream = true))
    }

    @Test
    fun aRangePlanEndsWithItsLastRangeAndAnEarlierEndOfStreamIsAMismatch() {
        val plan = DecodePlan.Ranges(listOf(DecodeRange(100, discarded = 0, retained = 2)))
        val skipping = retainedFrames(plan)
        skipping.frame(100)
        assertFalse(skipping.ended(endOfStream = false))
        skipping.frame(200)
        assertTrue(skipping.ended(endOfStream = false))

        val ended = retainedFrames(plan)
        ended.frame(100)
        assertThrows(DecodeMismatch::class.java) { ended.ended(endOfStream = true) }
    }

    @Test
    fun aMissingDiscardOrAnExtraOutputIsAMismatch() {
        val missing = DecodeRanges(listOf(DecodeRange(syncUs = 0, discarded = 1, retained = 1)))
        assertThrows(DecodeMismatch::class.java) { missing.output(retainedFrame = true) }

        val extra = DecodeRanges(listOf(DecodeRange(syncUs = 0, discarded = 0, retained = 1)))
        extra.output(retainedFrame = true)
        assertThrows(DecodeMismatch::class.java) { extra.output(retainedFrame = false) }
    }

    @Test
    fun eachRangeSeeksToItsSyncSampleOnceThePreviousRangeEnded() = runBlocking {
        val seeks = mutableListOf<Long>()
        val ranges = DecodeRanges(listOf(DecodeRange(0, 0, 1), DecodeRange(100, 0, 1)))

        ranges.prepare { seeks += it; true }
        ranges.prepare { seeks += it; true }
        ranges.output(retainedFrame = true)
        ranges.prepare { seeks += it; true }

        assertEquals(listOf(0L, 100L), seeks)
    }

    @Test
    fun aSeekThatMissesItsSyncSampleAndALaterRangeWithoutOneAreMismatches() {
        val missed = DecodeRanges(listOf(DecodeRange(syncUs = 33, discarded = 0, retained = 1)))
        val missedFailure = assertThrows(DecodeMismatch::class.java) { runBlocking { missed.prepare { false } } }
        assertEquals(DecodeDeviation.SEEK_MISSED_SYNC, missedFailure.deviation)

        val unsynced = DecodeRanges(listOf(DecodeRange(null, 0, 1), DecodeRange(null, 0, 1)))
        runBlocking { unsynced.prepare { true } }
        unsynced.output(retainedFrame = true)
        val unsyncedFailure = assertThrows(DecodeMismatch::class.java) { runBlocking { unsynced.prepare { true } } }
        assertEquals(DecodeDeviation.LATER_RANGE_WITHOUT_SYNC, unsyncedFailure.deviation)
    }
}
