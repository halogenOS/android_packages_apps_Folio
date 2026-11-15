// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.grid

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs

internal enum class EdgeDragEnd {
    RELEASED,
    CANCELLED,
}

internal fun Modifier.edgeDrag(
    enabled: Boolean,
    edgeWidth: Float,
    direction: LayoutDirection,
    onStart: (Float) -> Unit,
    onMove: (Float) -> Unit,
    onEnd: (EdgeDragEnd) -> Unit,
): Modifier = pointerInput(enabled, edgeWidth, direction) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val atEdge = when (direction) {
            LayoutDirection.Rtl -> down.position.x <= edgeWidth
            LayoutDirection.Ltr -> down.position.x >= size.width - edgeWidth
        }
        if (!atEdge || down.isConsumed) return@awaitEachGesture
        var dragging = false
        var end = EdgeDragEnd.CANCELLED
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                if (event.changes.count { it.pressed } > 1 || pointer.isConsumed) break
                if (!pointer.pressed) {
                    end = EdgeDragEnd.RELEASED
                    if (dragging) pointer.consume()
                    break
                }
                if (dragging) {
                    pointer.consume()
                    onMove(pointer.position.y)
                    continue
                }
                val distance = pointer.position - down.position
                if (abs(distance.x) >= viewConfiguration.touchSlop) break
                if (abs(distance.y) < viewConfiguration.touchSlop) continue
                dragging = true
                pointer.consume()
                onStart(pointer.position.y)
            }
        } finally {
            if (dragging) onEnd(end)
        }
    }
}
