// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.media

data class AspectRatio(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "An aspect ratio is positive: $width:$height" }
    }

    val value: Double get() = width.toDouble() / height

    val wide: Boolean get() = width >= height

    companion object {
        val SQUARE = AspectRatio(1, 1)

        fun of(size: PixelSize) = AspectRatio(size.width, size.height)
    }
}
