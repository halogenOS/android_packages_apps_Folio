// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.geometry.CanvasBackground
import org.halogenos.apps.folio.edit.geometry.CanvasMode
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.geometry.Framing
import org.halogenos.apps.folio.edit.geometry.GeometryOp
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.PixelAspect
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Test

class OutputGeometryTest {
    private fun video(
        width: Int,
        height: Int,
        rotation: Rotation = Rotation.DEGREES_0,
        aspect: PixelAspect = PixelAspect.SQUARE,
    ) =
        TrackFormat.Video(
            VideoCodec.AVC,
            duration = MediaDuration(1_000_000),
            bitRate = null,
            size = PixelSize(width, height),
            rotation = rotation,
            layout = DecodedLayout.SDR_EIGHT_BIT_420,
            pixelAspect = aspect,
        )

    private fun canvas(width: Int, height: Int, background: CanvasBackground = CanvasBackground.Solid(Argb(0))) =
        CanvasSpec(AspectRatio(width, height), CanvasMode.FIT, background)

    @Test
    fun `the original keeps the metadata rotation`() {
        val geometry = OutputGeometry.resolve(video(1440, 1080, Rotation.DEGREES_90, PixelAspect(4, 3)))
        assertEquals(PixelSize(1440, 1080), geometry.frame)
        assertEquals(PixelSize(1080, 1920), geometry.content)
        assertEquals(PixelSize(1080, 1920), geometry.display)
        assertEquals(Rotation.DEGREES_90, geometry.rotationHint)
    }

    @Test
    fun `an unrotated anamorphic original uses the coded frame`() {
        val source = video(1440, 1080, aspect = PixelAspect(4, 3))
        val geometry = OutputGeometry.resolve(source)
        assertEquals(OutputGeometry.of(source), geometry)
        assertEquals(PixelSize(1440, 1080), geometry.frame)
        assertEquals(PixelSize(1920, 1080), geometry.content)
        assertEquals(Rotation.DEGREES_0, geometry.rotationHint)
    }

    @Test
    fun `resizing scales the displayed frame upright`() {
        val geometry = OutputGeometry.resolve(video(1920, 1080, Rotation.DEGREES_90), shortSide = ShortSide(720))
        assertEquals(PixelSize(1080, 1920), geometry.content)
        assertEquals(PixelSize(720, 1280), geometry.frame)
        assertEquals(PixelSize(720, 1280), geometry.display)
        assertEquals(Rotation.DEGREES_0, geometry.rotationHint)
    }

    @Test
    fun `crop turns and straightening determine the content size`() {
        val crop = GeometryOp.Crop(CropRegion(left = 1_000, top = 2_000, right = 9_000, bottom = 8_000))
        val turn = GeometryOp.Turn(Rotation.DEGREES_90)
        val cropped = OutputGeometry.resolve(video(1920, 1080), Framing(listOf(crop, turn)))
        assertEquals(PixelSize(864, 1152), cropped.content)
        assertEquals(PixelSize(864, 1152), cropped.frame)
        assertEquals(Rotation.DEGREES_0, cropped.rotationHint)

        val straightened = OutputGeometry.resolve(video(100, 50), Framing(listOf(GeometryOp.Straighten(4_500))))
        assertEquals(PixelSize(100, 50), straightened.content)
    }

    @Test
    fun `a canvas keeps the content short side and takes its aspect`() {
        val source = video(1920, 1080)
        assertEquals(PixelSize(1080, 1080), OutputGeometry.resolve(source, Framing(canvas = canvas(1, 1))).frame)
        assertEquals(PixelSize(1080, 1920), OutputGeometry.resolve(source, Framing(canvas = canvas(9, 16))).frame)
        assertEquals(PixelSize(1920, 1080), OutputGeometry.resolve(source, Framing(canvas = canvas(16, 9))).frame)
    }

    @Test
    fun `a canvas places a rotated source upright before choosing its frame`() {
        val geometry = OutputGeometry.resolve(
            video(1920, 1080, Rotation.DEGREES_90),
            framing = Framing(canvas = canvas(1, 1, CanvasBackground.Blur())),
        )
        assertEquals(PixelSize(1080, 1920), geometry.content)
        assertEquals(PixelSize(1080, 1080), geometry.frame)
        assertEquals(Rotation.DEGREES_0, geometry.rotationHint)
    }

    @Test
    fun `the resolution rounds the long side to even before the encoder alignment`() {
        val aligned = FrameAlignment(16, 16)
        val resized = OutputGeometry.resolve(video(1930, 1090), shortSide = ShortSide(720), alignment = aligned)
        assertEquals(PixelSize(1264, 720), resized.frame)
        assertEquals(PixelSize(1920, 1072), OutputGeometry.resolve(video(1922, 1080), alignment = aligned).frame)
    }
}
