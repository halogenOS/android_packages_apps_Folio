// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.withClip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.geometry.GeometryRecipe
import org.halogenos.apps.folio.edit.geometry.GeometryTransform
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.edit.geometry.ProjectivePoint
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.photoeditor.extensions.org.halogenos.apps.folio.edit.geometry.toMatrix
import org.halogenos.apps.folio.ui.edit.AnnotationLayout
import org.halogenos.apps.folio.ui.edit.drawAnnotations
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.fittedInside

private val hitTolerance = 12.dp
private val selectionMargin = 8.dp
private val selectionLine = 1.dp

private class MarkupPlacement(val transform: GeometryTransform, val layout: AnnotationLayout, val bounds: Rect) {
    val fit: Float get() = bounds.width / transform.width

    fun pointAt(position: Offset): MarkupPoint? {
        val x = (position.x - bounds.left) / fit
        val y = (position.y - bounds.top) / fit
        if (x !in 0f..transform.width.toFloat() || y !in 0f..transform.height.toFloat()) return null
        val source = transform.outputToSource.map(ProjectivePoint(x.toDouble(), y.toDouble()))
        return layout.pointAt(source.x.toFloat(), source.y.toFloat())
    }

    fun topmostAt(point: MarkupPoint, markup: MarkupAnnotations, tolerance: Float): MarkupAnnotation? =
        layout.topmostAt(markup, point, tolerance / fit)

    fun selection(drawing: MarkupDrawing, margin: Float): Rect {
        val outline = RectF(layout.bounds(drawing))
        transform.sourceToOutput.toMatrix().mapRect(outline)
        return Rect(
            bounds.left + outline.left * fit - margin,
            bounds.top + outline.top * fit - margin,
            bounds.left + outline.right * fit + margin,
            bounds.top + outline.bottom * fit + margin,
        )
    }
}

@Composable
internal fun MarkupOverlay(edit: PhotoEdit, frame: PixelSize, geometry: GeometryRecipe, markup: MarkupAnnotations) {
    val pen by edit.pen.collectAsStateWithLifecycle()
    val selected by edit.selectedAnnotation.collectAsStateWithLifecycle()
    val transform = remember(frame, geometry) { ProjectiveGeometry.create(frame.width, frame.height, geometry) }
    val layout = remember(frame) { AnnotationLayout(frame) }
    val image = Size(transform.width.toFloat(), transform.height.toFloat())
    val label = stringResource(R.string.editor_markup)
    Canvas(
        Modifier.fillMaxSize()
            .semantics { contentDescription = label }
            .pointerInput(edit, transform, pen.action) {
                val placement = MarkupPlacement(transform, layout, image.fittedInside(size.toSize()))
                val tolerance = hitTolerance.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val first = placement.pointAt(down.position) ?: return@awaitEachGesture
                    down.consume()
                    val gesture = edit.pen.value.action.startGesture(edit, first, frame) { point ->
                        placement.topmostAt(point, edit.markup, tolerance)
                    }
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            placement.pointAt(pointer.position)?.let(gesture::extendTo)
                            pointer.consume()
                        } while (pointer.pressed)
                    } finally {
                        gesture.end()
                    }
                }
            },
    ) {
        val placement = MarkupPlacement(transform, layout, image.fittedInside(size))
        val bounds = placement.bounds
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.withClip(bounds.left, bounds.top, bounds.right, bounds.bottom) {
                translate(bounds.left, bounds.top)
                scale(placement.fit, placement.fit)
                concat(transform.sourceToOutput.toMatrix())
                drawAnnotations(markup.annotations, layout)
            }
        }
        markup.annotations.firstOrNull { it.id == selected }?.let { annotation ->
            val outline = placement.selection(annotation.drawing, selectionMargin.toPx())
            drawRect(Color.White, outline.topLeft, outline.size, style = Stroke(selectionLine.toPx()))
        }
    }
}
