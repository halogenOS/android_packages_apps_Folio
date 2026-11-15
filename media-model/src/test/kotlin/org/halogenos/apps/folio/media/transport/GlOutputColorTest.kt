// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.TimeInterval
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.render.GraphSegment
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.junit.Assert.assertEquals
import org.junit.Test

class GlOutputColorTest {
    private val bt2020Sdr = ColorDescription(ColorStandard.BT2020, ColorRange.FULL, ColorTransfer.SDR_VIDEO)

    private fun video(conversion: SdrConversion) =
        VideoGraphSpec(
            listOf(GraphSegment(TimeInterval(ResultTime(0), ResultTime(1_000)), emptyList())),
            OutputGeometry(PixelSize(1280, 720), Rotation.DEGREES_0),
            sdrConversion = conversion,
        )

    @Test
    fun tenBitSdrOutputKeepsTheColorDescriptionOfTheSource() {
        assertEquals(bt2020Sdr, video(SdrConversion.TEN_BIT_SDR).outputColor(bt2020Sdr))
    }

    @Test
    fun toneMappedOutputIsSdrBt709() {
        val hdr = bt2020Sdr.copy(transfer = ColorTransfer.HLG)

        assertEquals(SDR_BT709, video(SdrConversion.HDR_TONE_MAP).outputColor(hdr))
    }
}
