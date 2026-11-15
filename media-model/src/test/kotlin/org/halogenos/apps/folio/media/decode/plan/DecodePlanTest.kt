// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.plan

import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.CutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecodePlanTest {
    private val bFrames = longArrayOf(0, 3, 1, 2, 4, 7, 5, 6, 8, 11, 9, 10)
    private val bFrameSyncs = longArrayOf(0, 4, 8)

    @Test
    fun bFrameSpansSeekToTheirSyncSampleAndCountOutputsInPresentationOrder() {
        val plan = plan(5L to 6L, 9L to 12L)

        assertEquals(ranges(DecodeRange(4, 1, 1), DecodeRange(8, 1, 3)), DecodePlan.from(bFrames, bFrameSyncs, plan))
        assertDecodesExactly(bFrames, bFrameSyncs, plan)
    }

    @Test
    fun aSpanStartingOnASyncFrameDiscardsNothing() {
        assertEquals(ranges(DecodeRange(4, 0, 3)), DecodePlan.from(bFrames, bFrameSyncs, plan(4L to 7L)))
    }

    @Test
    fun spansSharingAGroupOfPicturesContinueInOneRange() {
        val plan = plan(1L to 2L, 3L to 4L)

        assertEquals(ranges(DecodeRange(0, 2, 2)), DecodePlan.from(bFrames, bFrameSyncs, plan))
        assertDecodesExactly(bFrames, bFrameSyncs, plan)
    }

    @Test
    fun aSpanWhoseGroupFollowsTheLastDecodedSampleContinuesWithoutASeek() {
        assertEquals(ranges(DecodeRange(4, 2, 4)), DecodePlan.from(bFrames, bFrameSyncs, plan(5L to 8L, 9L to 10L)))
    }

    @Test
    fun openGroupSyncSamplesWithLeadingPicturesAreNoSeekTargets() {
        val times = longArrayOf(0, 3, 1, 2, 6, 4, 5, 9, 7, 8, 10, 13, 11, 12)
        val syncs = longArrayOf(0, 6, 10)

        assertEquals(ranges(DecodeRange(0, 7, 3)), DecodePlan.from(times, syncs, plan(7L to 10L)))
        assertEquals(ranges(DecodeRange(10, 1, 3)), DecodePlan.from(times, syncs, plan(11L to 14L)))
    }

    @Test
    fun aSpanBeforeTheFirstKnownSyncSampleIsReachedFromTheFirstSample() {
        val times = longArrayOf(0, 1, 2, 3, 4, 5)
        val plan = plan(1L to 2L, 4L to 6L)

        assertEquals(
            ranges(DecodeRange(null, 1, 1), DecodeRange(3, 1, 2)),
            DecodePlan.from(times, longArrayOf(3), plan),
        )
        assertEquals(ranges(DecodeRange(null, 3, 3)), DecodePlan.from(times, LongArray(0), plan))
    }

    @Test
    fun aSyncTimeSharedByTwoSamplesIsNoSeekTarget() {
        assertEquals(
            ranges(DecodeRange(0, 1, 3)),
            DecodePlan.from(longArrayOf(0, 1, 1, 2), longArrayOf(0, 1), plan(1L to 3L)),
        )
    }

    @Test
    fun syncTimesWithoutASampleFallBackToAFullDecode() {
        assertEquals(DecodePlan.Full, DecodePlan.from(bFrames, longArrayOf(0, 12), plan(1L to 4L)))
    }

    @Test
    fun negativePrerollAndSeveralSpansKeepTheirExactPresentationMapping() {
        val times = longArrayOf(-100, -50, 0, 3, 1, 2, 4, 7, 5, 6)
        val plan = plan(0L to 2L, 5L to 7L)

        assertEquals(
            ranges(DecodeRange(0, 0, 2), DecodeRange(4, 1, 2)),
            DecodePlan.from(times, longArrayOf(0, 4), plan),
        )
        assertDecodesExactly(times, longArrayOf(0, 4), plan)
        assertEquals(
            ranges(DecodeRange(null, 2, 2)),
            DecodePlan.from(longArrayOf(-2, -1, 0, 1, 2), LongArray(0), plan(0L to 2L)),
        )
    }

    @Test
    fun spansWithoutFramesNeedNoRange() {
        val times = longArrayOf(0, 10, 20)

        assertEquals(ranges(DecodeRange(10, 0, 1)), DecodePlan.from(times, times, plan(1L to 5L, 10L to 11L)))
        assertEquals(ranges(), DecodePlan.from(times, times, plan(1L to 5L, 21L to 30L)))
    }

    @Test
    fun everyPlanOfOneOrTwoSpansRetainsExactlyTheKeptFramesFromCleanStarts() {
        val times = longArrayOf(0, 2, 1, 3, 5, 4, 8, 6, 7, 11, 9, 10, 12, 13, 14, 15, 16, 19, 17, 18)
        val syncs = longArrayOf(3, 8, 12, 16)
        val last = times.size.toLong()
        for (start in 0L..last) {
            for (end in start + 1..last) {
                assertDecodesExactly(times, syncs, plan(start to end))
                for (nextStart in end..last) {
                    for (nextEnd in nextStart + 1..last) {
                        assertDecodesExactly(times, syncs, plan(start to end, nextStart to nextEnd))
                    }
                }
            }
        }
    }

    private fun plan(vararg spans: Pair<Long, Long>) =
        CutPlan(spans.map { (start, end) -> SourceInterval(SourceTime(start), SourceTime(end)) })

    private fun ranges(vararg ranges: DecodeRange) = DecodePlan.Ranges(ranges.toList())

    private fun assertDecodesExactly(times: LongArray, syncs: LongArray, plan: CutPlan) {
        val decoded = DecodePlan.from(times, syncs, plan)
        assertTrue("$plan", decoded is DecodePlan.Ranges)
        val kept = mutableListOf<Long>()
        var previousLastDecoded = -2
        for (range in (decoded as DecodePlan.Ranges).ranges) {
            val sync = range.syncUs
            val start = if (sync == null) 0 else times.indexOf(sync)
            if (sync != null) {
                assertTrue("$plan starts at a sync sample", sync in syncs)
                assertTrue("$plan starts without leading pictures", times.drop(start + 1).all { it > sync })
            }
            assertTrue("$plan seeks only to skip samples", start > previousLastDecoded + 1)
            var retained = 0
            var discarded = 0
            for (index in (start until times.size).sortedBy { times[it] }) {
                if (retained == range.retained) break
                if (plan.keeps(times[index])) {
                    kept += times[index]
                    retained++
                    previousLastDecoded = maxOf(previousLastDecoded, index)
                } else {
                    discarded++
                }
            }
            assertEquals("$plan retained", range.retained, retained)
            assertEquals("$plan discarded", range.discarded, discarded)
        }
        assertEquals("$plan", times.sorted().filter { plan.keeps(it) }, kept)
    }

    private fun CutPlan.keeps(time: Long) = time >= 0 && spans.any { SourceTime(time) in it }
}
