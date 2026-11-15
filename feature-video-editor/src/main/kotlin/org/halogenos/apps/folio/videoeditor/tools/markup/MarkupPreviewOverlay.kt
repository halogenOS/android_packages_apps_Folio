// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.ui.edit.AnnotationLayout
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.tools.PreviewFit
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable

private val HitTolerance = 12.dp
private val SelectionMargin = 8.dp
private val SelectionLine = 1.dp

@Composable
internal fun MarkupPreviewOverlay(host: ToolHost, state: MarkupToolState) {
    if (!host.collectPreviewOperable()) return
    val document by host.document.collectAsState()
    val scope by host.scope.collectAsState()
    val selection by state.selection.collectAsState()
    val unmarked = document.withoutModules(listOf(MarkupModule))
    val frame = remember(unmarked) { host.plan(unmarked).video.geometry.frame }
    val layout = remember(frame) { AnnotationLayout(frame) }
    val tolerance = with(LocalDensity.current) { HitTolerance.toPx() }
    val description = stringResource(R.string.video_markup_drawing)
    val limitReason = MarkupModule.additionLimit(document, scope)?.let { stringResource(it.reason) }
    val gestures = remember(host, state, layout, tolerance, description, limitReason) {
        Modifier
            .semantics {
                contentDescription = description
                limitReason?.let { stateDescription = it }
            }
            .pointerInput(host, state, layout, tolerance) { markUp(host, state, MarkupFrame(frame, layout), tolerance) }
    }
    DisposableEffect(host, gestures) {
        val claim = host.stage.claimPreviewGestures(gestures)
        onDispose(claim::close)
    }
    val selected = selection?.takeIf { it.scope == scope }?.let { chosen ->
        document.modules.effective(MarkupModule, scope).annotations.firstOrNull { it.id == chosen.id }
    }
    selected?.let { SelectionOutline(layout, frame, it.drawing) }
}

@Composable
private fun SelectionOutline(layout: AnnotationLayout, frame: PixelSize, drawing: MarkupDrawing) {
    val color = EditorColors.accent
    Canvas(Modifier.fillMaxSize()) {
        val outline = layout.bounds(drawing)
        val shown = PreviewFit(frame, size).shownRect(Rect(outline.left, outline.top, outline.right, outline.bottom))
        val ring = shown.inflate(SelectionMargin.toPx())
        drawRect(color, ring.topLeft, ring.size, style = Stroke(SelectionLine.toPx()))
    }
}

private class MarkupFrame(val size: PixelSize, val layout: AnnotationLayout) {
    fun pointAt(fit: PreviewFit, position: Offset): MarkupPoint? =
        fit.frameOffsetAt(position).let { layout.pointAt(it.x, it.y) }
}

private suspend fun PointerInputScope.markUp(
    host: ToolHost,
    state: MarkupToolState,
    frame: MarkupFrame,
    tolerance: Float,
) = awaitEachGesture {
    val down = awaitFirstDown()
    val fit = PreviewFit(frame.size, size.toSize())
    val first = frame.pointAt(fit, down.position) ?: return@awaitEachGesture
    down.consume()
    val scope = host.scope.value
    val reach = tolerance / fit.scale
    val topmost: TopmostAnnotation = { markup, point -> frame.layout.topmostAt(markup, point, reach) }
    when (val touch = state.pen.value.touch(host.document.value, scope, first, frame.size, topmost)) {
        is MarkupTouch.Gesture -> {
            val gesture = touch.gesture
            state.select(gesture.selected)
            host.gesture().use { edit ->
                host.edit(gesture::started)
                val finished = followPointer(down.id) { position ->
                    frame.pointAt(fit, position)?.let { point -> host.edit { gesture.movedTo(it, point) } }
                }
                if (finished) {
                    host.edit(gesture::finished)
                    edit?.commit()
                }
            }
        }
        is MarkupTouch.PlaceText -> {
            val released = followPointer(down.id) { }
            if (released && MarkupModule.additionLimit(host.document.value, scope) == null) state.open(touch.dialog)
        }
    }
}

private suspend fun AwaitPointerEventScope.followPointer(pointer: PointerId, moved: (Offset) -> Unit): Boolean {
    do {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == pointer } ?: return false
        moved(change.position)
        change.consume()
    } while (change.pressed)
    return true
}
