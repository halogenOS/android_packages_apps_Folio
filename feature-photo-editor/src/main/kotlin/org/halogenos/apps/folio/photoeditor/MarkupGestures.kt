// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.markup.ShapePoints
import org.halogenos.apps.folio.edit.markup.simplifyFreehand
import org.halogenos.apps.folio.ui.edit.MarkupAction

data class TextPlacement(val shape: MarkupShape, val anchor: MarkupPoint)

internal sealed class MarkupGesture {
    abstract fun extendTo(point: MarkupPoint)

    abstract fun end()

    sealed class UndoStepGesture(edit: PhotoEdit) : MarkupGesture() {
        private val gesture = edit.beginGesture()

        override fun end() = gesture.commit()
    }

    class DrawStroke(
        private val edit: PhotoEdit,
        shape: MarkupShape,
        first: MarkupPoint,
        private val trace: (List<MarkupPoint>, MarkupPoint) -> List<MarkupPoint>,
    ) : UndoStepGesture(edit) {
        private val drawn = edit.markup.nextId

        init {
            edit.select(null)
            val drawing = edit.pen.value.drawing(shape, trace(emptyList(), first))
            edit.update { it.copy(markup = it.markup.add(drawing)) }
        }

        override fun extendTo(point: MarkupPoint) =
            edit.replaceAnnotation(drawn) { it.copy(points = trace(it.points, point)) }
    }

    class EraseStroke(
        private val edit: PhotoEdit,
        first: MarkupPoint,
        private val topmostAt: (MarkupPoint) -> MarkupAnnotation?,
    ) : UndoStepGesture(edit) {
        init {
            edit.select(null)
            extendTo(first)
        }

        override fun extendTo(point: MarkupPoint) {
            topmostAt(point)?.let { erased -> edit.update { it.copy(markup = it.markup.remove(erased.id)) } }
        }
    }

    class MoveSelection(
        private val edit: PhotoEdit,
        private val first: MarkupPoint,
        topmostAt: (MarkupPoint) -> MarkupAnnotation?,
    ) : UndoStepGesture(edit) {
        private val selected = topmostAt(first)

        init {
            edit.select(selected?.id)
        }

        override fun extendTo(point: MarkupPoint) {
            selected?.let { origin -> edit.replaceAnnotation(origin.id) { origin.drawing.drag(first, point) } }
        }
    }

    class PlaceText(private val edit: PhotoEdit, private val placement: TextPlacement) : MarkupGesture() {
        override fun extendTo(point: MarkupPoint) = Unit

        override fun end() = edit.placeText(placement)
    }
}

internal fun MarkupAction.startGesture(
    edit: PhotoEdit,
    first: MarkupPoint,
    frame: PixelSize,
    topmostAt: (MarkupPoint) -> MarkupAnnotation?,
): MarkupGesture = when (this) {
    is MarkupAction.Draw -> when (shape.points) {
        ShapePoints.FREEHAND -> MarkupGesture.DrawStroke(edit, shape, first) { points, point ->
            simplifyFreehand(points + point, frame)
        }
        ShapePoints.TWO_ENDS -> MarkupGesture.DrawStroke(edit, shape, first) { _, point -> listOf(first, point) }
        ShapePoints.ANCHOR -> MarkupGesture.PlaceText(edit, TextPlacement(shape, first))
    }
    MarkupAction.Erase -> MarkupGesture.EraseStroke(edit, first, topmostAt)
    MarkupAction.Select -> MarkupGesture.MoveSelection(edit, first, topmostAt)
}
