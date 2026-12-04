// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import kotlin.math.roundToInt
import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT

enum class CropCorner(val movesLeft: Boolean, val movesTop: Boolean) {
    TOP_LEFT(movesLeft = true, movesTop = true),
    TOP_RIGHT(movesLeft = false, movesTop = true),
    BOTTOM_RIGHT(movesLeft = false, movesTop = false),
    BOTTOM_LEFT(movesLeft = true, movesTop = false),
}

@Serializable
data class CropRegion(
    @Required val left: Int = 0,
    @Required val top: Int = 0,
    @Required val right: Int = FIXED_POINT_UNIT,
    @Required val bottom: Int = FIXED_POINT_UNIT,
) {
    init {
        require(left >= 0 && top >= 0 && right <= FIXED_POINT_UNIT && bottom <= FIXED_POINT_UNIT) {
            "A crop lies inside the frame"
        }
        require(left < right && top < bottom) { "A crop keeps an area" }
    }

    val width: Int get() = right - left

    val height: Int get() = bottom - top

    val full: Boolean get() = this == FULL

    fun mirroredHorizontally(): CropRegion = copy(left = FIXED_POINT_UNIT - right, right = FIXED_POINT_UNIT - left)

    fun mirroredVertically(): CropRegion = copy(top = FIXED_POINT_UNIT - bottom, bottom = FIXED_POINT_UNIT - top)

    fun move(dx: Int, dy: Int): CropRegion {
        val x = dx.coerceIn(-left, FIXED_POINT_UNIT - right)
        val y = dy.coerceIn(-top, FIXED_POINT_UNIT - bottom)
        return CropRegion(left + x, top + y, right + x, bottom + y)
    }

    fun resize(corner: CropCorner, x: Int, y: Int): CropRegion {
        val horizontal =
            if (corner.movesLeft) copy(left = x.coerceIn(0, right - MIN_SIZE))
            else copy(right = x.coerceIn(left + MIN_SIZE, FIXED_POINT_UNIT))
        return if (corner.movesTop) horizontal.copy(top = y.coerceIn(0, bottom - MIN_SIZE))
        else horizontal.copy(bottom = y.coerceIn(top + MIN_SIZE, FIXED_POINT_UNIT))
    }

    fun resizeLocked(corner: CropCorner, x: Int, y: Int): CropRegion {
        val ratio = width.toDouble() / height
        val anchorX = if (corner.movesLeft) right else left
        val anchorY = if (corner.movesTop) bottom else top
        val sx = if (corner.movesLeft) -1 else 1
        val sy = if (corner.movesTop) -1 else 1
        val maxWidth = if (corner.movesLeft) anchorX else FIXED_POINT_UNIT - anchorX
        val maxHeight = if (corner.movesTop) anchorY else FIXED_POINT_UNIT - anchorY
        val requested = maxOf(((x - anchorX) * sx).toDouble(), (y - anchorY) * sy * ratio)
        val widest = minOf(maxWidth.toDouble(), maxHeight * ratio)
        val nextWidth = requested.coerceIn(minOf(MIN_SIZE.toDouble(), widest), widest)
        val nextX = (anchorX + nextWidth * sx).roundToInt()
        val nextY = (anchorY + nextWidth / ratio * sy).roundToInt()
        return CropRegion(minOf(anchorX, nextX), minOf(anchorY, nextY), maxOf(anchorX, nextX), maxOf(anchorY, nextY))
    }

    companion object {
        private const val MIN_SIZE = FIXED_POINT_UNIT / 20

        val FULL = CropRegion()

        fun fit(aspect: AspectRatio, image: AspectRatio): CropRegion {
            val relative = aspect.value / image.value
            val width = minOf(1.0, relative)
            val height = minOf(1.0, 1.0 / relative)
            fun bound(fraction: Double) = (fraction * FIXED_POINT_UNIT).roundToInt()
            return CropRegion(
                left = bound((1 - width) / 2),
                top = bound((1 - height) / 2),
                right = bound((1 + width) / 2),
                bottom = bound((1 + height) / 2),
            )
        }
    }
}

@Serializable
enum class CropAspect(private val fixed: AspectRatio?) {
    @SerialName("freeform")
    FREEFORM(null),

    @SerialName("original")
    ORIGINAL(null),

    @SerialName("1:1")
    SQUARE(AspectRatio.SQUARE),

    @SerialName("3:4")
    PORTRAIT_3_4(AspectRatio(3, 4)),

    @SerialName("4:3")
    LANDSCAPE_4_3(AspectRatio(4, 3)),

    @SerialName("16:9")
    LANDSCAPE_16_9(AspectRatio(16, 9)),
    ;

    fun ratio(original: AspectRatio): AspectRatio? = if (this == ORIGINAL) original else fixed
}

enum class CropAdjustment(val range: IntRange) {
    STRAIGHTEN(-4_500..4_500),
    VERTICAL(-FIXED_POINT_UNIT..FIXED_POINT_UNIT),
    HORIZONTAL(-FIXED_POINT_UNIT..FIXED_POINT_UNIT),
}
