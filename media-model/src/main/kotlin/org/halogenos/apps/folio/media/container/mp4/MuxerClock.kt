// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import kotlin.math.abs
import org.halogenos.apps.folio.core.video.MediaDuration

object MuxerClock {
    const val CONTAINER_TOLERANCE_US = 100L
    const val MOVIE_TICK_US = 1_000L
    private const val MPEG4_WRITER_INTERVAL_FUDGE_US = 100L

    fun stores(storedUs: Long, nominalUs: Long, modelledUs: Long): Boolean =
        minOf(abs(storedUs - modelledUs), abs(storedUs - nominalUs)) <= CONTAINER_TOLERANCE_US

    fun sampleTimes(timesUs: List<Long>): List<Long> {
        if (timesUs.isEmpty()) return emptyList()
        val intervals = timesUs.zipWithNext { earlier, later ->
            Math.subtractExact(later, earlier).also { require(it >= 0) { "Sample times run backwards" } }
        }
        val stored = ArrayList<Long>(timesUs.size).apply { add(timesUs.first()) }
        var first = 0
        while (first < intervals.size) {
            var end = first + 1
            var total = intervals[first]
            while (end < intervals.size && abs(intervals[end] - intervals[end - 1]) < MPEG4_WRITER_INTERVAL_FUDGE_US) {
                total = Math.addExact(total, intervals[end])
                end++
            }
            val mean = total / (end - first)
            repeat(end - first) { stored += Math.addExact(stored.last(), mean) }
            first = end
        }
        return stored
    }

    fun terminalTimeUs(presentationEnd: MediaDuration, firstSampleUs: Long): Long =
        Math.addExact(presentationEnd.us, if (firstSampleUs < 0) Math.negateExact(firstSampleUs) else 0L)
}
