// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimeInterval
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.geometry.Framing
import org.halogenos.apps.folio.edit.output.ExportFraming
import org.halogenos.apps.folio.edit.output.FrameAlignment
import org.halogenos.apps.folio.edit.output.FramedOutput
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.plan.AudioGraphDraft
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.plan.OriginalLane
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.RateChange
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.conversionWhenRendered

class RenderPlanner(document: VideoDocument, private val facts: SourceFacts, registry: ModuleRegistry) : ExportFraming {
    private val rates = document.cuts.keptSections.associate { section ->
        val change = registry.rate?.rateChange(document.modules, EditScope.Part(section.source))
        section.source to (change ?: RateChange.NONE)
    }
    private val timeline = ResultTimeline.of(document.cuts, rates.mapValues { it.value.rate })
    private val layers = registry.modules.map { ModuleLayer.of(it, document, PlanContext(facts, timeline)) }
    private val framing = layers.map(ModuleLayer::whole).flatMap(Contribution::framing)
        .fold(Framing()) { framing, edit -> edit.applyTo(framing) }
    private val sourceRange = SourceInterval(SourceTime.START, document.cuts.sourceEnd)
    private val stretches = document.cuts.keptSections.mapNotNull { section ->
        val change = rates.getValue(section.source)
        timeline.resultInterval(section.visible)
            ?.takeIf { change.rate != Rate.NORMAL }
            ?.let { AudioProcessorSpec.Stretch(change.rate, change.keepsPitch, it) }
    }
    private val modulesRender by lazy {
        val shown = layers.segments(timeline.whole, emptyList(), ModuleLayer::shownParts)
        (shown + layers.segments(sourceRange, emptyList(), ModuleLayer::sourceParts)).any { it.passes.isNotEmpty() }
    }

    override fun framed(shortSide: ShortSide?, alignment: FrameAlignment): FramedOutput {
        val geometry = OutputGeometry.resolve(facts.video, framing, shortSide, alignment)
        val reshapes = framing.needsGeometryPass(facts.video, shortSide) || framing.canvas != null
        return FramedOutput(geometry, rendersPixels = modulesRender || reshapes || geometry.frame != facts.video.size)
    }

    fun <T : PlanTarget> plan(target: T, loudness: LoudnessLookup): RenderPlan<T> {
        val framed = framed(target.shortSide, target.alignment)
        val geometry = framed.geometry
        val spatial = framing.passes(facts.video, target, geometry)
        val conversion = if (framed.rendersPixels) facts.video.conversionWhenRendered else SdrConversion.NONE
        val toneMap =
            listOfNotNull(ToneMapPass(facts.video.color.transfer).takeIf { conversion == SdrConversion.HDR_TONE_MAP })
        val video = VideoGraphSpec(
            segments = layers.segments(timeline.whole, spatial, ModuleLayer::shownParts).startingWith(toneMap),
            geometry = geometry,
            sourceSegments = layers.segments(sourceRange, spatial, ModuleLayer::sourceParts).startingWith(toneMap),
            sdrConversion = conversion,
        )
        val original = OriginalLane(stretches + layers.flatMap(ModuleLayer::audio))
        val contributions = layers.flatMap(ModuleLayer::contributions)
        val audio = audioGraph(contributions, original.takeIf { facts.hasAudio }, loudness)
        return RenderPlan(timeline, video, audio, target)
    }

    private fun audioGraph(
        contributions: List<Contribution>,
        original: OriginalLane?,
        loudness: LoudnessLookup,
    ): AudioGraphSpec? {
        val start: AudioGraphDraft? = AudioGraphDraft(original)
        val lanes = contributions.flatMap(Contribution::audioGraph)
            .fold(start) { draft, edit -> draft?.let(edit::applyTo) }
        val graph = lanes?.graph ?: return null
        val master = contributions.flatMap(Contribution::master).map { it.resolve(graph, timeline, loudness) }
        return graph.copy(master = master)
    }
}

private fun Framing.needsGeometryPass(video: TrackFormat.Video, shortSide: ShortSide?) =
    !OutputGeometry.rotatesByHintOnly(this, shortSide) &&
        (operations.isNotEmpty() || canvas != null || video.displaySize != video.size)

private fun Framing.passes(video: TrackFormat.Video, target: PlanTarget, geometry: OutputGeometry) =
    buildList {
        if (needsGeometryPass(video, target.shortSide)) add(geometryPass(video, operations))
        canvas?.let { add(CanvasPass(it.placedIn(geometry.content, geometry.frame), geometry.frame)) }
        addAll(resamplePasses(lastOrNull()?.size ?: video.size, geometry.frame, target.upscale))
    }

private fun <T : TimePoint<T>> List<ModuleLayer>.segments(
    whole: TimeInterval<T>,
    spatial: List<PixelPass>,
    partsOf: (ModuleLayer) -> List<PartContribution<T>>,
): List<GraphSegment<T>> {
    val partBounds = flatMap { layer -> partsOf(layer).flatMap { listOf(it.span.start, it.span.end) } }
    val bounds = (partBounds + whole.start + whole.end).distinct().sorted()
    val segments = bounds.zipWithNext { start, end ->
        val passes = flatMap { it.passesAt(start, partsOf(it)) } + spatial
        GraphSegment(TimeInterval(start, end), passes.sortedBy { it.stage.rank }.fused())
    }
    return buildList {
        for (segment in segments) {
            val last = lastOrNull()
            if (last?.passes == segment.passes) {
                set(lastIndex, last.copy(span = TimeInterval(last.span.start, segment.span.end)))
            } else {
                add(segment)
            }
        }
    }
}

private fun <T : TimePoint<T>> List<GraphSegment<T>>.startingWith(passes: List<PixelPass>) =
    map { it.copy(passes = passes + it.passes) }

private fun List<PixelPass>.fused(): List<PixelPass> = buildList {
    for (pass in this@fused) {
        val fused = lastOrNull()?.takeIf { it.stage == pass.stage && it.size == pass.size }?.fusedWith(pass)
        if (fused != null) set(lastIndex, fused) else add(pass)
    }
}
