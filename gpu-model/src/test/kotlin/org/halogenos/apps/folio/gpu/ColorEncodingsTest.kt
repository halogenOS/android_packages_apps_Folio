// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorEncodingsTest {
    @Test
    fun `an unspecified standard decodes as BT 709 from 720 lines on and as BT 601 below`() {
        val unspecified = ColorDescription()
        assertEquals(YuvEncoding(0.299, 0.114, ColorRange.LIMITED), unspecified.yuvEncoding(height = 719))
        assertEquals(YuvEncoding(0.2126, 0.0722, ColorRange.LIMITED), unspecified.yuvEncoding(height = 720))
    }

    @Test
    fun `a specified standard and full range decide the encoding`() {
        val full = ColorDescription(ColorStandard.BT2020, ColorRange.FULL, ColorTransfer.HLG)
        assertEquals(YuvEncoding(0.2627, 0.0593, ColorRange.FULL), full.yuvEncoding(height = 480))
    }

    @Test
    fun `the standard chooses the luma weights`() {
        val bt601 = YuvEncoding(kr = 0.299, kb = 0.114, ColorRange.LIMITED)
        val bt709 = YuvEncoding(kr = 0.2126, kb = 0.0722, ColorRange.LIMITED)
        assertEquals(bt709, sdr(ColorStandard.BT709).yuvEncoding(height = 480))
        assertEquals(bt601, sdr(ColorStandard.BT601_NTSC).yuvEncoding(height = 1080))
        assertEquals(bt601, sdr(ColorStandard.BT601_PAL).yuvEncoding(height = 1080))
    }

    @Test
    fun `an SDR track is decoded with the encoding of its coded height`() {
        val unspecified = ColorDescription(ColorStandard.UNSPECIFIED, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)
        assertEquals(unspecified.yuvEncoding(height = 719), unspecified.sdrYuvEncoding(PixelSize(1280, 719)))
        assertEquals(unspecified.yuvEncoding(height = 720), unspecified.sdrYuvEncoding(PixelSize(1280, 720)))
    }

    @Test
    fun `an HDR transfer has no plain decoding`() {
        val highDefinition = PixelSize(1280, 720)
        listOf(ColorTransfer.ST2084, ColorTransfer.HLG).forEach { transfer ->
            val hdr = ColorDescription(ColorStandard.BT2020, ColorRange.LIMITED, transfer)
            assertNull(hdr.sdrYuvEncoding(highDefinition))
        }
    }

    @Test
    fun `only a fully specified description is representable`() {
        val specified = ColorDescription(ColorStandard.BT709, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)
        assertTrue(specified.dataspaceRepresentable)
        assertFalse(specified.copy(transfer = ColorTransfer.UNSPECIFIED).dataspaceRepresentable)
        assertFalse(specified.copy(standard = ColorStandard.UNSPECIFIED).dataspaceRepresentable)
    }

    private fun sdr(standard: ColorStandard) = ColorDescription(standard, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)
}
