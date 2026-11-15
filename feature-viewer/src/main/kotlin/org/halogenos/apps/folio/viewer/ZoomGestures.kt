// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.viewer.PageStep

internal class PageTaps(
    private val edgeStep: (fromStart: Float) -> PageStep?,
    private val onStep: (PageStep) -> Unit,
    private val onToggle: () -> Unit,
) {
    fun steps(fromStart: Float): Boolean = edgeStep(fromStart) != null

    fun tap(fromStart: Float) {
        edgeStep(fromStart)?.let(onStep) ?: onToggle()
    }
}

@Composable
internal fun Modifier.pageTaps(taps: PageTaps, onDoubleTap: (Offset) -> Unit = {}): Modifier {
    val currentTaps by rememberUpdatedState(taps)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    return pointerInput(rightToLeft) {
        fun fromStart(position: Offset) = (position.x / size.width).let { if (rightToLeft) 1f - it else it }
        detectMediaTaps(
            isImmediate = { currentTaps.steps(fromStart(it)) },
            onTap = { currentTaps.tap(fromStart(it)) },
            onDoubleTap = { doubleTap(it) },
        )
    }
}

@Composable
internal fun Modifier.zoomGestures(
    transform: PhotoTransform,
    taps: PageTaps,
    onPress: (Boolean) -> Unit = {},
    onInteraction: () -> Unit = {},
): Modifier {
    val scope = rememberCoroutineScope()
    val press by rememberUpdatedState(onPress)
    val interaction by rememberUpdatedState(onInteraction)
    DisposableEffect(transform) { onDispose(transform::cancelAnimation) }
    return onSizeChanged(transform::resize)
        .pageTaps(taps) { position ->
            interaction()
            if (transform.hasImage) scope.launch { transform.toggle(position) }
        }
        .pointerInput(transform) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                press(true)
                transform.cancelAnimation()
                try {
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > 1 || (pressed == 1 && !transform.fitted)) {
                            val zoom = Zoom(event.calculateZoom())
                            val pan = event.calculatePan()
                            if (zoom.factor != 1f || pan != Offset.Zero) {
                                transform.update(zoom, pan, event.calculateCentroid(useCurrent = false))
                                interaction()
                                event.changes.filter { it.positionChanged() }.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                } finally {
                    press(false)
                }
            }
        }
}
