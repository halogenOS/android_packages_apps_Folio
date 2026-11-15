// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.canvas

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.render.CanvasPass
import org.halogenos.apps.folio.edit.render.GeometryPass
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.decoded
import org.halogenos.apps.folio.edit.testing.encoded
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.passes
import org.halogenos.apps.folio.edit.testing.plan
import org.halogenos.apps.folio.edit.testing.roundTripped
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.testing.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasModuleTest {
    private val facts = videoFacts(everySecond(10), seconds(10))
    private val placed = CanvasState(
        aspect = CanvasAspect.PORTRAIT_9_16,
        mode = CanvasMode.FILL,
        background = CanvasBackground.Solid(Argb(0xff336699.toInt())),
        placement = CanvasPlacement(zoomPerMille = 2_500, offsetX = -1_250, offsetY = 3_750),
    )

    private fun plan(state: CanvasState) =
        facts.plan(VideoDocument(cutsOf(seconds(10))).with(CanvasModule, EditScope.Whole, state), CanvasModule)

    @Test
    fun `every canvas value round trips exactly`() {
        assertEquals(placed, CanvasModule.roundTripped(placed))
        val blur = placed.copy(background = CanvasBackground.Blur(radiusPerMille = 65))
        assertEquals(blur, CanvasModule.roundTripped(blur))
    }

    private fun background(type: String, fields: JsonObjectBuilder.() -> Unit) =
        buildJsonObject {
            put("type", type)
            fields()
        }

    @Test
    fun `decoding rejects unknown keys and values`() {
        val encoded = CanvasModule.encoded(CanvasState(aspect = CanvasAspect.SQUARE))
        val invalid = listOf(
            encoded.with("future", JsonPrimitive(1)),
            encoded.with("aspect", JsonPrimitive("custom")),
            encoded.with("background", background("solid") {
                put("color", 1)
                put("extra", 1)
            }),
            encoded.with("background", background("blur") { put("radiusPerMille", 0) }),
            encoded.with("background", background("gradient") {}),
        )
        for (json in invalid) {
            assertThrows(json.toString(), IllegalArgumentException::class.java) { CanvasModule.decoded(json) }
        }
    }

    @Test
    fun `the original aspect adds no pass and a square canvas clamps its placement`() {
        assertTrue(plan(CanvasState()).video.pixelIdentity)
        val outside = CanvasPlacement(offsetX = 9_000, offsetY = 9_000)
        val square = plan(CanvasState(aspect = CanvasAspect.SQUARE, placement = outside))
        assertEquals(PixelSize(360, 360), square.video.geometry.frame)
        assertEquals(PixelSize(640, 360), square.video.geometry.content)
        val (geometry, canvas) = square.passes
        assertEquals(PixelSize(640, 360), (geometry as GeometryPass).size)
        val clamped = CanvasPlacement(offsetX = 0, offsetY = 5_000)
        val expected = CanvasSpec(AspectRatio.SQUARE, CanvasMode.FIT, CanvasBackground.Solid(Argb.BLACK), clamped)
        assertEquals(CanvasPass(expected, PixelSize(360, 360)), canvas)
    }

    @Test
    fun `a blurred background travels with the canvas pass`() {
        val portrait = plan(CanvasState(aspect = CanvasAspect.PORTRAIT_9_16, background = CanvasBackground.Blur()))
        val canvas = portrait.passes.filterIsInstance<CanvasPass>().single()
        assertEquals(CanvasBackground.Blur(), canvas.canvas.background)
        assertEquals(AspectRatio(9, 16), canvas.canvas.aspect)
    }

    @Test
    fun `aspect and reset choices normalize position`() {
        val state = CanvasState(aspect = CanvasAspect.SQUARE, placement = CanvasPlacement(3_000, 500, -500))
        assertEquals(CanvasState(), state.withAspect(CanvasAspect.ORIGINAL))
        assertEquals(CanvasState(aspect = CanvasAspect.SQUARE), state.resetPosition())
        assertEquals(CanvasPlacement.CENTERED, state.withAspect(CanvasAspect.LANDSCAPE_16_9).placement)
        assertThrows(IllegalArgumentException::class.java) { CanvasPlacement(zoomPerMille = 999) }
    }
}
