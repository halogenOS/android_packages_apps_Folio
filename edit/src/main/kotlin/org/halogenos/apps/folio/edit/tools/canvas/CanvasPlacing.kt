// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.canvas

import kotlin.math.abs
import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.fractionInFixedPoint
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.geometry.CanvasSpec
import org.halogenos.apps.folio.edit.render.contentScale
import org.halogenos.apps.folio.edit.render.placedIn

data class CanvasVector(val x: Int, val y: Int) {
    companion object {
        val FRAME_CENTRE = CanvasVector(FIXED_POINT_UNIT / 2, FIXED_POINT_UNIT / 2)

        fun ofFraction(x: Float, y: Float) = CanvasVector(x.fractionInFixedPoint(), y.fractionInFixedPoint())
    }
}

private enum class CanvasAxis(
    val length: (PixelSize) -> Int,
    val offset: (CanvasPlacement) -> Int,
    val along: (CanvasVector) -> Int,
) {
    ACROSS(PixelSize::width, CanvasPlacement::offsetX, CanvasVector::x),
    DOWN(PixelSize::height, CanvasPlacement::offsetY, CanvasVector::y),
}

class CanvasPlacing(private val content: PixelSize, private val frame: PixelSize) {
    fun panned(spec: CanvasSpec, by: CanvasVector): CanvasSpec {
        val placed = spec.placedIn(content, frame)
        return placed.withOffsets { axis -> axis.offset(placed.placement) + axis.along(by) }
    }

    fun zoomed(spec: CanvasSpec, factor: Float, focus: CanvasVector): CanvasSpec {
        val placed = spec.placedIn(content, frame)
        val zoomPerMille = (placed.placement.zoomPerMille * factor).roundToInt().coerceIn(CanvasPlacement.ZOOM_RANGE)
        val zoomed = placed.copy(placement = placed.placement.copy(zoomPerMille = zoomPerMille))
        val ratio = zoomPerMille.toDouble() / placed.placement.zoomPerMille
        return zoomed.withOffsets { axis ->
            val start = centredStart(placed, axis) + axis.offset(placed.placement)
            val pivot = axis.along(focus)
            (pivot - (pivot - start) * ratio - centredStart(zoomed, axis)).toInt()
        }
    }

    fun snapped(spec: CanvasSpec, tolerance: CanvasVector): CanvasSpec {
        val placed = spec.placedIn(content, frame)
        return placed.withOffsets { axis ->
            val offset = axis.offset(placed.placement)
            val edge = centredStart(placed, axis)
            listOf(0, edge, -edge)
                .filter { abs(it - offset) <= axis.along(tolerance) }
                .minByOrNull { abs(it - offset) }
                ?: offset
        }
    }

    private fun centredStart(spec: CanvasSpec, axis: CanvasAxis): Int {
        val length = axis.length(frame)
        val scaled = axis.length(content) * spec.contentScale(content, frame)
        return ((length - scaled) * FIXED_POINT_UNIT / length / 2).toInt()
    }

    private fun CanvasSpec.withOffsets(offset: (CanvasAxis) -> Int): CanvasSpec {
        val moved = placement.copy(offsetX = offset(CanvasAxis.ACROSS), offsetY = offset(CanvasAxis.DOWN))
        return copy(placement = moved).placedIn(content, frame)
    }
}
