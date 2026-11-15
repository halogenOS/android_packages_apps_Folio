// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix
import org.halogenos.apps.folio.edit.markup.OverlayPass
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage
import org.halogenos.apps.folio.edit.render.Axis
import org.halogenos.apps.folio.edit.render.BoxHalving
import org.halogenos.apps.folio.edit.render.CanvasPass
import org.halogenos.apps.folio.edit.render.GeometryPass
import org.halogenos.apps.folio.edit.render.Lanczos3
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.DetailPass
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.halogenos.apps.folio.gpu.program.BlurProgram
import org.halogenos.apps.folio.gpu.program.BoxHalvingProgram
import org.halogenos.apps.folio.gpu.program.CanvasFillProgram
import org.halogenos.apps.folio.gpu.program.CopyProgram
import org.halogenos.apps.folio.gpu.program.DetailCombineProgram
import org.halogenos.apps.folio.gpu.program.Lanczos3Program
import org.halogenos.apps.folio.gpu.program.LightnessBoxProgram
import org.halogenos.apps.folio.gpu.program.LightnessPrefixProgram
import org.halogenos.apps.folio.gpu.program.OesToRgbProgram
import org.halogenos.apps.folio.gpu.program.OklabLightnessProgram
import org.halogenos.apps.folio.gpu.program.OklabToneProgram
import org.halogenos.apps.folio.gpu.program.OverlayProgram
import org.halogenos.apps.folio.gpu.program.PlaceProgram
import org.halogenos.apps.folio.gpu.program.YuvToRgbProgram
import org.halogenos.apps.folio.gpu.program.byName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PassRenderingsTest {
    private val frame = PixelSize(1_000, 500)

    private fun passesFor(vararg passes: PixelPass) = editPassRenderings.passesFor(passes.toList(), frame)

    private val List<GraphPass>.reads: List<List<Int>> get() = map { pass -> pass.inputs.map(PassInput::passesBack) }

    @Test
    fun aTonePassDrawsOnceAtTheFrameSizeWithTheGainOfTheFrameTime() {
        val fades = Fades(fadeIn = MediaDuration(1_000_000))
        val passes = passesFor(TonePass(color = ColorState().with(Adjustment.EXPOSURE, 2_000), fades = fades))
        val tone = passes.single()
        assertEquals(OklabToneProgram, tone.program)
        assertEquals(frame, tone.size)
        val halfway = FrameTime.Result(ResultTime(500_000), lastFrame = ResultTime(4_000_000))
        assertEquals(0.5f, tone.values(halfway).byName()["gain"])
        assertEquals(1f, tone.values(FrameTime.Source).byName()["gain"])
        assertEquals(0.2f, tone.values(FrameTime.Source).byName()["exposure"])
    }

    @Test
    fun detailReadsTheSourceAndOneWindowWithoutDefinition() {
        val passes = passesFor(DetailPass(ColorState().with(Adjustment.SHARPNESS, 5_000)))
        assertEquals(
            listOf(
                OklabLightnessProgram,
                LightnessPrefixProgram.ACROSS,
                LightnessPrefixProgram.DOWN,
                LightnessBoxProgram,
                DetailCombineProgram,
            ),
            passes.map(GraphPass::program),
        )
        assertEquals(listOf(listOf(1), listOf(1), listOf(1), listOf(1), listOf(5, 1, 1)), passes.reads)
        assertEquals(1, passes[3].values(FrameTime.Source).byName()["radius"])
    }

    @Test
    fun definitionAddsABroadWindowOverTheSameSums() {
        val color = ColorState().with(Adjustment.SHARPNESS, 5_000).with(Adjustment.DEFINITION, 5_000)
        val passes = passesFor(DetailPass(color))
        assertEquals(LightnessBoxProgram, passes[4].program)
        assertEquals(listOf(listOf(2), listOf(6, 2, 1)), passes.reads.takeLast(2))
        assertEquals(8, passes[4].values(FrameTime.Source).byName()["radius"])
        assertEquals(List(passes.size) { frame }, passes.map(GraphPass::size))
    }

    @Test
    fun aBlurredCanvasBlursAtHalfSizeAndPlacesTheEnteringFrameOverIt() {
        val portrait = PixelSize(500, 900)
        val canvas = CanvasSpec(AspectRatio(5, 9), CanvasMode.FIT, CanvasBackground.Blur(radiusPerMille = 40))
        val passes = passesFor(CanvasPass(canvas, portrait))
        assertEquals(
            listOf(CanvasFillProgram, BlurProgram.DOWN, BlurProgram.UP, PlaceProgram),
            passes.map(GraphPass::program),
        )
        assertEquals(listOf(portrait, PixelSize(250, 450), portrait, portrait), passes.map(GraphPass::size))
        assertEquals(listOf(4, 1), passes.last().inputs.map(PassInput::passesBack))
        assertEquals(10, passes[1].values(FrameTime.Source).byName()["radius"])
        assertEquals(20, passes[2].values(FrameTime.Source).byName()["radius"])
    }

    @Test
    fun aSolidCanvasFillsAndPlaces() {
        val canvas = CanvasSpec(AspectRatio(1, 1), CanvasMode.FILL, CanvasBackground.Solid(Argb.BLACK))
        val passes = passesFor(CanvasPass(canvas, PixelSize(500, 500)))
        assertEquals(listOf(CanvasFillProgram, PlaceProgram), passes.map(GraphPass::program))
        assertEquals(listOf(2, 1), passes.last().inputs.map(PassInput::passesBack))
    }

    @Test
    fun resamplingPassesFollowEachOtherFromTheFrameSize() {
        val passes = passesFor(BoxHalving(PixelSize(500, 250)), Lanczos3(Axis.HORIZONTAL, PixelSize(320, 250)))
        assertEquals(listOf(BoxHalvingProgram, Lanczos3Program), passes.map(GraphPass::program))
        assertEquals(listOf(PixelSize(500, 250), PixelSize(320, 250)), passes.map(GraphPass::size))
    }

    @Test
    fun aGeometryPassSamplesOnlyTheFrameItWasPlannedFor() {
        val geometry = GeometryPass(ProjectiveMatrix.IDENTITY, source = frame, size = PixelSize(400, 400))
        assertEquals(PixelSize(400, 400), passesFor(geometry).single().size)
        val elsewhere = GeometryPass(ProjectiveMatrix.IDENTITY, source = PixelSize(640, 360), size = frame)
        assertThrows(IllegalArgumentException::class.java) { passesFor(elsewhere) }
    }

    @Test
    fun anOverlayNamesItsAnnotationsAsGeneratedContent() {
        val overlay = passesFor(OverlayPass(emptyList())).single()
        assertEquals(mapOf(OverlayProgram.annotations to AnnotationLayer(emptyList())), overlay.generated)
        assertEquals(listOf(1), overlay.inputs.map(PassInput::passesBack))
    }

    private data class Copied(override val size: PixelSize) : PixelPass {
        override val stage: PixelStage get() = PixelStage.RESAMPLE
    }

    private val copiedRendering = rendering<Copied> { pass ->
        draw(CopyProgram, pass.size) { CopyProgram.copy(flipped = false) }
    }

    @Test
    fun aRenderingAddedFromElsewhereDrawsItsPassAndEveryPassNeedsOne() {
        val copied = Copied(PixelSize(200, 100))
        assertThrows(IllegalArgumentException::class.java) { passesFor(copied) }
        val passes = (editPassRenderings + copiedRendering).passesFor(listOf(copied), frame)
        assertEquals(listOf(CopyProgram), passes.map(GraphPass::program))
        assertThrows(IllegalArgumentException::class.java) { editPassRenderings + copiedRendering + copiedRendering }
    }

    @Test
    fun aGraphPassReadsTheFramesItsProgramSamples() {
        GraphPass(CopyProgram, frame, CopyProgram.copy(flipped = false))
        GraphPass(
            OverlayProgram,
            frame,
            generated = mapOf(OverlayProgram.annotations to AnnotationLayer(emptyList())),
        )
        val combining = DetailCombineProgram.combining(ColorState())
        GraphPass(DetailCombineProgram, frame, combining, inputs = List(3) { PassInput.PREVIOUS })
        assertThrows(IllegalArgumentException::class.java) { GraphPass(DetailCombineProgram, frame, combining) }
        val decoding = YuvToRgbProgram.decoding(YuvEncoding(0.2126, 0.0722, ColorRange.LIMITED), Rotation.DEGREES_0)
        assertThrows(IllegalArgumentException::class.java) { GraphPass(OesToRgbProgram, frame) }
        assertThrows(IllegalArgumentException::class.java) { GraphPass(YuvToRgbProgram, frame, decoding) }
    }

    @Test
    fun aGraphPassRefusesValuesOfAnotherProgram() {
        val pass = GraphPass(CopyProgram, frame, Lanczos3Program.along(Axis.VERTICAL))
        assertThrows(IllegalArgumentException::class.java) { pass.values(FrameTime.Source) }
    }
}
