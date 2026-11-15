// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.lanes

import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.ResultTimeline

internal interface SourceAxis {
    val widthPx: Float
    val visibleRange: SourceInterval

    fun xAt(time: SourceTime): Float

    fun timeAt(xPx: Float): SourceTime

    fun clip(interval: SourceInterval): SourceInterval?
}

internal class StripLaneAxis(
    private val sourceAxis: SourceAxis,
    val resultTimeline: ResultTimeline,
    val playheadX: () -> Float? = { null },
) {
    val widthPx: Float get() = sourceAxis.widthPx

    val resultEnd: ResultTime get() = resultTimeline.end

    fun xAt(time: SourceTime): Float = sourceAxis.xAt(time)

    fun xAtResult(time: ResultTime): Float = xAt(resultTimeline.sourceAt(time))

    fun timeAt(xPx: Float): SourceTime = sourceAxis.timeAt(xPx)

    fun resultTimeDragged(from: ResultTime, distancePx: Float): ResultTime =
        resultTimeline.nearestResultAt(timeAt(xAtResult(from) + distancePx))

    fun sourceSpansOf(result: ResultInterval): List<SourceInterval> = resultTimeline.spans.mapNotNull { span ->
        span.result.intersection(result)?.let { shared ->
            val start = span.sourceAt(shared.start)
            val end = span.sourceAt(shared.end)
            if (end > start) SourceInterval(start, end) else null
        }
    }

    fun clip(interval: SourceInterval): SourceInterval? = sourceAxis.clip(interval)
}
