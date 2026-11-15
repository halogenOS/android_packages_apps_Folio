// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.remux.timing

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun timeline(vararg spans: Pair<Long, Long>) =
    ResultTimeline.of(CutPlan(spans.map { (start, end) -> SourceInterval(SourceTime(start), SourceTime(end)) }))

internal fun samples(times: LongArray, syncTimes: LongArray): TrackSamples {
    val builder = TrackSamples.Builder()
    times.forEach { builder.add(it, size = 1, sync = it in syncTimes) }
    return builder.build()
}

class RemuxTimingTest {
    private fun sample(source: Long, result: Long, sync: Boolean = false) =
        RemuxSample(SourceTime(source), ResultTime(result), sync)

    @Test
    fun samplesKeepDecodeOrderAndMapOntoTheResultClockPerSpan() {
        val source = samples(longArrayOf(0, 300, 100, 150, 400, 200, 350), syncTimes = longArrayOf(100, 300))

        val copied = RemuxTiming.bySpan(timeline(100L to 200L, 300L to 450L), source)

        assertEquals(
            listOf(
                listOf(sample(100, 0, sync = true), sample(150, 50)),
                listOf(sample(300, 100, sync = true), sample(400, 200), sample(350, 150)),
            ),
            copied,
        )
    }

    @Test
    fun retainedBytesSumOnlySamplesInsideKeptSpans() {
        val source = TrackSamples.Builder()
        listOf(10, 20, 30, 40).forEachIndexed { index, size -> source.add(index * 100L, size) }

        assertEquals(50L, RemuxTiming.retainedBytes(timeline(100L to 300L), source.build()))
    }

    @Test
    fun touchingSpansCopyTheirBoundaryOnlyIntoTheLaterSpan() {
        val copied = RemuxTiming.bySpan(
            timeline(0L to 100L, 100L to 200L),
            samples(longArrayOf(0, 100, 50), syncTimes = longArrayOf(0, 100)),
        )

        assertEquals(listOf(0L, 50L), copied[0].map { it.source.us })
        assertEquals(listOf(100L), copied[1].map { it.source.us })
        assertEquals(listOf(100L), copied[1].map { it.result.us })
    }

    @Test
    fun aSyncSampleWithLeadingPicturesNeedsEncoding() {
        val cut = timeline(400L to 700L)
        val open = samples(longArrayOf(0, 300, 100, 200, 400, 350, 375, 500, 600, 700), longArrayOf(0, 400, 700))
        val closed = samples(longArrayOf(0, 300, 100, 200, 400, 500, 600, 700), longArrayOf(0, 400, 700))

        assertTrue(RemuxTiming.hasLeadingPictures(cut, open))
        assertFalse(RemuxTiming.hasLeadingPictures(cut, closed))
    }

    @Test
    fun theReorderDistanceMeasuresPresentationPositionsAheadOfDecodePositions() {
        assertEquals(2, RemuxTiming.maxReorderDistance(listOf(0, 300, 100, 200, 400)))
        assertEquals(0, RemuxTiming.maxReorderDistance(listOf(0, 100, 100, 200, 300)))
        assertEquals(0, RemuxTiming.maxReorderDistance(emptyList()))
    }
}
