// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.media

import kotlin.math.roundToInt

data class PixelSize(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "A pixel size needs both sides: ${width}x$height" }
    }

    val pixels: Long get() = width.toLong() * height

    val longSide: Int get() = maxOf(width, height)

    val shortSide: Int get() = minOf(width, height)

    val hasEvenSides: Boolean get() = width % 2 == 0 && height % 2 == 0

    val transposed: PixelSize get() = PixelSize(width = height, height = width)

    fun hasProportionsOf(other: PixelSize): Boolean = width.toLong() * other.height == height.toLong() * other.width

    fun scaledToFit(maxSide: Int): PixelSize {
        require(maxSide > 0) { "A size cannot fit within $maxSide" }
        val scale = minOf(1.0, maxSide.toDouble() / longSide)
        return PixelSize((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1))
    }
}
