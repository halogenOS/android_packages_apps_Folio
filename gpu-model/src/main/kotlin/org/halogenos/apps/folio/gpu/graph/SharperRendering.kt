// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.render.Axis
import org.halogenos.apps.folio.edit.render.SharperUpscale
import org.halogenos.apps.folio.gpu.program.EdgeSharpenProgram
import org.halogenos.apps.folio.gpu.program.Lanczos3Program
import org.halogenos.apps.folio.gpu.program.OklabLightnessProgram

val sharperRendering = rendering<SharperUpscale> { pass ->
    resampleTo(latestSize.copy(width = pass.size.width), Axis.HORIZONTAL)
    resampleTo(pass.size, Axis.VERTICAL)
    val upscaled = latest
    val lightness = draw(OklabLightnessProgram)
    val sharpening = EdgeSharpenProgram.sharpening(entering, pass.size)
    draw(EdgeSharpenProgram, reads = listOf(upscaled, lightness)) { sharpening }
}

private fun PassListBuilder.resampleTo(size: PixelSize, axis: Axis) {
    if (size == latestSize) return
    val along = Lanczos3Program.along(axis)
    draw(Lanczos3Program, size) { along }
}
