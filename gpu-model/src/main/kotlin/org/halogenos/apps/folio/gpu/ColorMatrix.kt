// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.edit.video.ColorRange

private const val SAMPLE_STEPS = 255.0
private const val LIMITED_LUMA_STEPS = 219.0
private const val LIMITED_CHROMA_STEPS = 224.0
private const val LIMITED_LUMA_FOOT = 16.0
private const val CHROMA_ZERO = 128.0
private const val HALF = 0.5
private const val SIDE = 3

internal class SampleScale(val luma: Double, val chroma: Double, val foot: Double)

data class YuvEncoding(val kr: Double, val kb: Double, val range: ColorRange) {
    init {
        require(kr > 0 && kb > 0 && kr + kb < 1) { "Luma weights $kr and $kb leave no green" }
    }

    internal val scale: SampleScale = when (range) {
        ColorRange.FULL -> SampleScale(luma = 1.0, chroma = 1.0, foot = 0.0)
        ColorRange.LIMITED -> SampleScale(
            luma = SAMPLE_STEPS / LIMITED_LUMA_STEPS,
            chroma = SAMPLE_STEPS / LIMITED_CHROMA_STEPS,
            foot = LIMITED_LUMA_FOOT / SAMPLE_STEPS,
        )
        ColorRange.UNSPECIFIED -> throw IllegalArgumentException("A YUV encoding names its sample range")
    }
}

class ColorMatrix(encoding: YuvEncoding) {
    val toRgb: List<Double>
    val toYuv: List<Double>
    val offset: List<Double>

    init {
        val kr = encoding.kr
        val kb = encoding.kb
        val kg = 1 - kr - kb
        val luma = encoding.scale.luma
        val chroma = encoding.scale.chroma
        toRgb = columnMajor(
            listOf(luma, 0.0, 2 * (1 - kr) * chroma),
            listOf(luma, -2 * kb * (1 - kb) / kg * chroma, -2 * kr * (1 - kr) / kg * chroma),
            listOf(luma, 2 * (1 - kb) * chroma, 0.0),
        )
        toYuv = columnMajor(
            listOf(kr / luma, kg / luma, kb / luma),
            listOf(-kr / (2 * (1 - kb)) / chroma, -kg / (2 * (1 - kb)) / chroma, HALF / chroma),
            listOf(HALF / chroma, -kg / (2 * (1 - kr)) / chroma, -kb / (2 * (1 - kr)) / chroma),
        )
        offset = listOf(encoding.scale.foot, CHROMA_ZERO / SAMPLE_STEPS, CHROMA_ZERO / SAMPLE_STEPS)
    }

    private fun columnMajor(vararg rows: List<Double>): List<Double> =
        (0 until SIDE).flatMap { column -> rows.map { it[column] } }
}
