// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.OriginalLane
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage
import org.halogenos.apps.folio.edit.render.GraphSegment
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.render.resamplePasses
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.graph.GraphPass
import org.halogenos.apps.folio.gpu.graph.editPassRenderings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPlanTest {
    private val kept = keep(span(0, 1_000))
    private val positions = PlanPositions.Source(kept)
    private val source = PixelSize(1920, 1080)
    private val output = PixelSize(1280, 720)
    private val exportPasses = resamplePasses(source, output, UpscaleFilter.STANDARD)

    private fun plan(passes: List<PixelPass> = exportPasses, audio: AudioGraphSpec? = null): RenderPlan<*> {
        val whole = GraphSegment(kept.timeline.whole, passes)
        val geometry = OutputGeometry(output, Rotation.DEGREES_0)
        return RenderPlan(kept.timeline, VideoGraphSpec(listOf(whole), geometry), audio, PlanTarget.Preview)
    }

    private fun preview(plan: RenderPlan<*> = plan()) = PreviewPlan.of(positions, plan, editPassRenderings)

    private fun List<GraphPass>.drawn() = map { it.program to it.size }

    private fun rendered(passes: List<PixelPass>, input: PixelSize) =
        editPassRenderings.passesFor(passes, input).drawn()

    private fun PreviewPlan<SourceTime>.passesAt(input: PixelSize, output: PixelSize) =
        graphPasses(input, output, SourceTime.START, ResultTime.START)

    private fun ramp(end: Gain) = AudioProcessorSpec.Ramp(kept.timeline.whole, GainRamp(Gain.UNITY, end))

    private val added = AddedLane(
        InputRef(ContentUri("content://audio/1"), size = null, modified = null, name = "Tone", digest = null),
        trimStart = MediaDuration.ZERO,
        trimEnd = MediaDuration(1_000),
        offset = ResultTime.START,
        loop = false,
        processors = emptyList(),
    )

    @Test
    fun `a new plan of the same cut keeps the positions and takes its graphs`() {
        val audio = AudioGraphSpec(OriginalLane(emptyList()), added = null, master = listOf(ramp(Gain.SILENT)))
        val plan = plan(audio = audio)
        val following = preview().following(plan)
        assertSame(positions, following.positions)
        assertEquals(audio, following.audio)
        assertEquals(plan.video, following.video)
        val result = PlanPositions.Result(kept)
        assertSame(result, following.withPositions(result).positions)
    }

    @Test
    fun `the preview keeps the export resampling before fitting to the view`() {
        val preview = preview()
        val fullSize = preview.passesAt(source, output)
        val smaller = PixelSize(640, 360)
        assertEquals(rendered(exportPasses, source), fullSize.drawn())
        assertSame(fullSize, preview.passesAt(source, output))
        assertEquals(
            rendered(exportPasses + resamplePasses(output, smaller, UpscaleFilter.STANDARD), source),
            preview.passesAt(source, smaller).drawn(),
        )
    }

    @Test
    fun `frames decoded at the output size are not resampled again`() {
        val fitted = PixelSize(640, 360)
        val preview = preview(plan(passes = emptyList()))
        assertTrue(preview.passesAt(fitted, fitted).isEmpty())
        assertEquals(
            rendered(resamplePasses(fitted, PixelSize(320, 180), UpscaleFilter.STANDARD), fitted),
            preview.passesAt(fitted, PixelSize(320, 180)).drawn(),
        )
    }

    private data object UndrawnPass : PixelPass {
        override val stage: PixelStage get() = PixelStage.COLOR
    }

    @Test
    fun `a pass without a rendering fails before anything is presented`() {
        assertThrows(IllegalArgumentException::class.java) { preview(plan(passes = listOf(UndrawnPass))) }
    }

    @Test
    fun `a video change is not audio only`() {
        val current = preview()
        assertTrue(current.changeTo(preview(plan(passes = emptyList()))) is PlanChange.Presented)
    }

    @Test
    fun `an audio change alone is applied in place`() {
        val louder = AudioGraphSpec(OriginalLane(emptyList()), added = null)
        val quieter = louder.copy(master = listOf(ramp(Gain.SILENT)))
        val change = preview(plan(audio = louder)).changeTo(preview(plan(audio = quieter)))
        assertEquals(PlanChange.AudioOnly(quieter), change)
    }

    @Test
    fun `an added lane that moves replaces the graph`() {
        val graph = AudioGraphSpec(OriginalLane(emptyList()), added)
        val current = preview(plan(audio = graph))
        val quieter = graph.copy(master = listOf(ramp(Gain.SILENT)))
        val moved = graph.copy(added = added.copy(offset = ResultTime(500)))
        assertEquals(PlanChange.AudioOnly(quieter), current.changeTo(preview(plan(audio = quieter))))
        assertTrue(current.changeTo(preview(plan(audio = moved))) is PlanChange.Presented)
    }

    @Test
    fun `a stretch of the original lane replaces the graph`() {
        val graph = AudioGraphSpec(OriginalLane(emptyList()), added = null)
        val stretch = AudioProcessorSpec.Stretch(
            Rate(200),
            keepsPitch = true,
            span = ResultInterval(ResultTime.START, ResultTime(500)),
        )
        val stretched = graph.copy(original = OriginalLane(listOf(stretch)))
        assertTrue(preview(plan(audio = graph)).changeTo(preview(plan(audio = stretched))) is PlanChange.Presented)
    }
}
