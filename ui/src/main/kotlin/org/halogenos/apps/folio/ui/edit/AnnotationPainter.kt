// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.edit

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.roundToInt
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupShape

private const val OPAQUE = 255

fun Canvas.drawAnnotations(annotations: List<MarkupAnnotation>, layout: AnnotationLayout) {
    annotations.forEach { drawAnnotation(it.drawing, layout) }
}

private fun Canvas.drawAnnotation(drawing: MarkupDrawing, layout: AnnotationLayout) {
    val first = layout.at(drawing.points.first())
    val last = layout.at(drawing.points.last())
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = drawing.shape.toPaintCap()
        strokeWidth = layout.strokeWidth(drawing)
        color = drawing.color.value
        alpha = (drawing.opacity * drawing.shape.alpha * OPAQUE).roundToInt()
    }
    when (drawing.shape) {
        MarkupShape.PEN, MarkupShape.PENCIL, MarkupShape.HIGHLIGHTER -> {
            val points = drawing.points.map(layout::at)
            val path = Path().apply {
                moveTo(first.x, first.y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            if (points.size == 1) drawPoint(first.x, first.y, stroke) else drawPath(path, stroke)
        }
        MarkupShape.LINE -> drawLine(first.x, first.y, last.x, last.y, stroke)
        MarkupShape.ARROW -> {
            drawLine(first.x, first.y, last.x, last.y, stroke)
            layout.arrowHead(drawing).forEach { drawLine(last.x, last.y, it.x, it.y, stroke) }
        }
        MarkupShape.RECTANGLE -> drawRect(layout.span(drawing), stroke)
        MarkupShape.ELLIPSE -> drawOval(layout.span(drawing), stroke)
        MarkupShape.REDACT -> drawRect(layout.span(drawing), Paint().apply { color = Color.BLACK })
        MarkupShape.TEXT -> {
            val text = layout.textPaint(drawing).apply {
                color = stroke.color
                alpha = stroke.alpha
            }
            drawText(drawing.text.orEmpty(), first.x, first.y, text)
        }
    }
}
