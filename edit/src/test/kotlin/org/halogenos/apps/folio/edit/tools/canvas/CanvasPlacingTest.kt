// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.canvas

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasPlacingTest {
    private val placing = CanvasPlacing(content = PixelSize(1_920, 1_080), frame = PixelSize(1_080, 1_920))

    private fun spec(mode: CanvasMode = CanvasMode.FIT, placement: CanvasPlacement) =
        CanvasSpec(AspectRatio(9, 16), mode, CanvasBackground.Solid(Argb.BLACK), placement)

    private val CanvasSpec.offsetY: Int get() = placement.offsetY

    @Test
    fun `zooming keeps the focus and clamps at the new scale`() {
        val lowered = spec(placement = CanvasPlacement(offsetY = 1_000))
        val zoomed = placing.zoomed(lowered, factor = 2f, CanvasVector.FRAME_CENTRE)
        assertEquals(CanvasPlacement(zoomPerMille = 2_000, offsetX = 0, offsetY = 1_999), zoomed.placement)
        val far = spec(CanvasMode.FILL, CanvasPlacement(zoomPerMille = 4_000, offsetX = Int.MAX_VALUE))
        assertEquals(10_802, placing.zoomed(far, factor = 0.25f, CanvasVector.FRAME_CENTRE).placement.offsetX)
    }

    @Test
    fun `zooming stops at the zoom range`() {
        val zoomed = placing.zoomed(spec(placement = CanvasPlacement.CENTERED), factor = 9f, CanvasVector.FRAME_CENTRE)
        assertEquals(CanvasPlacement.ZOOM_RANGE.last, zoomed.placement.zoomPerMille)
    }

    @Test
    fun `snapping chooses the centre and edges only inside their tolerance`() {
        val tolerance = CanvasVector(200, 200)
        assertEquals(3_417, placing.snapped(spec(placement = CanvasPlacement(offsetY = 3_300)), tolerance).offsetY)
        val nearCentre = spec(placement = CanvasPlacement(offsetY = 90))
        assertEquals(0, placing.snapped(nearCentre, CanvasVector(200, 100)).offsetY)
        assertEquals(2_000, placing.snapped(spec(placement = CanvasPlacement(offsetY = 2_000)), tolerance).offsetY)
        val fillEdge = spec(CanvasMode.FILL, CanvasPlacement(offsetX = 10_700))
        assertEquals(10_802, placing.snapped(fillEdge, CanvasVector(200, 0)).placement.offsetX)
    }

    @Test
    fun `panning moves the content and stops at the edge of the frame`() {
        val panned = placing.panned(spec(placement = CanvasPlacement(offsetY = 4_000)), CanvasVector(300, 2_000))
        assertEquals(CanvasPlacement(offsetX = 0, offsetY = 5_000), panned.placement)
    }
}
