// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.toOffset
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job

private const val FITTED = 1f
private const val DOUBLE_TAP_SCALE = 3f
private const val ZOOM_MILLIS = 260
private const val ASPECT_TOLERANCE = 0.002f

internal fun aspectsDiffer(first: Size, second: Size): Boolean =
    abs(first.width / first.height - second.width / second.height) > ASPECT_TOLERANCE

@JvmInline
internal value class Zoom(val factor: Float) {
    init {
        require(factor.isFinite() && factor > 0f) { "A zoom scales by a finite factor above zero, not $factor" }
    }
}

private data class ShownImage(val fitted: Size, val pixels: Size) {
    val largestScale: Float get() = maxOf(DOUBLE_TAP_SCALE, pixels.width / fitted.width)
}

@Stable
internal class PhotoTransform {
    var scale by mutableFloatStateOf(FITTED)
        private set

    var offset by mutableStateOf(Offset.Zero)
        private set

    var viewport by mutableStateOf(IntSize.Zero)
        private set

    var animating by mutableStateOf(false)
        private set

    private var shown: ShownImage? = null
    private var animation: Job? = null

    val fitted: Boolean get() = scale == FITTED

    val hasImage: Boolean get() = shown != null

    fun update(zoom: Zoom, pan: Offset, centroid: Offset = viewport.center.toOffset()) {
        cancelAnimation()
        val next = (scale * zoom.factor).coerceIn(FITTED, shown?.largestScale ?: FITTED)
        val anchor = centroid - viewport.center.toOffset()
        val moved = (offset - anchor) * (next / scale) + anchor + pan
        scale = next
        offset = limit(if (fitted) Offset.Zero else moved)
    }

    fun resize(size: IntSize) {
        if (viewport == size) return
        cancelAnimation()
        viewport = size
        offset = limit(offset)
    }

    fun show(fitted: Size, pixels: Size) {
        val image = ShownImage(fitted, pixels)
        if (shown == image) return
        if (shown?.let { aspectsDiffer(it.fitted, fitted) } == true) cancelAnimation()
        shown = image
        offset = limit(offset)
    }

    suspend fun toggle(tap: Offset = viewport.center.toOffset()) {
        cancelAnimation()
        val job = currentCoroutineContext().job
        animation = job
        animating = true
        val startScale = scale
        val startOffset = offset
        val targetScale = if (fitted) DOUBLE_TAP_SCALE else FITTED
        val targetOffset = limit((viewport.center.toOffset() - tap) * (targetScale - FITTED), targetScale)
        try {
            animate(0f, 1f, animationSpec = tween(ZOOM_MILLIS, easing = FastOutSlowInEasing)) { progress, _ ->
                scale = startScale + (targetScale - startScale) * progress
                offset = limit(startOffset + (targetOffset - startOffset) * progress)
            }
        } finally {
            if (animation === job) {
                animation = null
                animating = false
            }
        }
    }

    fun cancelAnimation() {
        animation?.cancel()
        animation = null
        animating = false
    }

    fun reset() {
        cancelAnimation()
        scale = FITTED
        offset = Offset.Zero
    }

    private fun limit(value: Offset, scale: Float = this.scale): Offset {
        val size = shown?.fitted ?: return Offset.Zero
        val x = ((size.width * scale - viewport.width) / 2f).coerceAtLeast(0f)
        val y = ((size.height * scale - viewport.height) / 2f).coerceAtLeast(0f)
        return Offset(value.x.coerceIn(-x, x), value.y.coerceIn(-y, y))
    }
}
