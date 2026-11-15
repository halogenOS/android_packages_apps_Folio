// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimeInterval
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.SdrConversion

data class GraphSegment<T : TimePoint<T>>(val span: TimeInterval<T>, val passes: List<PixelPass>)

data class VideoGraphSpec(
    val segments: List<GraphSegment<ResultTime>>,
    val geometry: OutputGeometry,
    val sourceSegments: List<GraphSegment<SourceTime>> = emptyList(),
    val sdrConversion: SdrConversion = SdrConversion.NONE,
) {
    init {
        require(segments.isNotEmpty() && segments.coverFromStart()) { "Result segments follow each other from zero" }
        require(sourceSegments.isEmpty() || sourceSegments.coverFromStart()) {
            "Source segments follow each other from zero"
        }
    }

    val pixelIdentity: Boolean get() = (segments + sourceSegments).all { it.passes.isEmpty() }
}

private fun <T : TimePoint<T>> List<GraphSegment<T>>.coverFromStart(): Boolean =
    first().span.start.us == 0L && zipWithNext().all { (earlier, later) -> earlier.span.end == later.span.start }

data class RenderPlan<out T : PlanTarget>(
    val timeline: ResultTimeline,
    val video: VideoGraphSpec,
    val audio: AudioGraphSpec?,
    val target: T,
) {
    init {
        require(video.segments.last().span.end == timeline.end) { "The video graph covers the result" }
    }
}
