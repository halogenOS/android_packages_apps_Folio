// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.gpu.ColorMatrix
import org.halogenos.apps.folio.gpu.YuvEncoding

private const val SAMPLE_MASK = 0xFF
private const val SAMPLE_STEPS = 255.0
private const val ROUNDING = 0.5
private const val CHANNELS = 3
private const val OPAQUE = 0xFF shl 24
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val SAMPLES_ACROSS = 2
private const val SAMPLES_PER_PIXEL = SAMPLES_ACROSS * SAMPLES_ACROSS
private const val FIRST_SAMPLE = 0.25f
private const val SAMPLE_SPACING = 0.5f

internal class PlaneSamples(private val samples: ByteBuffer, private val rowStride: Int, private val pixelStride: Int) {
    operator fun get(x: Int, y: Int): Int =
        samples.get(samples.position() + y * rowStride + x * pixelStride).toInt() and SAMPLE_MASK
}

internal class FrameCrop(val left: Int, val top: Int, val size: PixelSize)

internal class YuvFrame(
    private val luma: PlaneSamples,
    private val blue: PlaneSamples,
    private val red: PlaneSamples,
    val crop: FrameCrop,
) {
    fun y(x: Int, y: Int): Int = luma[crop.left + x, crop.top + y]

    fun u(x: Int, y: Int): Int = blue[(crop.left + x) / 2, (crop.top + y) / 2]

    fun v(x: Int, y: Int): Int = red[(crop.left + x) / 2, (crop.top + y) / 2]
}

internal class YuvToArgb(encoding: YuvEncoding) {
    private val matrix = ColorMatrix(encoding)
    private val toRgb = matrix.toRgb.toDoubleArray()
    private val offset = matrix.offset.toDoubleArray()

    fun argb(y: Int, u: Int, v: Int): Int {
        val luma = y / SAMPLE_STEPS - offset[0]
        val blue = u / SAMPLE_STEPS - offset[1]
        val red = v / SAMPLE_STEPS - offset[2]
        return OPAQUE or (channel(0, luma, blue, red) shl RED_SHIFT) or
            (channel(1, luma, blue, red) shl GREEN_SHIFT) or channel(2, luma, blue, red)
    }

    private fun channel(row: Int, luma: Double, blue: Double, red: Double): Int {
        val value = toRgb[row] * luma + toRgb[CHANNELS + row] * blue + toRgb[2 * CHANNELS + row] * red
        return (value * SAMPLE_STEPS + ROUNDING).toInt().coerceIn(0, SAMPLE_MASK)
    }
}

private fun Rotation.decodedX(across: Float, down: Float): Float = when (this) {
    Rotation.DEGREES_0 -> across
    Rotation.DEGREES_90 -> down
    Rotation.DEGREES_180 -> 1 - across
    Rotation.DEGREES_270 -> 1 - down
}

private fun Rotation.decodedY(across: Float, down: Float): Float = when (this) {
    Rotation.DEGREES_0 -> down
    Rotation.DEGREES_90 -> 1 - across
    Rotation.DEGREES_180 -> 1 - down
    Rotation.DEGREES_270 -> across
}

internal fun YuvFrame.scaledTile(turn: Rotation, tile: PixelSize, colors: YuvToArgb): IntArray {
    val visible = crop.size
    return IntArray(tile.width * tile.height) { pixel ->
        var lumaSum = 0
        var blueSum = 0
        var redSum = 0
        repeat(SAMPLES_PER_PIXEL) { sample ->
            val across = (pixel % tile.width + FIRST_SAMPLE + SAMPLE_SPACING * (sample % SAMPLES_ACROSS)) / tile.width
            val down = (pixel / tile.width + FIRST_SAMPLE + SAMPLE_SPACING * (sample / SAMPLES_ACROSS)) / tile.height
            val x = (turn.decodedX(across, down) * visible.width).toInt().coerceIn(0, visible.width - 1)
            val row = (turn.decodedY(across, down) * visible.height).toInt().coerceIn(0, visible.height - 1)
            lumaSum += y(x, row)
            blueSum += u(x, row)
            redSum += v(x, row)
        }
        colors.argb(lumaSum / SAMPLES_PER_PIXEL, blueSum / SAMPLES_PER_PIXEL, redSum / SAMPLES_PER_PIXEL)
    }
}
