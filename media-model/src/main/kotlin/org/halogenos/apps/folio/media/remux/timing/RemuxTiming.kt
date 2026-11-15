// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.remux.timing

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.TimelineSpan

data class RemuxSample(val source: SourceTime, val result: ResultTime, val sync: Boolean)

object RemuxTiming {
    fun bySpan(timeline: ResultTimeline, samples: TrackSamples): List<List<RemuxSample>> {
        val copied = timeline.spans.map { mutableListOf<RemuxSample>() }
        val syncTimes = samples.syncTimes.toHashSet()
        for (timeUs in samples.times) {
            val index = timeline.spanIndexOf(timeUs) ?: continue
            val source = SourceTime(timeUs)
            copied[index] += RemuxSample(source, timeline.spans[index].resultAt(source), timeUs in syncTimes)
        }
        return copied
    }

    fun retainedBytes(timeline: ResultTimeline, samples: TrackSamples): Long {
        require(samples.sizes.size == samples.times.size) { "Retained bytes need the size of every sample" }
        return samples.times.indices.fold(0L) { total, index ->
            if (timeline.spanIndexOf(samples.times[index]) == null) {
                total
            } else {
                Math.addExact(total, samples.sizes[index].toLong())
            }
        }
    }

    fun hasLeadingPictures(timeline: ResultTimeline, samples: TrackSamples): Boolean {
        val starts = timeline.spans.mapTo(HashSet()) { it.source.start.us }
        val sync = samples.syncTimes.toHashSet()
        var start: Long? = null
        for (timeUs in samples.times) {
            if (timeUs in sync) {
                start = timeUs.takeIf { it in starts }
            } else if (start != null && timeUs < start) {
                return true
            }
        }
        return false
    }

    fun maxReorderDistance(decodeOrderTimesUs: List<Long>): Int =
        decodeOrderTimesUs.withIndex()
            .sortedBy { it.value }
            .mapIndexed { presentationIndex, sample -> presentationIndex - sample.index }
            .maxOrNull()
            ?.coerceAtLeast(0)
            ?: 0
}

internal fun ResultTimeline.spanIndexOf(timeUs: Long): Int? {
    val found = spans.binarySearch { it.source.start.us.compareTo(timeUs) }
    val index = if (found >= 0) found else -found - 2
    return index.takeIf { spans.getOrNull(it)?.covers(timeUs) == true }
}

private fun TimelineSpan.covers(timeUs: Long): Boolean = timeUs >= source.start.us && timeUs < source.end.us
