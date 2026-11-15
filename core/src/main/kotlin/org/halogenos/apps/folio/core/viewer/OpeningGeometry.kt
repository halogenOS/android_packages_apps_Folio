// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.viewer

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PhotoSource(val tile: Rect, val visible: Rect, val radius: Float)

data class PhotoFrame(val image: Rect, val tile: Rect, val visible: Rect, val radius: Float)

object OpeningGeometry {
    fun fit(image: Extent, bounds: Rect): Rect =
        scaled(image, bounds, min(bounds.width / image.width, bounds.height / image.height))

    fun cover(image: Extent, bounds: Rect): Rect =
        scaled(image, bounds, max(bounds.width / image.width, bounds.height / image.height))

    fun opening(image: Extent, viewport: Extent, origin: Point, source: PhotoSource, progress: Float): PhotoFrame {
        val tile = source.tile.translate(-origin)
        val visible = source.visible.translate(-origin)
        val target = fit(image, Rect(Point.ORIGIN, viewport))
        val amount = progress.coerceIn(0f, 1f)
        return PhotoFrame(
            thumbnail(image, tile).mix(target, amount),
            tile.mix(target, amount),
            visible.mix(target, amount),
            source.radius * (1f - amount),
        )
    }

    private fun thumbnail(image: Extent, tile: Rect): Rect {
        val covered = cover(image, tile)
        val width = covered.width.roundToInt()
        val height = covered.height.roundToInt()
        val inset = Point(
            ((tile.width.roundToInt() - width) / 2f).roundToInt().toFloat(),
            ((tile.height.roundToInt() - height) / 2f).roundToInt().toFloat(),
        )
        return Rect(tile.topLeft + inset, Extent(width.toFloat(), height.toFloat()))
    }

    private fun scaled(image: Extent, bounds: Rect, scale: Float): Rect {
        val size = Extent(image.width * scale, image.height * scale)
        return Rect(bounds.center - Point(size.width / 2f, size.height / 2f), size)
    }
}
