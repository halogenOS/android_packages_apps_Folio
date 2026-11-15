// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.markup.AnnotationId
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.ShapePoints
import org.halogenos.apps.folio.edit.tools.markup.FreehandTrace
import org.halogenos.apps.folio.edit.tools.markup.MarkupAddition
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.edit.MarkupPen

internal typealias TopmostAnnotation = (MarkupAnnotations, MarkupPoint) -> MarkupAnnotation?

private fun VideoDocument.withMarkup(scope: EditScope, change: (MarkupAnnotations) -> MarkupAnnotations) =
    with(MarkupModule, scope, change(modules.effective(MarkupModule, scope)))

private fun VideoDocument.withDrawing(scope: EditScope, id: AnnotationId, change: (MarkupDrawing) -> MarkupDrawing) =
    withMarkup(scope) { markup ->
        val changed = markup.annotations.map { if (it.id == id) it.copy(drawing = change(it.drawing)) else it }
        markup.withAnnotations(changed)
    }

internal fun VideoDocument.withoutAnnotation(selection: MarkupSelection): VideoDocument =
    withMarkup(selection.scope) { markup ->
        if (markup.annotations.any { it.id == selection.id }) markup.remove(selection.id) else markup
    }

internal sealed class MarkupGesture(protected val scope: EditScope) {
    abstract val selected: MarkupSelection?

    abstract fun started(document: VideoDocument): VideoDocument

    abstract fun movedTo(document: VideoDocument, point: MarkupPoint): VideoDocument

    open fun finished(document: VideoDocument): VideoDocument = document

    class DrawStroke(
        scope: EditScope,
        private val first: MarkupDrawing,
        private val frame: PixelSize,
    ) : MarkupGesture(scope) {
        private val trace = FreehandTrace(first.points.first())
        private var drawn: AnnotationId? = null

        override val selected: MarkupSelection? get() = null

        override fun started(document: VideoDocument): VideoDocument =
            when (val addition = MarkupModule.add(document, scope, first)) {
                is MarkupAddition.Added -> addition.document.also { drawn = addition.id }
                is MarkupAddition.Refused -> document
            }

        override fun movedTo(document: VideoDocument, point: MarkupPoint): VideoDocument {
            trace += point
            val points = if (first.shape.freehand) trace.points else listOf(trace.first, trace.latest)
            return drawnAs(document, points)
        }

        override fun finished(document: VideoDocument): VideoDocument =
            if (first.shape.freehand) drawnAs(document, MarkupModule.boundedStroke(trace.points, frame)) else document

        private fun drawnAs(document: VideoDocument, points: List<MarkupPoint>): VideoDocument {
            val id = drawn ?: return document
            return document.withDrawing(scope, id) { it.copy(points = points) }
        }
    }

    class EraseStroke(
        scope: EditScope,
        private val first: MarkupPoint,
        private val topmost: TopmostAnnotation,
    ) : MarkupGesture(scope) {
        override val selected: MarkupSelection? get() = null

        override fun started(document: VideoDocument): VideoDocument = movedTo(document, first)

        override fun movedTo(document: VideoDocument, point: MarkupPoint): VideoDocument =
            topmost(document.modules.effective(MarkupModule, scope), point)
                ?.let { document.withoutAnnotation(MarkupSelection(scope, it.id)) }
                ?: document
    }

    class MoveSelection(
        scope: EditScope,
        private val first: MarkupPoint,
        private val origin: MarkupAnnotation?,
    ) : MarkupGesture(scope) {
        override val selected: MarkupSelection? = origin?.let { MarkupSelection(scope, it.id) }

        override fun started(document: VideoDocument): VideoDocument = document

        override fun movedTo(document: VideoDocument, point: MarkupPoint): VideoDocument =
            origin?.let { document.withDrawing(scope, it.id) { _ -> it.drawing.drag(first, point) } } ?: document
    }
}

internal sealed interface MarkupTouch {
    data class Gesture(val gesture: MarkupGesture) : MarkupTouch

    data class PlaceText(val dialog: MarkupDialog.Text) : MarkupTouch
}

internal fun MarkupPen.touch(
    document: VideoDocument,
    scope: EditScope,
    first: MarkupPoint,
    frame: PixelSize,
    topmost: TopmostAnnotation,
): MarkupTouch = when (val action = action) {
    is MarkupAction.Draw -> when (action.shape.points) {
        ShapePoints.FREEHAND -> MarkupTouch.Gesture(
            MarkupGesture.DrawStroke(scope, drawing(action.shape, listOf(first)), frame),
        )
        ShapePoints.TWO_ENDS -> MarkupTouch.Gesture(
            MarkupGesture.DrawStroke(scope, drawing(action.shape, listOf(first, first)), frame),
        )
        ShapePoints.ANCHOR -> MarkupTouch.PlaceText(MarkupDialog.Text(scope, first))
    }
    MarkupAction.Erase -> MarkupTouch.Gesture(MarkupGesture.EraseStroke(scope, first, topmost))
    MarkupAction.Select -> MarkupTouch.Gesture(
        MarkupGesture.MoveSelection(scope, first, topmost(document.modules.effective(MarkupModule, scope), first)),
    )
}
