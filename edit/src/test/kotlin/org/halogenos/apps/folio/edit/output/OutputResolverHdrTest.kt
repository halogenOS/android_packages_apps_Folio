// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.testing.FakeEncoderCaps
import org.halogenos.apps.folio.edit.testing.TEN_BIT_PROFILE
import org.halogenos.apps.folio.edit.testing.conditions
import org.halogenos.apps.folio.edit.testing.encodedFacts
import org.halogenos.apps.folio.edit.testing.fakeEncoder
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutputResolverHdrTest {
    private val main10 = fakeEncoder(name = "hevc10", codec = VideoCodec.HEVC, profiles = setOf(TEN_BIT_PROFILE))
    private val avc = fakeEncoder(name = "avc8")

    private fun hdrSource(rotation: Rotation = Rotation.DEGREES_0, width: Int = 1920, height: Int = 1080) =
        encodedFacts(
            width,
            height,
            codec = VideoCodec.HEVC,
            channels = null,
            transfer = ColorTransfer.HLG,
            layout = DecodedLayout.TEN_BIT_420,
            rotation = rotation,
        )

    @Test
    fun `an hdr cut only resize without graphics returns to the original surface export`() {
        val source = hdrSource()
        val preset = OutputPreset.Custom(CodecChoice.SAME, shortSide = ShortSide(720))
        val conditions = conditions(source, FakeEncoderCaps(listOf(main10)), GraphicsCheck.Failed)
        val result = OutputResolver.resolve(preset, conditions)
            as OutputResolution.Writable
        assertNull(result.output.settings.shortSide)
        assertEquals(OutputGeometry.of(source.video), result.geometry)
        assertEquals(main10, result.output.encoder)
    }

    @Test
    fun `a square rotated hdr source keeps its hdr geometry and encoder`() {
        val source = hdrSource(Rotation.DEGREES_90, width = 1080, height = 1080)
        val caps = FakeEncoderCaps(listOf(main10, avc))
        val result = OutputResolver.resolve(OutputPreset.Original, conditions(source, caps))
            as OutputResolution.Writable
        assertEquals(VideoCodec.HEVC, result.output.settings.codec)
        assertEquals(PixelSize(1080, 1080), result.geometry.frame)
        assertEquals(Rotation.DEGREES_90, result.geometry.rotationHint)
    }
}
