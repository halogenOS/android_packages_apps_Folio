// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.edit

import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.fractionInFixedPoint
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape

private const val TEXT_SHARE_OF_SHORT_SIDE = 0.035f
private const val TEXT_SIZE_PER_STROKE = 5f
private const val ARROW_HEAD_PER_STROKE = 4f
private const val ARROW_HEAD_SHARE_OF_SHORT_SIDE = 0.04f
private const val ARROW_HEAD_ANGLE_RADIANS = 0.55

internal fun MarkupShape.toPaintCap(): Paint.Cap =
    when (this) {
        MarkupShape.HIGHLIGHTER -> Paint.Cap.SQUARE
        MarkupShape.PEN, MarkupShape.PENCIL, MarkupShape.LINE, MarkupShape.ARROW, MarkupShape.RECTANGLE,
        MarkupShape.ELLIPSE, MarkupShape.TEXT, MarkupShape.REDACT -> Paint.Cap.ROUND
    }

class AnnotationLayout(private val frame: PixelSize) {
    private val shortSide = frame.shortSide.toFloat()

    fun at(point: MarkupPoint) =
        PointF(point.x.toFloat() / FIXED_POINT_UNIT * frame.width, point.y.toFloat() / FIXED_POINT_UNIT * frame.height)

    fun pointAt(x: Float, y: Float): MarkupPoint? {
        val fixedX = (x / frame.width).fractionInFixedPoint()
        val fixedY = (y / frame.height).fractionInFixedPoint()
        if (fixedX !in MarkupPoint.COORDINATES || fixedY !in MarkupPoint.COORDINATES) return null
        return MarkupPoint(fixedX, fixedY)
    }

    fun strokeWidth(drawing: MarkupDrawing): Float =
        maxOf(1f, drawing.widthShare * shortSide) * drawing.shape.widthFactor

    fun textPaint(drawing: MarkupDrawing) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textSize = maxOf(shortSide * TEXT_SHARE_OF_SHORT_SIDE, strokeWidth(drawing) * TEXT_SIZE_PER_STROKE)
    }

    fun span(drawing: MarkupDrawing): RectF {
        val first = at(drawing.points.first())
        val last = at(drawing.points.last())
        return RectF(minOf(first.x, last.x), minOf(first.y, last.y), maxOf(first.x, last.x), maxOf(first.y, last.y))
    }

    fun arrowHead(drawing: MarkupDrawing): List<PointF> {
        val first = at(drawing.points.first())
        val last = at(drawing.points.last())
        val angle = atan2((last.y - first.y).toDouble(), (last.x - first.x).toDouble())
        val length = maxOf(strokeWidth(drawing) * ARROW_HEAD_PER_STROKE, shortSide * ARROW_HEAD_SHARE_OF_SHORT_SIDE)
        return listOf(-ARROW_HEAD_ANGLE_RADIANS, ARROW_HEAD_ANGLE_RADIANS).map { side ->
            PointF(last.x - (cos(angle + side) * length).toFloat(), last.y - (sin(angle + side) * length).toFloat())
        }
    }

    fun bounds(drawing: MarkupDrawing): RectF =
        when (drawing.shape) {
            MarkupShape.TEXT -> {
                val anchor = at(drawing.points.first())
                val paint = textPaint(drawing)
                val metrics = paint.fontMetrics
                RectF(
                    anchor.x,
                    anchor.y + metrics.ascent,
                    anchor.x + paint.measureText(drawing.text.orEmpty()),
                    anchor.y + metrics.descent,
                )
            }
            else -> {
                val points = drawing.points.map(::at)
                val margin = strokeWidth(drawing) / 2
                RectF(
                    points.minOf { it.x } - margin,
                    points.minOf { it.y } - margin,
                    points.maxOf { it.x } + margin,
                    points.maxOf { it.y } + margin,
                )
            }
        }

    fun topmostAt(markup: MarkupAnnotations, point: MarkupPoint, tolerance: Float): MarkupAnnotation? =
        markup.annotations.lastOrNull { hits(it.drawing, at(point), tolerance) }

    fun hits(drawing: MarkupDrawing, position: PointF, tolerance: Float): Boolean {
        val reach = tolerance + strokeWidth(drawing) / 2
        val span = span(drawing)
        fun near(start: PointF, end: PointF) = distance(position, start, end) <= reach
        fun inside(rect: RectF) = RectF(rect).apply { inset(-tolerance, -tolerance) }.contains(position.x, position.y)
        val first = at(drawing.points.first())
        val last = at(drawing.points.last())
        return when (drawing.shape) {
            MarkupShape.TEXT -> inside(bounds(drawing))
            MarkupShape.REDACT -> inside(span)
            MarkupShape.RECTANGLE -> span.corners().let { corners ->
                corners.zip(corners.drop(1) + corners.first()).any { (start, end) -> near(start, end) }
            }
            MarkupShape.ELLIPSE -> nearEllipse(span, position, reach) || (span.isEmpty && near(first, last))
            MarkupShape.ARROW -> near(first, last) || arrowHead(drawing).any { near(last, it) }
            MarkupShape.LINE -> near(first, last)
            MarkupShape.PEN, MarkupShape.PENCIL, MarkupShape.HIGHLIGHTER -> drawing.points.map(::at).let { points ->
                points.zipWithNext().any { (start, end) -> near(start, end) } || near(first, first)
            }
        }
    }
}

private fun RectF.corners() = listOf(PointF(left, top), PointF(right, top), PointF(right, bottom), PointF(left, bottom))

private fun nearEllipse(span: RectF, position: PointF, reach: Float): Boolean {
    val radiusX = span.width() / 2
    val radiusY = span.height() / 2
    if (radiusX <= 0f || radiusY <= 0f) return false
    val x = (position.x - span.centerX()) / radiusX
    val y = (position.y - span.centerY()) / radiusY
    return abs(sqrt(x * x + y * y) - 1f) * minOf(radiusX, radiusY) <= reach
}

private fun distance(position: PointF, start: PointF, end: PointF): Float {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    val along = if (lengthSquared == 0f) {
        0f
    } else {
        (((position.x - start.x) * dx + (position.y - start.y) * dy) / lengthSquared).coerceIn(0f, 1f)
    }
    return hypot(position.x - start.x - along * dx, position.y - start.y - along * dy)
}
