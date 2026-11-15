// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasPassTest {
    private val content = PixelSize(1_920, 1_080)
    private val portrait = PixelSize(1_080, 1_920)

    private fun spec(
        background: CanvasBackground = CanvasBackground.Solid(Argb.BLACK),
        mode: CanvasMode = CanvasMode.FIT,
        offsetX: Int = 0,
        offsetY: Int = 0,
    ) = CanvasSpec(AspectRatio(9, 16), mode, background, CanvasPlacement(offsetX = offsetX, offsetY = offsetY))

    @Test
    fun `fit clamps only the axis the content covers`() {
        val placed = spec(offsetX = 8_000, offsetY = 8_000).placedIn(content, portrait).placement
        assertEquals(0, placed.offsetX)
        assertEquals(5_000, placed.offsetY)
    }

    @Test
    fun `fill offsets keep the frame covered`() {
        val fill = spec(mode = CanvasMode.FILL, offsetX = Int.MAX_VALUE, offsetY = Int.MIN_VALUE)
        val placed = fill.placedIn(content, portrait).placement
        assertEquals(10_802, placed.offsetX)
        assertEquals(0, placed.offsetY)
        val opposite = fill.copy(placement = placed.copy(offsetX = Int.MIN_VALUE))
        assertEquals(-10_802, opposite.placedIn(content, portrait).placement.offsetX)
    }
}
