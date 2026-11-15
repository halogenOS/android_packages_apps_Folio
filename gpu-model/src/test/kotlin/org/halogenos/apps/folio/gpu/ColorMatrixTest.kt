// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.edit.video.ColorRange
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ColorMatrixTest {
    @Test
    fun convertingToYuvAndBackGivesTheColorAgain() {
        for ((kr, kb) in listOf(0.2126 to 0.0722, 0.299 to 0.114)) {
            for (range in listOf(ColorRange.FULL, ColorRange.LIMITED)) {
                val matrix = ColorMatrix(YuvEncoding(kr, kb, range))
                val identity = multiply(matrix.toRgb, matrix.toYuv)
                assertArrayEquals(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0), identity, 1e-9)
            }
        }
    }

    @Test
    fun limitedRangeSamplesBlackAndWhiteAtTheirFeetAndHeads() {
        val matrix = ColorMatrix(YuvEncoding(kr = 0.2126, kb = 0.0722, ColorRange.LIMITED))
        val black = apply(matrix.toYuv, listOf(0.0, 0.0, 0.0)).zip(matrix.offset) { a, b -> a + b }
        val white = apply(matrix.toYuv, listOf(1.0, 1.0, 1.0)).zip(matrix.offset) { a, b -> a + b }
        assertArrayEquals(doubleArrayOf(16.0, 128.0, 128.0), black.map { it * 255 }.toDoubleArray(), 1e-9)
        assertArrayEquals(doubleArrayOf(235.0, 128.0, 128.0), white.map { it * 255 }.toDoubleArray(), 1e-9)
        val redSamples = listOf(63.0, 102.0, 240.0).zip(matrix.offset) { sample, foot -> sample / 255 - foot }
        assertArrayEquals(doubleArrayOf(1.0, 0.0, 0.0), apply(matrix.toRgb, redSamples).toDoubleArray(), 0.01)
    }

    @Test
    fun anEncodingNamesItsSampleRange() {
        assertThrows(IllegalArgumentException::class.java) { YuvEncoding(0.2126, 0.0722, ColorRange.UNSPECIFIED) }
    }

    private fun multiply(left: List<Double>, right: List<Double>): DoubleArray =
        DoubleArray(9) { index ->
            val column = index / 3
            val row = index % 3
            (0 until 3).sumOf { left[it * 3 + row] * right[column * 3 + it] }
        }

    private fun apply(matrix: List<Double>, vector: List<Double>): List<Double> =
        (0 until 3).map { row -> (0 until 3).sumOf { matrix[it * 3 + row] * vector[it] } }
}
