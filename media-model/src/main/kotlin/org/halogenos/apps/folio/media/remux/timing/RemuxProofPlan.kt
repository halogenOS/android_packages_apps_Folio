// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.remux.timing

import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.media.container.mp4.MuxerClock

data class RemuxProofSpan(
    val startUs: Long,
    val contextStartUs: Long,
    val inputEndUs: Long,
    val expectedTimesUs: List<Long>,
)

val List<RemuxProofSpan>.decodedFrames: Long get() = sumOf { DECODES_PER_PROOF * it.expectedTimesUs.size }

private const val DECODES_PER_PROOF = 2L

object RemuxProofPlan {
    private class ProvedSpan(val startUs: Long, val endUs: Long, val expectedTimesUs: List<Long>)

    fun source(timeline: ResultTimeline, samples: TrackSamples): List<RemuxProofSpan> {
        val copied = RemuxTiming.bySpan(timeline, samples)
        val spans = timeline.spans.mapIndexed { index, span ->
            ProvedSpan(span.source.start.us, span.source.end.us, copied[index].map { it.source.us })
        }
        return create(spans, samples.syncTimes, RemuxTiming.maxReorderDistance(samples.times))
    }

    fun result(timeline: ResultTimeline, samples: TrackSamples): List<RemuxProofSpan> {
        val copied = RemuxTiming.bySpan(timeline, samples)
        val results = copied.flatten()
        val spans = timeline.spans.mapIndexed { index, span ->
            ProvedSpan(span.resultStart.us, span.resultEnd.us, copied[index].map { it.result.us })
        }
        return create(
            spans,
            results.filter { it.sync }.map { it.result.us },
            RemuxTiming.maxReorderDistance(results.map { it.result.us }),
        )
    }

    fun writtenResult(timeline: ResultTimeline, samples: TrackSamples): List<RemuxProofSpan> {
        val tolerance = MuxerClock.CONTAINER_TOLERANCE_US
        val spans = timeline.spans.map { span ->
            val window = span.resultStart.us - tolerance until span.resultEnd.us - tolerance
            val written = samples.times.filter { it in window }
            ProvedSpan(written.minOrNull() ?: span.resultStart.us, span.resultEnd.us, written)
        }
        return create(spans, samples.syncTimes, RemuxTiming.maxReorderDistance(samples.times))
    }

    fun validationUnits(timeline: ResultTimeline, samples: TrackSamples): Long =
        RemuxTiming.bySpan(timeline, samples).sumOf { it.size }.toLong() + result(timeline, samples).decodedFrames

    private fun create(
        spans: List<ProvedSpan>,
        syncTimesUs: List<Long>,
        maxReorderDistance: Int,
    ): List<RemuxProofSpan> {
        val sync = syncTimesUs.distinct().sorted()
        val decodeWindow = 2 * maxReorderDistance + 1
        return spans.mapNotNull { span ->
            val inputEnd = minOf(sync.firstOrNull { it > span.startUs } ?: span.endUs, span.endUs)
            val expected = span.expectedTimesUs.distinct().sorted().filter { it < inputEnd }.take(decodeWindow)
            if (expected.isEmpty()) return@mapNotNull null
            RemuxProofSpan(
                startUs = span.startUs,
                contextStartUs = sync.lastOrNull { it < span.startUs } ?: span.startUs,
                inputEndUs = inputEnd,
                expectedTimesUs = expected,
            )
        }
    }
}
