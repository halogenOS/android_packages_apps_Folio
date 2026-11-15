// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.edit

import androidx.annotation.StringRes
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.markup.DEFAULT_MARKUP_COLOR
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.ui.R

sealed interface MarkupAction {
    data class Draw(val shape: MarkupShape) : MarkupAction

    data object Erase : MarkupAction

    data object Select : MarkupAction

    companion object {
        val GROUPS: List<List<MarkupAction>> =
            listOf(listOf(Select, Erase)) + MarkupShape.entries.groupBy { it.points }.values.map { it.map(::Draw) }
    }
}

data class MarkupPen(
    val action: MarkupAction = MarkupAction.Draw(MarkupShape.PEN),
    val color: Argb = DEFAULT_MARKUP_COLOR,
    val widthPerMille: Int = MarkupDrawing.DEFAULT_WIDTH_PER_MILLE,
    val opacityPerMille: Int = MarkupDrawing.MAX_OPACITY_PER_MILLE,
) {
    fun drawing(shape: MarkupShape, points: List<MarkupPoint>, text: String? = null) =
        MarkupDrawing(shape, points, color, widthPerMille, opacityPerMille, text)
}

enum class StrokeProperty(
    @param:StringRes val label: Int,
    val scale: RulerScale,
    val read: (MarkupPen) -> Int,
    val write: (MarkupPen, Int) -> MarkupPen,
) {
    WIDTH(
        R.string.markup_stroke_width,
        RulerScale(MarkupDrawing.WIDTH_RANGE, step = 1, unit = 1),
        MarkupPen::widthPerMille,
        { pen, value -> pen.copy(widthPerMille = value) },
    ),
    OPACITY(
        R.string.markup_opacity,
        RulerScale.percentOf(MarkupDrawing.OPACITY_RANGE, halfSteps = true),
        MarkupPen::opacityPerMille,
        { pen, value -> pen.copy(opacityPerMille = value) },
    ),
}
