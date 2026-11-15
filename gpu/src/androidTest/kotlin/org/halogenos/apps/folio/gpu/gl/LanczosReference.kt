// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.Axis
import org.halogenos.apps.folio.edit.render.BoxHalving
import org.halogenos.apps.folio.edit.render.Lanczos3

private const val LOBES = 3.0
private const val CENTRE_EPSILON = 1e-6
private const val PIXEL_CENTRE = 0.5
private const val BOX_SAMPLES = 4.0

class LumaFrame(val size: PixelSize, val samples: FloatArray) {
    init {
        require(samples.size.toLong() == size.pixels) { "${samples.size} samples do not fill $size" }
    }

    operator fun get(x: Int, y: Int): Double = samples[y * size.width + x].toDouble()

    fun resampledBy(passes: List<PixelPass>): LumaFrame = passes.fold(this) { frame, pass ->
        when (pass) {
            is BoxHalving -> frame.boxHalvedTo(pass.size)
            is Lanczos3 -> frame.lanczosTo(pass.size, pass.axis)
            else -> throw IllegalArgumentException("The reference does not resample with $pass")
        }
    }

    private fun boxHalvedTo(halved: PixelSize): LumaFrame {
        val halvesAcross = size.width != halved.width
        val halvesDown = size.height != halved.height
        return LumaFrame(halved, FloatArray(Math.toIntExact(halved.pixels)) { index ->
            val left = (index % halved.width).let { if (halvesAcross) it * 2 else it }
            val top = (index / halved.width).let { if (halvesDown) it * 2 else it }
            val right = if (halvesAcross) minOf(left + 1, size.width - 1) else left
            val bottom = if (halvesDown) minOf(top + 1, size.height - 1) else top
            ((this[left, top] + this[right, top] + this[left, bottom] + this[right, bottom]) / BOX_SAMPLES).toFloat()
        })
    }

    private fun lanczosTo(resized: PixelSize, axis: Axis): LumaFrame {
        val across = axis == Axis.HORIZONTAL
        val sourceLength = if (across) size.width else size.height
        val scale = sourceLength.toDouble() / (if (across) resized.width else resized.height)
        val stretch = maxOf(scale, 1.0)
        return LumaFrame(resized, FloatArray(Math.toIntExact(resized.pixels)) { index ->
            val x = index % resized.width
            val y = index / resized.width
            val centre = ((if (across) x else y) + PIXEL_CENTRE) * scale - PIXEL_CENTRE
            var sum = 0.0
            var total = 0.0
            var tap = floor(centre - LOBES * stretch).toInt() + 1
            while (tap < centre + LOBES * stretch) {
                val weight = kernel((tap - centre) / stretch)
                val source = tap.coerceIn(0, sourceLength - 1)
                sum += weight * if (across) this[source, y] else this[x, source]
                total += weight
                tap++
            }
            (sum / total).toFloat()
        })
    }

    private fun kernel(x: Double): Double {
        val distance = abs(x)
        if (distance < CENTRE_EPSILON) return 1.0
        if (distance >= LOBES) return 0.0
        val angle = PI * x
        return LOBES * sin(angle) * sin(angle / LOBES) / (angle * angle)
    }
}
