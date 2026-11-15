// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import kotlin.math.floor
import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.fixtures.InspectionFrames
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.halogenos.apps.folio.gpu.YuvPlane
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.testing.Difference
import org.halogenos.apps.folio.gpu.testing.RgbChannel
import org.halogenos.apps.folio.gpu.testing.addRgb
import org.halogenos.apps.folio.gpu.testing.get
import org.halogenos.apps.folio.gpu.testing.sample
import org.halogenos.apps.folio.gpu.testing.size

private const val SAMPLE_MASK = 0xff
private const val MAX_SAMPLE = 255f
private const val LUMA_FOOT = 16f
private const val LUMA_STEPS = 219f
private const val CHROMA_ZERO = 128f
private const val CHROMA_STEPS = 224f
private const val CHROMA_SUBSAMPLING = 2
private const val CHROMA_ROW_SITE = 0.25f

val BT601_LIMITED = YuvEncoding(kr = 0.299, kb = 0.114, range = ColorRange.LIMITED)

val BT709_LIMITED = YuvEncoding(kr = 0.2126, kb = 0.0722, range = ColorRange.LIMITED)

private val indexRow = InspectionFrames.blockRows.let { (it.first + it.last) / 2 }

operator fun YuvPlane.get(x: Int, y: Int): Int = samples.get(y * size.width + x).toInt() and SAMPLE_MASK

fun YuvPlane.fill(sample: (x: Int, y: Int) -> Int) {
    for (y in 0 until size.height) for (x in 0 until size.width) samples.put(y * size.width + x, sample(x, y).toByte())
}

fun yuvPlanes(size: PixelSize, luma: (x: Int, y: Int) -> Int, blue: Int, red: Int): YuvPlanes =
    YuvPlanes(size).apply {
        y.fill(luma)
        u.fill { _, _ -> blue }
        v.fill { _, _ -> red }
    }

fun YuvPlanes.inspectionIndex(): Int = InspectionFrames.indexOf { column -> y[column, indexRow] }

fun ArgbImage.inspectionIndex(): Int =
    InspectionFrames.indexOf { column -> RgbChannel.entries.sumOf { this[column, indexRow].sample(it) } / 3 }

fun List<Difference>.addPlanes(expected: YuvPlanes, actual: YuvPlanes) {
    require(expected.size == actual.size) { "${expected.size} is compared with ${actual.size}" }
    zip(expected.planes.zip(actual.planes)).forEach { (difference, planes) ->
        val (wanted, got) = planes
        for (y in 0 until wanted.size.height) {
            for (x in 0 until wanted.size.width) difference.add(wanted[x, y], got[x, y])
        }
    }
}

fun Difference.addRgb(frame: YuvPlanes, readback: ArgbImage, encoding: YuvEncoding) {
    require(encoding.range == ColorRange.LIMITED) { "The reference reads limited-range samples" }
    val kr = encoding.kr.toFloat()
    val kb = encoding.kb.toFloat()
    for (row in 0 until frame.size.height) {
        val chromaRow = (row / CHROMA_SUBSAMPLING.toFloat() - CHROMA_ROW_SITE).coerceAtLeast(0f)
        for (x in 0 until frame.size.width) {
            val chromaColumn = x / CHROMA_SUBSAMPLING.toFloat()
            val luma = (frame.y[x, row] - LUMA_FOOT) / LUMA_STEPS
            val blue = luma + 2f * (1f - kb) * (frame.u.bilinear(chromaColumn, chromaRow) - CHROMA_ZERO) / CHROMA_STEPS
            val red = luma + 2f * (1f - kr) * (frame.v.bilinear(chromaColumn, chromaRow) - CHROMA_ZERO) / CHROMA_STEPS
            val green = (luma - kr * red - kb * blue) / (1f - kr - kb)
            val shown = readback[x, row]
            add(red.toSample(), shown.sample(RgbChannel.RED))
            add(green.toSample(), shown.sample(RgbChannel.GREEN))
            add(blue.toSample(), shown.sample(RgbChannel.BLUE))
        }
    }
}

private fun Float.toSample(): Int = (coerceIn(0f, 1f) * MAX_SAMPLE).roundToInt()

private fun YuvPlane.bilinear(x: Float, y: Float): Float {
    val left = floor(x).toInt()
    val top = floor(y).toInt()
    val right = minOf(left + 1, size.width - 1)
    val bottom = minOf(top + 1, size.height - 1)
    val across = x - left
    val down = y - top
    val upper = this[left, top] * (1f - across) + this[right, top] * across
    val lower = this[left, bottom] * (1f - across) + this[right, bottom] * across
    return upper * (1f - down) + lower * down
}
