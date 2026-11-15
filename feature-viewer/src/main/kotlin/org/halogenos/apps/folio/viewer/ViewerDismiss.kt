// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val DISMISS_SHARE_OF_HEIGHT = 0.2f
private val dismissDistance = 160.dp
private val flingDistance = 32.dp
private val flingSpeedPerSecond = 1_200.dp
private const val CLOSE_MILLIS = 220
private const val RETURN_STIFFNESS = 500f

@Stable
internal class ViewerDismiss(private val scope: CoroutineScope, private val onClosed: () -> Unit) {
    var offset by mutableFloatStateOf(0f)
        private set

    var height by mutableFloatStateOf(1f)
        private set

    var closing by mutableStateOf(false)
        private set

    private var settling: Job? = null

    val progress: Float get() = (offset / height).coerceIn(0f, 1f)

    val resting: Boolean get() = offset == 0f && !closing

    fun measure(height: Int) {
        this.height = height.coerceAtLeast(1).toFloat()
    }

    fun close() {
        if (closing) return
        closing = true
        settle(height, tween(CLOSE_MILLIS, easing = FastOutSlowInEasing), then = onClosed)
    }

    internal fun begin() {
        if (!closing) settling?.cancel()
    }

    internal fun dragBy(amount: Float) {
        if (!closing) offset = (offset + amount).coerceIn(0f, height)
    }

    internal fun release(dismissed: Boolean) {
        if (closing) return
        if (dismissed) close() else settle(0f, spring(dampingRatio = 1f, stiffness = RETURN_STIFFNESS))
    }

    internal fun dismisses(velocity: Float, density: Density): Boolean = with(density) {
        offset >= min(height * DISMISS_SHARE_OF_HEIGHT, dismissDistance.toPx()) ||
            (offset >= flingDistance.toPx() && velocity >= flingSpeedPerSecond.toPx())
    }

    private fun settle(target: Float, spec: AnimationSpec<Float>, then: () -> Unit = {}) {
        settling?.cancel()
        settling = scope.launch {
            animate(offset, target, animationSpec = spec) { value, _ -> offset = value }
            then()
        }
    }
}

internal fun Modifier.swipeToDismiss(dismiss: ViewerDismiss, enabled: Boolean): Modifier =
    pointerInput(dismiss, enabled) {
        if (!enabled) return@pointerInput
        val velocity = VelocityTracker()
        try {
            detectVerticalDragGestures(
                onDragStart = {
                    dismiss.begin()
                    velocity.resetTracking()
                },
                onVerticalDrag = { change, amount ->
                    velocity.addPosition(change.uptimeMillis, change.position)
                    dismiss.dragBy(amount)
                },
                onDragEnd = { dismiss.release(dismiss.dismisses(velocity.calculateVelocity().y, density = this)) },
                onDragCancel = { dismiss.release(dismissed = false) },
            )
        } finally {
            if (!dismiss.closing && dismiss.offset != 0f) dismiss.release(dismissed = false)
        }
    }
