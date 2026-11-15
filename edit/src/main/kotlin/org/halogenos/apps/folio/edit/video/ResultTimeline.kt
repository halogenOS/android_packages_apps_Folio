// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime

@Serializable
@JvmInline
value class Rate(val percent: Int) {
    init {
        require(percent in RANGE) { "A rate lies in $RANGE per cent, not $percent" }
    }

    val speedsUp: Boolean get() = percent > NORMAL.percent

    val factor: Double get() = percent.toDouble() / NORMAL.percent

    fun toResult(source: MediaDuration): MediaDuration = source * NORMAL.percent.toLong() / percent.toLong()

    fun toSource(result: MediaDuration): MediaDuration = result * percent.toLong() / NORMAL.percent.toLong()

    companion object {
        val RANGE = 25..400
        val NORMAL = Rate(100)
    }
}

@Serializable
data class TimelineSpan(val source: SourceInterval, val resultStart: ResultTime, val rate: Rate) {
    val resultDuration: MediaDuration get() = rate.toResult(source.duration)

    val resultEnd: ResultTime get() = resultStart + resultDuration

    val result: ResultInterval get() = ResultInterval(resultStart, resultEnd)

    fun resultAt(time: SourceTime): ResultTime = resultStart + rate.toResult(time - source.start)

    fun sourceAt(time: ResultTime): SourceTime = source.start + rate.toSource(time - resultStart)

    fun map(interval: SourceInterval): ResultInterval = ResultInterval(resultAt(interval.start), resultAt(interval.end))
}

@Serializable
data class ResultTimeline(val spans: List<TimelineSpan>) {
    init {
        require(spans.isNotEmpty()) { "A timeline keeps a span" }
        require(spans.first().resultStart == ResultTime.START) { "A timeline starts at the result start" }
        require(spans.zipWithNext().all { (earlier, later) -> earlier.resultEnd == later.resultStart }) {
            "Result spans must follow each other"
        }
        require(spans.zipWithNext().all { (earlier, later) -> earlier.source.end <= later.source.start }) {
            "Source spans must be ordered"
        }
    }

    @Transient
    val plan: CutPlan = CutPlan(spans.map(TimelineSpan::source).joinedWhereTouching())

    val end: ResultTime get() = spans.last().resultEnd

    val duration: MediaDuration get() = end - ResultTime.START

    val whole: ResultInterval get() = ResultInterval(ResultTime.START, end)

    fun resultAt(source: SourceTime): ResultTime? = spanAt(source)?.resultAt(source)

    fun nearestResultAt(source: SourceTime): ResultTime =
        resultAt(source) ?: spans.minBy { it.source.distanceTo(source) }.let { span ->
            span.resultAt(source.coerceIn(span.source.start, span.source.end))
        }

    fun sourceAt(result: ResultTime): SourceTime {
        val clamped = minOf(result, end)
        if (clamped == end) return spans.last().source.end
        val found = spans.binarySearchBy(clamped) { it.resultStart }
        val span = spans[if (found >= 0) found else -found - 2]
        return span.sourceAt(clamped).coerceIn(span.source.start, span.source.end)
    }

    fun reviewSourceAt(result: ResultTime): SourceTime =
        if (result >= end) spans.last().source.end - MediaDuration(1) else sourceAt(result)

    fun resultInterval(source: SourceInterval): ResultInterval? =
        spans.firstOrNull { source in it.source }?.map(source)

    fun frameCap(frames: FrameIndex, requested: FrameRate?): FrameRate? =
        requested ?: frames.nominalRate(plan).takeIf { spans.any { it.rate.speedsUp } }

    fun expectedFrames(frames: FrameIndex, requestedCap: FrameRate?): List<ResultTime> =
        keptFrames(frames, requestedCap).map(KeptFrame::result)

    private fun spanAt(source: SourceTime): TimelineSpan? {
        val found = spans.binarySearchBy(source) { it.source.start }
        return spans.getOrNull(if (found >= 0) found else -found - 2)?.takeIf { source in it.source }
    }

    companion object {
        fun of(plan: CutPlan): ResultTimeline =
            ResultTimeline(plan.spans.map { TimelineSpan(it, ResultTime.START, Rate.NORMAL) }.withResultStarts())

        fun of(cuts: VideoCuts, rates: Map<SourceInterval, Rate> = emptyMap()): ResultTimeline {
            val spans = cuts.keptSections.fold(mutableListOf<TimelineSpan>()) { spans, section ->
                val rate = rates[section.source] ?: Rate.NORMAL
                val last = spans.lastOrNull()
                if (last?.rate == rate && last.source.end == section.visible.start) {
                    spans[spans.lastIndex] = last.copy(source = SourceInterval(last.source.start, section.visible.end))
                } else {
                    spans += TimelineSpan(section.visible, ResultTime.START, rate)
                }
                spans
            }
            return ResultTimeline(spans.withResultStarts())
        }
    }
}

private fun List<TimelineSpan>.withResultStarts(): List<TimelineSpan> {
    var resultStart = ResultTime.START
    return map { span -> span.copy(resultStart = resultStart).also { resultStart = it.resultEnd } }
}

private fun SourceInterval.distanceTo(time: SourceTime): MediaDuration =
    when {
        time < start -> start - time
        time >= end -> time - end + MediaDuration(1)
        else -> MediaDuration.ZERO
    }
