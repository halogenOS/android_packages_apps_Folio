// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import kotlin.math.roundToInt
import kotlin.math.sin
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.Axis
import org.halogenos.apps.folio.edit.render.BoxHalving
import org.halogenos.apps.folio.edit.render.Lanczos3
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.testing.Difference
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.deviceBudget
import org.halogenos.apps.folio.gpu.testing.get
import org.halogenos.apps.folio.gpu.testing.onGl
import org.halogenos.apps.folio.gpu.testing.rendered
import org.halogenos.apps.folio.gpu.testing.sample
import org.halogenos.apps.folio.gpu.testing.size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LUMA_FOOT = 16
private const val LUMA_STEPS = 219
private const val MAX_SAMPLE = 255
private const val NEUTRAL = 128
private const val STRIPE = 8
private const val DARK = 40
private const val LIGHT = 200
private const val ZONE_MIDDLE = 0.5
private const val ZONE_SWING = 0.45
private const val ZONE_FREQUENCY = 0.02

class GlResampleTest {
    @Test
    fun shrinkingFourTimesMatchesTheLanczosKernel() = resample(
        stripes(PixelSize(512, 64)),
        Lanczos3(Axis.HORIZONTAL, PixelSize(128, 64)),
        Lanczos3(Axis.VERTICAL, PixelSize(128, 32)),
    )

    @Test
    fun shrinkingEightTimesBoxHalvesFirstAndMatchesTheReference() = resample(
        stripes(PixelSize(1024, 64)),
        BoxHalving(PixelSize(512, 64)),
        Lanczos3(Axis.HORIZONTAL, PixelSize(128, 64)),
        Lanczos3(Axis.VERTICAL, PixelSize(128, 32)),
    )

    @Test
    fun enlargingMatchesTheLanczosKernel() = resample(
        stripes(PixelSize(64, 16)),
        Lanczos3(Axis.HORIZONTAL, PixelSize(200, 16)),
        Lanczos3(Axis.VERTICAL, PixelSize(200, 40)),
    )

    @Test
    fun aZonePlateHalvedAcrossOddSidesMatchesTheReference() = resample(
        luma(PixelSize(258, 130)) { x, y -> ZONE_MIDDLE + ZONE_SWING * sin((x * x + y * y) * ZONE_FREQUENCY) },
        BoxHalving(PixelSize(129, 65)),
        Lanczos3(Axis.HORIZONTAL, PixelSize(64, 65)),
        Lanczos3(Axis.VERTICAL, PixelSize(64, 32)),
    )

    private fun resample(source: LumaFrame, vararg passes: PixelPass) {
        val quantized = source.samples.map { (LUMA_FOOT + it * LUMA_STEPS).roundToInt().coerceIn(0, MAX_SAMPLE) }
        val dequantized = FloatArray(quantized.size) { (quantized[it] - LUMA_FOOT) / LUMA_STEPS.toFloat() }
        val expected = LumaFrame(source.size, dequantized).resampledBy(passes.toList())
        val planes = yuvPlanes(
            source.size,
            luma = { x, y -> quantized[y * source.size.width + x] },
            blue = NEUTRAL,
            red = NEUTRAL,
        )
        val budget = deviceBudget()
        val shown = onGl(budget) {
            PlaneInput(this, source.size, BT709_LIMITED).use { input ->
                input.upload(planes)
                rendered(input, WorkingFormat.RGBA16F, passes.toList())
            }
        }
        assertEquals(expected.size, shown.size)
        val difference = Difference()
        for (y in 0 until shown.height) {
            for (x in 0 until shown.width) {
                val wanted = (expected[x, y].coerceIn(0.0, 1.0) * MAX_SAMPLE).roundToInt()
                RgbChannel.entries.forEach { difference.add(wanted, shown[x, y].sample(it)) }
            }
        }
        assertTrue("Resampled values differ $difference", tolerance.allows(difference) && difference.psnr >= MIN_PSNR)
        assertEquals(ByteSize.ZERO, budget.charged)
    }

    private fun stripes(size: PixelSize) = luma(size) { x, _ ->
        ((if (x / STRIPE % 2 == 0) DARK else LIGHT) - LUMA_FOOT) / LUMA_STEPS.toDouble()
    }

    private fun luma(size: PixelSize, value: (x: Int, y: Int) -> Double) =
        LumaFrame(size, FloatArray(Math.toIntExact(size.pixels)) { value(it % size.width, it / size.width).toFloat() })

    private companion object {
        val tolerance = SampleTolerance(maxSteps = 2, maxMeanSteps = 0.5)
        const val MIN_PSNR = 40.0
    }
}
