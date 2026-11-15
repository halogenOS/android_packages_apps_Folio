// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.render.Axis
import org.halogenos.apps.folio.edit.render.SharperUpscale
import org.halogenos.apps.folio.gpu.program.EdgeSharpenProgram
import org.halogenos.apps.folio.gpu.program.Lanczos3Program
import org.halogenos.apps.folio.gpu.program.OklabLightnessProgram
import org.halogenos.apps.folio.gpu.program.Vec2
import org.halogenos.apps.folio.gpu.program.byName
import org.junit.Assert.assertEquals
import org.junit.Test

class SharperRenderingTest {
    private val entering = PixelSize(640, 360)

    private fun passesFor(upscaled: PixelSize) =
        editPassRenderings.passesFor(listOf(SharperUpscale(upscaled)), entering)

    private val GraphPass.boundValues: Map<String, Any?> get() = values(FrameTime.Source).byName()

    private val List<GraphPass>.reads: List<List<Int>> get() = map { pass -> pass.inputs.map(PassInput::passesBack) }

    @Test
    fun aSharperUpscaleResamplesEachEnlargedAxisAndSharpensTheResampledFrame() {
        val upscaled = PixelSize(1280, 720)
        val passes = passesFor(upscaled)
        assertEquals(
            listOf(Lanczos3Program, Lanczos3Program, OklabLightnessProgram, EdgeSharpenProgram),
            passes.map(GraphPass::program),
        )
        assertEquals(listOf(PixelSize(1280, 360), upscaled, upscaled, upscaled), passes.map(GraphPass::size))
        assertEquals(listOf(listOf(1), listOf(1), listOf(1), listOf(2, 1)), passes.reads)
        assertEquals(Vec2(2f, 2f), passes.last().boundValues["sourcePixel"])
    }

    @Test
    fun anAxisAlreadyAtItsSizeIsNotResampledAgain() {
        val passes = passesFor(PixelSize(640, 720))
        assertEquals(listOf(Lanczos3Program, OklabLightnessProgram, EdgeSharpenProgram), passes.map(GraphPass::program))
        assertEquals(Lanczos3Program.along(Axis.VERTICAL).byName(), passes.first().boundValues)
        assertEquals(Vec2(1f, 2f), passes.last().boundValues["sourcePixel"])
    }

    @Test
    fun aFrameAlreadyAtItsSizeIsOnlySharpened() {
        val passes = passesFor(entering)
        assertEquals(listOf(OklabLightnessProgram, EdgeSharpenProgram), passes.map(GraphPass::program))
        assertEquals(listOf(listOf(1), listOf(2, 1)), passes.reads)
    }
}
