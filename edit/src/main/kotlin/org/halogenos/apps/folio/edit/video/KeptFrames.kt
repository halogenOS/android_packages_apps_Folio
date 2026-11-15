// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime

class KeptFrames(val source: FrameIndex, val timeline: ResultTimeline, val cap: FrameRate? = null) {
    private val sourceTimes: LongArray
    private val resultTimes: LongArray
    private val joins: IntArray

    init {
        val kept = timeline.keptFrames(source, cap)
        require(kept.isNotEmpty()) { "The kept spans hold no frame" }
        sourceTimes = LongArray(kept.size) { kept[it].source.us }
        resultTimes = LongArray(kept.size) { kept[it].result.us }
        joins = joinsIn(timeline.plan, sourceTimes)
    }

    val count: Int get() = sourceTimes.size

    val frames: FrameIndex by lazy {
        FrameIndex.of(sourceTimes, syncTimes = source.keyframes(SourceTime.START, source.last.time).toMicroseconds())
    }

    fun sourceTime(kept: Int): SourceTime = SourceTime(sourceTimes[kept])

    fun sourceFrame(kept: Int): Frame = source.at(sourceTime(kept))

    fun resultTime(kept: Int): ResultTime = ResultTime(resultTimes[kept])

    fun keptAt(time: SourceTime): Int? = sourceTimes.binarySearch(time.us).takeIf { it >= 0 }

    fun firstFrom(time: SourceTime): Int? = sourceTimes.ceilingIndex(time.us).takeIf { it < count }

    fun atOrAfter(time: ResultTime): Int? = resultTimes.ceilingIndex(time.us).takeIf { it < count }

    fun shownAt(time: ResultTime): Int =
        resultTimes.binarySearch(time.us).let { if (it >= 0) it else maxOf(-it - 2, 0) }

    fun playStart(time: SourceTime): Int = firstFrom(time)?.takeIf { it < count - 1 } ?: 0

    fun joinAfter(kept: Int): Int? = joins.getOrNull(joins.ceilingIndex(kept + 1))

    private companion object {
        fun joinsIn(plan: CutPlan, times: LongArray): IntArray {
            var span = 0
            return times.indices.filter { kept ->
                val earlier = span
                while (SourceTime(times[kept]) !in plan.spans[span]) span++
                kept > 0 && span != earlier
            }.toIntArray()
        }

        fun List<SourceTime>.toMicroseconds(): LongArray = LongArray(size) { this[it].us }

        fun LongArray.ceilingIndex(value: Long): Int = binarySearch(value).let { if (it >= 0) it else -it - 1 }

        fun IntArray.ceilingIndex(value: Int): Int = binarySearch(value).let { if (it >= 0) it else -it - 1 }
    }
}

data class KeptFrame(val source: SourceTime, val result: ResultTime)

fun ResultTimeline.keptFrames(frames: FrameIndex, requestedCap: FrameRate?): List<KeptFrame> {
    val kept = spans.flatMap { span -> frames.timesIn(span.source).map { KeptFrame(it, span.resultAt(it)) }.toList() }
    val cap = frameCap(frames, requestedCap) ?: return kept
    var previousSlot = Long.MIN_VALUE
    return kept.filter { frame ->
        val slot = cap.slot(frame.result)
        (slot > previousSlot).also { if (it) previousSlot = slot }
    }
}
