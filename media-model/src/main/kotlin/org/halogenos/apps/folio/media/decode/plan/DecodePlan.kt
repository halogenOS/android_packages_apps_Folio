// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.plan

import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.video.CutPlan

data class DecodeRange(val syncUs: Long?, val discarded: Int, val retained: Int) {
    init {
        require(discarded >= 0 && retained > 0) { "A decode range retains frames: $discarded, $retained" }
    }

    val outputs: Int get() = discarded + retained
}

sealed interface DecodePlan {
    data class Ranges(val ranges: List<DecodeRange>) : DecodePlan

    data object Full : DecodePlan

    companion object {
        fun of(samples: TrackSamples, cut: CutPlan): DecodePlan =
            from(samples.times.toLongArray(), samples.syncTimes.toLongArray(), cut)

        fun from(decodeOrderTimesUs: LongArray, syncTimesUs: LongArray, cut: CutPlan): DecodePlan {
            val times = decodeOrderTimesUs
            val sorted = times.sortedArray()
            if (syncTimesUs.any { sorted.binarySearch(it) < 0 }) return Full
            val starts = cleanStarts(times, syncTimesUs.sortedArray())
            val startTimes = LongArray(starts.size) { times[starts[it]] }
            val order = times.indices.sortedBy { times[it] }
            val ranges = mutableListOf<DecodeRange>()
            var pending: PendingRange? = null
            var position = 0
            for (span in cut.spans) {
                while (position < order.size && times[order[position]] < span.start.us) position++
                val first = position
                var lastDecoded = -1
                while (position < order.size && times[order[position]] < span.end.us) {
                    lastDecoded = maxOf(lastDecoded, order[position])
                    position++
                }
                if (position == first) continue
                val found = startTimes.binarySearch(times[order[first]])
                val start = starts.getOrNull(if (found >= 0) found else -found - 2)
                val current = pending
                if (current != null && (start ?: 0) <= current.lastDecoded + 1) {
                    current.retained += position - first
                    current.lastPosition = position - 1
                    current.lastDecoded = maxOf(current.lastDecoded, lastDecoded)
                } else {
                    current?.let { ranges += it.range(times) }
                    pending = PendingRange(start, position - first, lastPosition = position - 1, lastDecoded)
                }
            }
            pending?.let { ranges += it.range(times) }
            return Ranges(ranges)
        }

        private fun cleanStarts(times: LongArray, syncTimes: LongArray): List<Int> {
            val laterMinimum = LongArray(times.size + 1).apply { this[times.size] = Long.MAX_VALUE }
            for (index in times.indices.reversed()) laterMinimum[index] = minOf(times[index], laterMinimum[index + 1])
            val starts = mutableListOf<Int>()
            var earlierMaximum = Long.MIN_VALUE
            for ((index, time) in times.withIndex()) {
                val sync = syncTimes.binarySearch(time) >= 0
                if (sync && earlierMaximum < time && time < laterMinimum[index + 1]) starts += index
                earlierMaximum = maxOf(earlierMaximum, time)
            }
            return starts
        }
    }
}

private class PendingRange(val start: Int?, var retained: Int, var lastPosition: Int, var lastDecoded: Int) {
    fun range(times: LongArray) = DecodeRange(
        syncUs = start?.let(times::get),
        discarded = lastPosition + 1 - (start ?: 0) - retained,
        retained = retained,
    )
}
