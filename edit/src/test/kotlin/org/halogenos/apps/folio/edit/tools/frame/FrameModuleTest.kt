// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.frame

import kotlinx.serialization.json.JsonPrimitive
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.geometry.CropAdjustment
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.geometry.GeometryOp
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
import org.halogenos.apps.folio.edit.video.Rotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameModuleTest {
    private val facts = videoFacts(everySecond(10), seconds(10))
    private val region = CropRegion(1_000, 2_000, 8_000, 9_000)
    private val shaped = GeometryState(
        rotation = Rotation.DEGREES_90,
        flipHorizontal = true,
        flipVertical = true,
        straighten = 500,
        perspectiveHorizontal = -3_000,
        perspectiveVertical = 2_000,
        crop = region,
        cropAspect = CropAspect.PORTRAIT_3_4,
    )

    private fun plan(state: GeometryState) =
        facts.plan(VideoDocument(cutsOf(seconds(10))).with(FrameModule, EditScope.Whole, state), FrameModule)

    @Test
    fun `every geometry value and the crop aspect round trip exactly`() {
        assertEquals(shaped, FrameModule.roundTripped(shaped))
    }

    @Test
    fun `decoding rejects unknown values and an aspect without a crop`() {
        val square = GeometryState(crop = CropRegion(right = 5_000), cropAspect = CropAspect.SQUARE)
        val encoded = FrameModule.encoded(square)
        val invalid = listOf(
            encoded.with("future", JsonPrimitive(1)),
            encoded.with("cropAspect", JsonPrimitive("golden")),
            encoded.with("crop", FrameModule.encoded(GeometryState()).getValue("crop")),
            encoded.with("rotation", JsonPrimitive("45")),
            encoded.with("straighten", JsonPrimitive(4_501)),
        )
        for (json in invalid) {
            assertThrows(json.toString(), IllegalArgumentException::class.java) { FrameModule.decoded(json) }
        }
    }

    @Test
    fun `neutral geometry adds no pass and a crop adds one projective pass`() {
        assertTrue(plan(GeometryState()).video.pixelIdentity)
        val cropped = plan(GeometryState(crop = CropRegion(right = 5_000), cropAspect = CropAspect.LANDSCAPE_4_3))
        val pass = cropped.passes.single() as GeometryPass
        assertEquals(PixelSize(320, 360), pass.size)
        assertEquals(PixelSize(320, 360), cropped.video.geometry.content)
    }

    @Test
    fun `each set value adds its operation in order`() {
        assertTrue(GeometryState().operations.isEmpty())
        assertEquals(
            listOf(
                GeometryOp.Turn(Rotation.DEGREES_90),
                GeometryOp.Flip(horizontal = true, vertical = true),
                GeometryOp.Perspective(-3_000, 2_000),
                GeometryOp.Straighten(500),
                GeometryOp.Crop(region),
            ),
            shaped.operations,
        )
    }

    @Test
    fun `crop editing hides only the crop and retains other geometry`() {
        assertEquals(shaped.copy(crop = CropRegion.FULL, cropAspect = CropAspect.FREEFORM), shaped.withoutCrop())
        val turned = GeometryState(
            rotation = Rotation.DEGREES_180,
            flipHorizontal = true,
            flipVertical = true,
            straighten = 500,
            perspectiveHorizontal = -2_000,
            perspectiveVertical = -3_000,
        )
        assertEquals(turned, shaped.turned())
    }

    @Test
    fun `adjustment values and aspect choices normalize their stored state`() {
        val adjusted = GeometryState().with(CropAdjustment.STRAIGHTEN, 1_250)
        assertEquals(1_250, adjusted[CropAdjustment.STRAIGHTEN])
        assertEquals(GeometryState(), adjusted.with(CropAdjustment.STRAIGHTEN, 0))
        val wide = AspectRatio(16, 9)
        val square = GeometryState().withAspect(CropAspect.SQUARE, wide)
        assertEquals(CropAspect.SQUARE, square.cropAspect)
        assertEquals(CropRegion(2_188, 0, 7_813, 10_000), square.crop)
        assertEquals(square, FrameModule.roundTripped(square))
        assertEquals(GeometryState(), GeometryState().withAspect(CropAspect.ORIGINAL, wide))
        assertEquals(GeometryState(), square.withCrop(CropRegion.FULL))
    }
}
