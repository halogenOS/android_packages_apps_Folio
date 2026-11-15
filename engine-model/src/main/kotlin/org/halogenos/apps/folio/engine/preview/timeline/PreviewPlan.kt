// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.render.frameRateCap
import org.halogenos.apps.folio.edit.render.passesAt
import org.halogenos.apps.folio.edit.render.resamplePasses
import org.halogenos.apps.folio.gpu.graph.GraphPass
import org.halogenos.apps.folio.gpu.graph.PassRenderings

sealed interface PlanChange {
    data class AudioOnly(val graph: AudioGraphSpec?) : PlanChange

    data class Presented(val timeline: Boolean, val geometry: Boolean) : PlanChange
}

class PreviewPlan<T : TimePoint<T>> private constructor(
    val positions: PlanPositions<T>,
    val video: VideoGraphSpec,
    val audio: AudioGraphSpec?,
    private val renderings: PassRenderings,
) {
    private data class GraphKey(
        val planned: List<PixelPass>,
        val input: PixelSize,
        val output: PixelSize,
        val adapt: (PixelPass) -> PixelPass,
    )

    private class DrawnGraph(val key: GraphKey, val passes: List<GraphPass>)

    @Volatile private var drawn: DrawnGraph? = null

    fun following(plan: RenderPlan<*>): PreviewPlan<T> = of(positions, plan, renderings)

    fun <U : TimePoint<U>> withPositions(next: PlanPositions<U>): PreviewPlan<U> =
        PreviewPlan(next, video, audio, renderings)

    fun graphPasses(
        input: PixelSize,
        output: PixelSize,
        source: SourceTime,
        result: ResultTime,
        adapt: (PixelPass) -> PixelPass = { it },
    ): List<GraphPass> {
        val key = GraphKey(video.passesAt(source, result), input, output, adapt)
        drawn?.takeIf { it.key == key }?.let { return it.passes }
        val planned = key.planned.map(adapt)
        val exported = planned.fold(input) { size, pass -> pass.size ?: size }
        val fitted = planned + resamplePasses(exported, output, UpscaleFilter.STANDARD)
        return renderings.passesFor(fitted, input).also { drawn = DrawnGraph(key, it) }
    }

    fun changeTo(next: PreviewPlan<*>): PlanChange {
        val timeline = next.positions !== positions
        if (!timeline && next.video == video && audio.placedLike(next.audio)) return PlanChange.AudioOnly(next.audio)
        return PlanChange.Presented(timeline = timeline, geometry = next.video.geometry != video.geometry)
    }

    companion object {
        fun <T : TimePoint<T>> of(
            positions: PlanPositions<T>,
            plan: RenderPlan<*>,
            renderings: PassRenderings,
        ): PreviewPlan<T> {
            val planned = plan.video.segments.flatMap { it.passes } + plan.video.sourceSegments.flatMap { it.passes }
            planned.forEach { pass -> require(pass in renderings) { "No rendering draws ${pass::class.simpleName}" } }
            val following = positions.following(plan.timeline, plan.target.frameRateCap)
            return PreviewPlan(following, plan.video, plan.audio, renderings)
        }
    }
}

private fun AudioGraphSpec?.placedLike(other: AudioGraphSpec?): Boolean =
    if (this == null || other == null) {
        this == other
    } else {
        original?.processors?.stretches == other.original?.processors?.stretches && added.placedLike(other.added)
    }

private fun AddedLane?.placedLike(other: AddedLane?): Boolean =
    if (this == null || other == null) {
        this == other
    } else {
        copy(processors = processors.stretches) == other.copy(processors = other.processors.stretches)
    }

private val List<AudioProcessorSpec>.stretches: List<AudioProcessorSpec.Stretch>
    get() = filterIsInstance<AudioProcessorSpec.Stretch>()
