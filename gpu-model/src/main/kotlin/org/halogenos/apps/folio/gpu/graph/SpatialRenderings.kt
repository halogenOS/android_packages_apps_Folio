// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.markup.OverlayPass
import org.halogenos.apps.folio.edit.render.BoxHalving
import org.halogenos.apps.folio.edit.render.CanvasPass
import org.halogenos.apps.folio.edit.render.GeometryPass
import org.halogenos.apps.folio.edit.render.Lanczos3
import org.halogenos.apps.folio.gpu.program.BlurProgram
import org.halogenos.apps.folio.gpu.program.BoxHalvingProgram
import org.halogenos.apps.folio.gpu.program.CanvasFillProgram
import org.halogenos.apps.folio.gpu.program.GeometryProgram
import org.halogenos.apps.folio.gpu.program.Lanczos3Program
import org.halogenos.apps.folio.gpu.program.OverlayProgram
import org.halogenos.apps.folio.gpu.program.PlaceProgram

private fun CanvasBackground.Blur.radiusIn(frame: PixelSize): Int = frame.radiusOf(radiusPerMille)

private val PixelSize.halved: PixelSize
    get() = PixelSize((width / 2).coerceAtLeast(1), (height / 2).coerceAtLeast(1))

val geometryRendering = rendering<GeometryPass> { pass ->
    require(entering == pass.source) { "The geometry samples ${pass.source}, and the frame is $entering" }
    val sampling = GeometryProgram.sampling(pass.outputToSource, pass.source)
    draw(GeometryProgram, pass.size) { sampling }
}

val canvasRendering = rendering<CanvasPass> { pass ->
    val content = enteringFrame
    val background = pass.canvas.background
    val filling = CanvasFillProgram.filling(background)
    draw(CanvasFillProgram, pass.size) { filling }
    if (background is CanvasBackground.Blur) {
        val reduced = pass.size.halved
        val down = BlurProgram.DOWN.blurring(background.radiusIn(reduced))
        draw(BlurProgram.DOWN, reduced) { down }
        val up = BlurProgram.UP.blurring(background.radiusIn(pass.size))
        draw(BlurProgram.UP, pass.size) { up }
    }
    val placing = PlaceProgram.placing(pass.canvas)
    draw(PlaceProgram, pass.size, reads = listOf(content, latest)) { placing }
}

val boxHalvingRendering = rendering<BoxHalving> { pass -> draw(BoxHalvingProgram, pass.size) }

val lanczosRendering = rendering<Lanczos3> { pass ->
    val along = Lanczos3Program.along(pass.axis)
    draw(Lanczos3Program, pass.size) { along }
}

val overlayRendering = rendering<OverlayPass> { pass ->
    draw(OverlayProgram, generated = mapOf(OverlayProgram.annotations to AnnotationLayer(pass.annotations)))
}
