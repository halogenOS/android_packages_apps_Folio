// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SampleSizes
import org.halogenos.apps.folio.core.video.SampleTimes
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.render.passesAt
import org.halogenos.apps.folio.edit.tools.canvas.CanvasAspect
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.edit.tools.canvas.CanvasState
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.edit.video.SourceTrack
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.gl.FrameGraph
import org.halogenos.apps.folio.gpu.gl.GeneratedTextures
import org.halogenos.apps.folio.gpu.graph.editPassRenderings
import org.halogenos.apps.folio.gpu.testing.RgbInput
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.halogenos.apps.folio.gpu.testing.colors
import org.halogenos.apps.folio.gpu.testing.deviceBudget
import org.halogenos.apps.folio.gpu.testing.get
import org.halogenos.apps.folio.gpu.testing.onGl
import org.halogenos.apps.folio.gpu.testing.rendered
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RED = 0xffff0000.toInt()
private const val GREEN = 0xff00ff00.toInt()
private const val BLUE = 0xff0000ff.toInt()
private const val BLACK = 0xff000000.toInt()

private enum class ShownPasses(val of: (RenderPlan<*>, ResultTime) -> List<PixelPass>) {
    EXPORT({ plan, time -> plan.video.segments.passesAt(time) }),
    PREVIEW({ plan, time -> plan.video.passesAt(SourceTime(time.us), time) }),
}

class GlMarkupTest {
    private val second = MediaDuration.ofSeconds(1)
    private val size = PixelSize(80, 40)
    private val insidePart = ResultTime.START + second + second / 2
    private val facts = threeSecondFacts()
    private val registry = ModuleRegistry(listOf(CanvasModule, MarkupModule))
    private val generated = GeneratedTextures.NONE + annotationLayerTexture
    private val background = argbImage(size) { _, _ -> BLUE }

    @Test
    fun aPartOverlayIsInvisibleElsewhereAndThePreviewMatchesTheExport() {
        val plan = plan(document(part = MarkupAnnotations().add(redaction())))

        assertEquals(background.colors, render(plan, ResultTime.START, ShownPasses.EXPORT).colors)
        val exported = render(plan, insidePart, ShownPasses.EXPORT)
        assertEquals(exported.colors, render(plan, insidePart, ShownPasses.PREVIEW).colors)
        assertEquals(BLACK, exported[size.width / 2, size.height / 2])
        assertEquals(BLUE, exported[0, 0])
    }

    @Test
    fun theWholeOverlayIsDrawnBeforeTheRedactionOfAPart() {
        val whole = MarkupAnnotations().add(diagonal())
        val plan = plan(document(whole = whole, part = MarkupAnnotations().add(redaction())))

        assertEquals(RED, render(plan, ResultTime.START, ShownPasses.EXPORT)[size.width / 2, size.height / 2])
        assertEquals(BLACK, render(plan, insidePart, ShownPasses.EXPORT)[size.width / 2, size.height / 2])
    }

    @Test
    fun annotationsUseTheCoordinatesOfTheCanvas() {
        val canvas = CanvasState(aspect = CanvasAspect.SQUARE, background = CanvasBackground.Solid(Argb(GREEN)))
        val plan = plan(document(whole = MarkupAnnotations().add(redaction()), canvas = canvas))
        val frame = plan.video.geometry.frame
        val shown = render(plan, ResultTime.START, ShownPasses.EXPORT)

        assertEquals(frame.width, frame.height)
        assertEquals(BLACK, shown[frame.width / 2, frame.height / 2])
        assertEquals(GREEN, shown[frame.width / 2, frame.height / 8])
        assertEquals(BLUE, shown[frame.width / 8, frame.height * 3 / 8])
    }

    @Test
    fun theAnnotationTextureIsChargedToTheBudgetWhileItsGraphLives() {
        val budget = deviceBudget()
        val plan = plan(document(whole = MarkupAnnotations().add(redaction())))
        val passes = editPassRenderings.passesFor(ShownPasses.EXPORT.of(plan, ResultTime.START), size)
        onGl(budget, generated) {
            val before = budget.charged
            FrameGraph(this, size, passes, WorkingFormat.RGBA8).use {
                assertTrue(budget.charged - before >= WorkingFormat.RGBA8.bytes(size))
            }
        }

        assertEquals(ByteSize.ZERO, budget.charged)
    }

    private fun render(plan: RenderPlan<*>, time: ResultTime, shown: ShownPasses): ArgbImage =
        onGl(generated = generated) {
            RgbInput(this, background).use { rendered(it, WorkingFormat.RGBA8, shown.of(plan, time)) }
        }

    private fun document(
        whole: MarkupAnnotations? = null,
        part: MarkupAnnotations? = null,
        canvas: CanvasState? = null,
    ): VideoDocument {
        val parted = listOf(second, second * 2).fold(VideoDocument(VideoCuts(facts.duration))) { document, at ->
            document.split(document.cuts.splitAt(facts.frames, SourceTime.START + at) as SplitResult.Splits)
        }
        val inPart = parted.cuts.partScope(SourceTime(insidePart.us))
        val edits = listOfNotNull(
            whole?.let { { document: VideoDocument -> document.with(MarkupModule, EditScope.Whole, it) } },
            part?.let { { document: VideoDocument -> document.with(MarkupModule, inPart, it) } },
            canvas?.let { { document: VideoDocument -> document.with(CanvasModule, EditScope.Whole, it) } },
        )
        return edits.fold(parted) { document, edit -> edit(document) }
    }

    private fun plan(document: VideoDocument): RenderPlan<*> =
        RenderPlanner(document, facts, registry).plan(PlanTarget.Preview, LoudnessLookup.PENDING)

    private fun redaction() =
        MarkupDrawing(MarkupShape.REDACT, listOf(MarkupPoint(2_500, 2_500), MarkupPoint(7_500, 7_500)))

    private fun diagonal() = MarkupDrawing(
        MarkupShape.PEN,
        listOf(MarkupPoint(0, 0), MarkupPoint(10_000, 10_000)),
        color = Argb(RED),
        widthPerMille = 50,
    )

    private fun threeSecondFacts(): SourceFacts {
        val times = longArrayOf(0, second.us, (second * 2).us)
        val samples = TrackSamples(
            SampleTimes.of(times),
            SampleTimes.of(times),
            bytes = 0,
            maxSampleSize = 0,
            encrypted = false,
            sizes = SampleSizes.of(IntArray(times.size)),
        )
        val video = TrackFormat.Video(
            VideoCodec.AVC,
            second * 3,
            bitRate = null,
            size = size,
            rotation = Rotation.DEGREES_0,
            layout = DecodedLayout.SDR_EIGHT_BIT_420,
        )
        return SourceFacts(SourceIdentity("markup"), assetLength = null, listOf(SourceTrack(video, samples)))
    }
}
