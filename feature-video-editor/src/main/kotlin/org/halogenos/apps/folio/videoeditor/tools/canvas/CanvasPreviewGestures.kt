// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.canvas

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.edit.tools.canvas.CanvasPlacing
import org.halogenos.apps.folio.edit.tools.canvas.CanvasVector
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.PreviewFit
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

private val SnapDistance = 8.dp

@Composable
internal fun CanvasPreviewGestures(host: ToolHost) {
    val haptics = LocalHapticFeedback.current
    val snapDistance = with(LocalDensity.current) { SnapDistance.toPx() }
    val description = stringResource(R.string.video_canvas_gestures)
    val gestures = remember(host, haptics, snapDistance, description) {
        Modifier.semantics { contentDescription = description }
            .pointerInput(host, haptics, snapDistance) { placeContent(host, snapDistance, haptics) }
    }
    DisposableEffect(host, gestures) {
        val claim = host.stage.claimPreviewGestures(gestures)
        onDispose(claim::close)
    }
}

private fun PreviewFit.canvasVector(frameOffset: Offset) =
    CanvasVector.ofFraction(frameOffset.x / frame.width, frameOffset.y / frame.height)

private fun PreviewFit.focusAt(position: Offset): CanvasVector = canvasVector(frameOffsetAt(position)).let { focus ->
    CanvasVector(focus.x.coerceIn(0, FIXED_POINT_UNIT), focus.y.coerceIn(0, FIXED_POINT_UNIT))
}

private suspend fun PointerInputScope.placeContent(host: ToolHost, snapDistance: Float, haptics: HapticFeedback) =
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        val start = host.document.value
        val state = start.modules.effective(CanvasModule, EditScope.Whole)
        var placed = state.spec() ?: return@awaitEachGesture
        val geometry = host.plan(start).video.geometry
        val placing = CanvasPlacing(geometry.content, geometry.frame)
        val fit = PreviewFit(geometry.frame, size.toSize())
        val tolerance = fit.canvasVector(fit.frameDistance(Offset(snapDistance, snapDistance)))
        host.gesture().use { gesture ->
            do {
                val event = awaitPointerEvent()
                val pan = event.calculatePan()
                val zoom = event.calculateZoom()
                if (pan != Offset.Zero || zoom != 1f) {
                    val panned = placing.panned(placed, fit.canvasVector(fit.frameDistance(pan)))
                    val focus = fit.focusAt(event.calculateCentroid())
                    val moved = placing.zoomed(panned, zoom, focus)
                    val snapped = placing.snapped(moved, tolerance)
                    val snappedOffsets = snapped.placement.copy(zoomPerMille = placed.placement.zoomPerMille)
                    if (snapped != moved && snappedOffsets != placed.placement) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    placed = snapped
                    host.set(CanvasModule, EditScope.Whole, state.withPlacement(placed.placement))
                }
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } while (event.changes.any { it.pressed })
            gesture?.commit()
        }
    }
