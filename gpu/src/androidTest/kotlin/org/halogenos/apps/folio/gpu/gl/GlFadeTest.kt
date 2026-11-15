// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.testing.Difference
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.RgbInput
import org.halogenos.apps.folio.gpu.testing.addRgb
import org.halogenos.apps.folio.gpu.testing.argbImage
import org.halogenos.apps.folio.gpu.testing.get
import org.halogenos.apps.folio.gpu.testing.onGl
import org.halogenos.apps.folio.gpu.testing.rendered
import org.halogenos.apps.folio.gpu.testing.sample
import org.halogenos.apps.folio.gpu.testing.size
import org.junit.Assert.assertTrue
import org.junit.Test

class GlFadeTest {
    private val chart = argbImage(4, 0xff808080.toInt(), 0xffff0000.toInt(), 0xff00ff00.toInt(), 0xff0000ff.toInt())
    private val second = MediaDuration.ofSeconds(1)
    private val fades = TonePass(fades = Fades(fadeIn = second, fadeOut = second))
    private val lastFrame = ResultTime(2_000_000)
    private val gains = listOf(
        FrameTime.Result(ResultTime(0), lastFrame) to 0f,
        FrameTime.Result(ResultTime(500_000), lastFrame) to 0.5f,
        FrameTime.Result(ResultTime(1_000_000), lastFrame) to 1f,
        FrameTime.Result(ResultTime(1_500_000), lastFrame) to 0.5f,
        FrameTime.Result(lastFrame, lastFrame) to 0f,
        FrameTime.Source to 1f,
    )

    @Test
    fun theResultClockDrivesTheGainOfEncodedColorsInRgba16f() = matchRamp(WorkingFormat.RGBA16F)

    @Test
    fun theResultClockDrivesTheGainOfEncodedColorsInRgba8() = matchRamp(WorkingFormat.RGBA8)

    private fun matchRamp(format: WorkingFormat) {
        val shown = onGl {
            RgbInput(this, chart).use { input -> gains.map { rendered(input, format, listOf(fades), it.first) } }
        }
        gains.zip(shown).forEach { (expected, image) ->
            val (frame, gain) = expected
            val difference = Difference().apply { addRgb(chart.scaled(gain), image) }
            assertTrue("$frame differs $difference", difference.max <= MAX_ROUNDING_STEPS)
        }
    }

    private fun ArgbImage.scaled(gain: Float): ArgbImage = argbImage(size) { x, y ->
        val color = this[x, y]
        RgbChannel.entries.fold(color and ALPHA_MASK) { scaled, channel ->
            scaled or ((color.sample(channel) * gain).roundToInt() shl channel.shift)
        }
    }

    private companion object {
        const val MAX_ROUNDING_STEPS = 4
        const val ALPHA_MASK = 0xff000000.toInt()
    }
}
