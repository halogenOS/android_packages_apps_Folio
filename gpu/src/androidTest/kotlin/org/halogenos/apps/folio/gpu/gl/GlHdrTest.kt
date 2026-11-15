// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import kotlin.math.abs
import kotlin.math.roundToInt
import org.halogenos.apps.folio.edit.render.ToneMapPass
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.halogenos.apps.folio.gpu.testing.colors
import org.halogenos.apps.folio.gpu.testing.renderedThrough
import org.halogenos.apps.folio.gpu.testing.sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlHdrTest {
    private val grays = argbImage(3, 0xff000000.toInt(), 0xff808080.toInt(), 0xffffffff.toInt())

    @Test
    fun pqToneMappingPlacesNeutralLuminanceInTheSdrRange() = verify(ColorTransfer.ST2084)

    @Test
    fun hlgToneMappingPlacesNeutralLuminanceInTheSdrRange() = verify(ColorTransfer.HLG)

    private fun verify(transfer: ColorTransfer) {
        for (format in WorkingFormat.entries) {
            val mapped = grays.renderedThrough(format, ToneMapPass(transfer)).colors
            val luminance = mapped.map(::luminance)
            assertEquals(0, luminance[0])
            assertTrue("Midtone ${luminance[1]} for $transfer in $format", luminance[1] in MIDTONES)
            assertTrue("Highlight ${luminance[2]} for $transfer in $format", luminance[2] in HIGHLIGHTS)
            mapped.forEach { color ->
                val (red, green, blue) = RgbChannel.entries.map(color::sample)
                assertTrue("$transfer in $format tints gray", abs(red - green) <= 1 && abs(green - blue) <= 1)
            }
        }
    }

    private fun luminance(color: Int): Int =
        RgbChannel.entries.zip(BT709_WEIGHTS).sumOf { (channel, weight) -> color.sample(channel) * weight }.roundToInt()

    private companion object {
        val BT709_WEIGHTS = listOf(0.2126, 0.7152, 0.0722)
        val MIDTONES = 150..210
        val HIGHLIGHTS = 230..255
    }
}
