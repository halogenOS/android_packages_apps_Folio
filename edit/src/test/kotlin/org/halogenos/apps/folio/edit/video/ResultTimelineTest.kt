// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import kotlin.random.Random
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.testing.duration
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.resultSpan
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResultTimelineTest {
    private fun ResultTimeline.frameTimes(frameTimes: LongArray, cap: Int? = null): LongArray =
        expectedFrames(FrameIndex.of(frameTimes), cap?.let(::FrameRate)).map { it.us }.toLongArray()

    private fun timeline(vararg spans: SourceInterval) = ResultTimeline.of(CutPlan(spans.toList()))

    @Test
    fun `kept frames map to the joined result and others to nothing`() {
        val timeline = timeline(sourceSpan(33_333, 133_333), sourceSpan(200_000, 400_000))
        val frames = longArrayOf(0, 33_333, 66_666, 100_000, 133_333, 200_000, 300_000, 400_000)
        assertArrayEquals(longArrayOf(0, 33_333, 66_667, 100_000, 200_000), timeline.frameTimes(frames))
        assertEquals(ResultTime(100_000), timeline.resultAt(SourceTime(200_000)))
        assertNull(timeline.resultAt(SourceTime(0)))
        assertNull(timeline.resultAt(SourceTime(133_333)))
        assertNull(timeline.resultAt(SourceTime(400_000)))
        assertEquals(SourceTime(200_000), timeline.sourceAt(ResultTime(100_000)))
        assertEquals(300_000L, timeline.duration.us)
    }

    @Test
    fun `touching spans map their shared boundary to the later span`() {
        val timeline = ResultTimeline(
            listOf(
                TimelineSpan(sourceSpan(0, 10), result(0), Rate.NORMAL),
                TimelineSpan(sourceSpan(10, 20), result(10), Rate.NORMAL),
            ),
        )
        assertEquals(ResultTime(10), timeline.resultAt(SourceTime(10)))
    }

    @Test
    fun `a thirty fps cap uses exact timestamp slots on rounded timestamps`() {
        val source = longArrayOf(0, 16_667, 33_333, 50_000, 66_667, 83_333, 100_000)
        val timeline = timeline(sourceSpan(0, 100_001))
        assertArrayEquals(longArrayOf(0, 50_000, 66_667, 100_000), timeline.frameTimes(source, cap = 30))
    }

    @Test
    fun `a twenty four fps cap drops whole slots without inventing frames`() {
        val sixtyFps = longArrayOf(
            0,
            16_667,
            33_333,
            50_000,
            66_667,
            83_333,
            100_000,
            116_667,
            133_333,
            150_000,
            166_667,
        )
        val sixtyTimeline = timeline(sourceSpan(0, 166_668))
        assertArrayEquals(longArrayOf(0, 50_000, 100_000, 133_333, 166_667), sixtyTimeline.frameTimes(sixtyFps, 24))
        val thirtyFps = longArrayOf(0, 33_333, 66_667, 100_000, 133_333, 166_667, 200_000)
        val thirtyTimeline = timeline(sourceSpan(0, 200_001))
        assertArrayEquals(longArrayOf(0, 66_667, 100_000, 133_333, 166_667), thirtyTimeline.frameTimes(thirtyFps, 24))
    }

    @Test
    fun `a frame rate cap uses the unbiased floor at and near slot boundaries`() {
        val timeline = timeline(sourceSpan(0, 1_000_001))
        assertArrayEquals(longArrayOf(0, 1_000_000), timeline.frameTimes(longArrayOf(0, 999_999, 1_000_000), cap = 1))
    }

    @Test
    fun `a source inside a removed section maps to the nearest kept result boundary`() {
        val timeline = timeline(sourceSpan(0, 100), sourceSpan(200, 300))
        assertEquals(ResultTime(100), timeline.nearestResultAt(SourceTime(140)))
        assertEquals(ResultTime(100), timeline.nearestResultAt(SourceTime(160)))
        assertEquals(ResultTime(150), timeline.nearestResultAt(SourceTime(250)))
    }

    @Test
    fun `random cuts map like the cut plan inside kept spans`() {
        val random = Random(8)
        repeat(200) {
            val frameUs = 33_333L
            val times = LongArray(60) { it * frameUs }
            val cuts = randomCuts(random, times, durationUs = 60 * frameUs)
            val plan = CutPlan.from(cuts)
            val timeline = ResultTimeline.of(plan)
            val probes = times.map { it + random.nextLong(-1, 2) }.filter { it >= 0 } + cuts.duration.us
            for (timeUs in probes) {
                val source = SourceTime(timeUs)
                val expected = if (plan.spans.any { SourceTime(timeUs) in it }) plan.resultAt(source) else null
                assertEquals(expected, timeline.resultAt(source))
            }
            val kept = times.filter { time -> plan.spans.any { SourceTime(time) in it } }
            assertArrayEquals(kept.map { plan.resultAt(SourceTime(it)).us }.toLongArray(), timeline.frameTimes(times))
        }
    }

    @Test
    fun `whole and part rates produce exact span durations and mappings`() {
        val cuts = VideoCuts(duration(900_000), splits = listOf(source(300_000), source(600_000)))
        val rates = mapOf(
            sourceSpan(0, 300_000) to Rate(50),
            sourceSpan(300_000, 600_000) to Rate(200),
            sourceSpan(600_000, 900_000) to Rate(400),
        )
        val timeline = ResultTimeline.of(cuts, rates)
        assertEquals(listOf(600_000L, 150_000L, 75_000L), timeline.spans.map { it.resultDuration.us })
        assertEquals(825_000L, timeline.duration.us)
        assertEquals(ResultTime(600_000), timeline.resultAt(SourceTime(300_000)))
        assertEquals(ResultTime(675_000), timeline.resultAt(SourceTime(450_000)))
        assertEquals(ResultTime(750_000), timeline.resultAt(SourceTime(600_000)))
        assertEquals(SourceTime(450_000), timeline.sourceAt(ResultTime(675_000)))
        assertEquals(SourceTime(900_000), timeline.sourceAt(ResultTime(825_000)))
        assertEquals(resultSpan(600_000, 750_000), timeline.resultInterval(sourceSpan(300_000, 600_000)))
    }

    @Test
    fun `review entry return and restoration use rate aware mappings`() {
        val timeline =
            ResultTimeline(listOf(TimelineSpan(sourceSpan(0, 1_000_000), resultStart = result(0), Rate(200))))
        val restoredResult = timeline.nearestResultAt(SourceTime(400_000))
        assertEquals(ResultTime(200_000), restoredResult)
        assertEquals(SourceTime(400_000), timeline.reviewSourceAt(restoredResult))
        assertEquals(SourceTime(999_999), timeline.reviewSourceAt(ResultTime(500_000)))
    }

    @Test
    fun `adjacent parts with the same rate coalesce without mixing other rates`() {
        val cuts = VideoCuts(duration(600_000), splits = listOf(source(200_000), source(400_000)))
        val rates = mapOf(
            sourceSpan(0, 200_000) to Rate(200),
            sourceSpan(200_000, 400_000) to Rate(200),
            sourceSpan(400_000, 600_000) to Rate(100),
        )
        val timeline = ResultTimeline.of(cuts, rates)
        assertEquals(2, timeline.spans.size)
        assertEquals(sourceSpan(0, 400_000), timeline.spans.first().source)
        assertEquals(200_000L, timeline.spans.first().resultDuration.us)
        assertEquals(400_000L, timeline.duration.us)
    }

    @Test
    fun `slowed frames are all retained at their exact times`() {
        val timeline = ResultTimeline(listOf(TimelineSpan(sourceSpan(0, 200_000), result(0), Rate(50))))
        val source = longArrayOf(0, 33_333, 66_667, 100_000, 133_333, 166_667)
        assertArrayEquals(longArrayOf(0, 66_666, 133_334, 200_000, 266_666, 333_334), timeline.frameTimes(source))
    }

    @Test
    fun `faster frames use the nominal rate slot rule`() {
        val source = longArrayOf(0, 33_333, 66_667, 100_000, 133_333, 166_667, 200_000)
        val twice = ResultTimeline(listOf(TimelineSpan(sourceSpan(0, 233_334), result(0), Rate(200))))
        val fourTimes = ResultTimeline(listOf(TimelineSpan(sourceSpan(0, 233_334), result(0), Rate(400))))
        assertArrayEquals(longArrayOf(0, 50_000, 83_333, 100_000), twice.frameTimes(source))
        assertArrayEquals(longArrayOf(0, 41_666), fourTimes.frameTimes(source))
    }

    @Test
    fun `a cap also applies at normal speed and to variable source times`() {
        val timeline = ResultTimeline(listOf(TimelineSpan(sourceSpan(0, 500_000), result(0), Rate.NORMAL)))
        assertArrayEquals(
            longArrayOf(0, 100_000, 250_000, 300_000, 450_000),
            timeline.frameTimes(longArrayOf(0, 20_000, 99_999, 100_000, 250_000, 300_000, 450_000), cap = 10),
        )
    }

    @Test
    fun `the nominal rate counts only the frames of the kept spans`() {
        val frames = FrameIndex.of(LongArray(50) { it * 40_000L })
        val kept = CutPlan(listOf(sourceSpan(0, 400_000), sourceSpan(800_000, 1_200_000)))
        assertEquals(FrameRate(25), frames.nominalRate(over = kept))
    }

    private fun randomCuts(random: Random, times: LongArray, durationUs: Long): VideoCuts {
        val splits = times.drop(1).filter { random.nextInt(4) == 0 }
        val cuts = VideoCuts(duration(durationUs), splits = splits.map(::source))
        val drawn = cuts.sections.filter { random.nextBoolean() }
        val frames = FrameIndex.of(times)
        val removed = drawn.fold(cuts) { next, section ->
            when (val removal = next.remove(section.source, frames)) {
                is RemoveResult.Removed -> removal.cuts
                is RemoveResult.Blocked -> next
            }
        }
        val start = times[random.nextInt(times.size / 2)]
        val end = times[times.size / 2 + random.nextInt(times.size / 2)]
        return when (val trimmed = removed.trim(source(start), source(end), frames)) {
            is TrimResult.Trimmed -> trimmed.cuts
            is TrimResult.Blocked -> removed
        }
    }
}
