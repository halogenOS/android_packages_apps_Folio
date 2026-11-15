// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.render.CanvasPass
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.alpha
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.halogenos.apps.folio.gpu.testing.colors
import org.halogenos.apps.folio.gpu.testing.get
import org.halogenos.apps.folio.gpu.testing.renderedThrough
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

private const val SAMPLE_MASK = 0xff
private const val OPAQUE = 0xff000000.toInt()
private const val BACKGROUND = 0xff102030.toInt()

class GlCanvasTest {
    private val content = argbImage(PixelSize(16, 9)) { x, y ->
        val blue = (x * 11 + y * 7) and SAMPLE_MASK
        OPAQUE or (x * 17 shl RgbChannel.RED.shift) or (y * 29 shl RgbChannel.GREEN.shift) or blue
    }
    private val portrait = AspectRatio(9, 16)
    private val canvasSize = PixelSize(18, 32)

    @Test
    fun aSolidPortraitCanvasShowsTheContentOverTheChosenColor() {
        val shown = render(CanvasMode.FIT, CanvasBackground.Solid(Argb(BACKGROUND)))
        assertEquals(BACKGROUND, shown[0, 0])
        assertNotEquals(BACKGROUND, shown[shown.width / 2, shown.height / 2])
    }

    @Test
    fun aBlurredPortraitCanvasShowsTheContentBehindItself() {
        val corner = render(CanvasMode.FIT, CanvasBackground.Blur())[0, 0]
        assertEquals(SAMPLE_MASK, corner.alpha)
        assertNotEquals(OPAQUE, corner)
    }

    @Test
    fun aFilledCanvasLeavesNoBackgroundShowing() {
        val shown = render(CanvasMode.FILL, CanvasBackground.Solid(Argb(BACKGROUND))).colors
        assertFalse(BACKGROUND in shown)
        assertEquals(setOf(SAMPLE_MASK), shown.map { it.alpha }.toSet())
    }

    private fun render(mode: CanvasMode, background: CanvasBackground): ArgbImage =
        content.renderedThrough(WorkingFormat.RGBA8, CanvasPass(CanvasSpec(portrait, mode, background), canvasSize))
}
