// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

import org.halogenos.apps.folio.core.media.PixelSize

object EdgeSharpenProgram : ProgramSpec("edge_sharpen", VertexShader.QUAD, listOf(ShaderInclude.LIGHTNESS_SUM)) {
    val frame = sampledTexture("frame")
    val lightness = sampledTexture("lightness")
    val sourcePixel = parameter("sourcePixel", ParameterKind.Vec2Kind)
    val amount = parameter("amount", ParameterKind.FloatKind)

    fun sharpening(source: PixelSize, upscaled: PixelSize): ParameterValues = values {
        val footprint = Vec2(upscaled.width.pixelsPer(source.width), upscaled.height.pixelsPer(source.height))
        val bandMissingFromSource = 1f - 1f / maxOf(footprint.x, footprint.y)
        set(sourcePixel, footprint)
        set(amount, bandMissingFromSource)
    }

    private fun Int.pixelsPer(source: Int): Float = (toFloat() / source).coerceAtLeast(1f)
}
