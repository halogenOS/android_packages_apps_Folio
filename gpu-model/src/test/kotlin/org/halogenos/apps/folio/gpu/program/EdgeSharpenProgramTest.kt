// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

import org.halogenos.apps.folio.core.media.PixelSize
import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeSharpenProgramTest {
    private val source = PixelSize(640, 360)

    private fun sharpening(upscaled: PixelSize) = EdgeSharpenProgram.sharpening(source, upscaled).byName()

    @Test
    fun theAmountGrowsWithTheLargestUpscaleAndTheReachSpansOneSourcePixel() {
        assertEquals(mapOf("sourcePixel" to Vec2(2f, 1.5f), "amount" to 0.5f), sharpening(PixelSize(1280, 540)))
    }

    @Test
    fun aFrameKeptAtItsSizeIsNotSharpened() {
        assertEquals(mapOf("sourcePixel" to Vec2(1f, 1f), "amount" to 0f), sharpening(source))
    }

    @Test
    fun aShrunkAxisReachesOneOutputPixel() {
        assertEquals(mapOf("sourcePixel" to Vec2(1f, 2f), "amount" to 0.5f), sharpening(PixelSize(320, 720)))
    }
}
