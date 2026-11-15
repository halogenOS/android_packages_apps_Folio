// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.markup

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.Argb

enum class ShapePoints {
    FREEHAND,
    ANCHOR,
    TWO_ENDS,
}

private const val OPAQUE = 1f
private const val PENCIL_ALPHA = 0.65f
private const val HIGHLIGHTER_ALPHA = 0.35f
private const val STROKE_WIDTH = 1f
private const val HIGHLIGHTER_WIDTH = 3f

@Serializable
enum class MarkupShape(val points: ShapePoints, val alpha: Float, val widthFactor: Float) {
    @SerialName("pen")
    PEN(ShapePoints.FREEHAND, OPAQUE, STROKE_WIDTH),

    @SerialName("pencil")
    PENCIL(ShapePoints.FREEHAND, PENCIL_ALPHA, STROKE_WIDTH),

    @SerialName("highlighter")
    HIGHLIGHTER(ShapePoints.FREEHAND, HIGHLIGHTER_ALPHA, HIGHLIGHTER_WIDTH),

    @SerialName("line")
    LINE(ShapePoints.TWO_ENDS, OPAQUE, STROKE_WIDTH),

    @SerialName("arrow")
    ARROW(ShapePoints.TWO_ENDS, OPAQUE, STROKE_WIDTH),

    @SerialName("rectangle")
    RECTANGLE(ShapePoints.TWO_ENDS, OPAQUE, STROKE_WIDTH),

    @SerialName("ellipse")
    ELLIPSE(ShapePoints.TWO_ENDS, OPAQUE, STROKE_WIDTH),

    @SerialName("text")
    TEXT(ShapePoints.ANCHOR, OPAQUE, STROKE_WIDTH),

    @SerialName("redact")
    REDACT(ShapePoints.TWO_ENDS, OPAQUE, STROKE_WIDTH),
    ;

    val freehand: Boolean get() = points == ShapePoints.FREEHAND
}

val DEFAULT_MARKUP_COLOR = Argb(0xffff3b30.toInt())
