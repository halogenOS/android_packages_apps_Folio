// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import org.halogenos.apps.folio.core.viewer.OpeningGeometry
import org.halogenos.apps.folio.core.viewer.PhotoFrame
import org.halogenos.apps.folio.core.viewer.Point
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.toExtent
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.toPlaneRect
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.toPoint
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.core.viewer.toComposeRect
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.core.viewer.toSize
import org.halogenos.apps.folio.core.viewer.Rect as PlaneRect

private const val REVEAL_MILLIS = 140

@Composable
internal fun PhotoImage(
    photo: Bitmap?,
    claimed: ClaimedOpening?,
    transform: PhotoTransform,
    pressed: Boolean,
    viewportOrigin: Offset?,
    modifier: Modifier = Modifier,
) {
    val full = remember(photo) { photo?.asImageBitmap() }
    val base = claimed?.launch?.image ?: full ?: return
    val reveal = remember(claimed) { Animatable(if (claimed == null) 1f else 0f) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val ready = claimed?.opening?.finished != false
    val held = full != null && aspectsDiffer(full.size, base.size) && (pressed || transform.animating)
    LaunchedEffect(full, ready, held) {
        if (full != null && ready && !held) reveal.animateTo(1f, tween(REVEAL_MILLIS, easing = LinearEasing))
    }
    val openingLayout = viewportOrigin.takeIf { viewport != IntSize.Zero }?.let { OpeningLayout(viewport, it) }
    LaunchedEffect(claimed, openingLayout) { openingLayout?.let { claimed?.opening?.onLayoutChanged(it) } }
    DisposableEffect(claimed) { onDispose { claimed?.opening?.onPageLeft() } }
    val amount = reveal.value
    val fitted = viewport.takeIf { it != IntSize.Zero }?.let { measured ->
        val bounds = PlaneRect(Point.ORIGIN, measured.toSize().toExtent())
        val start = OpeningGeometry.fit(base.size.toExtent(), bounds)
        full?.let { start.mix(OpeningGeometry.fit(it.size.toExtent(), bounds), amount) } ?: start
    }
    SideEffect { fitted?.let { transform.show(fitted = it.size.toSize(), pixels = (full ?: base).size) } }
    Canvas(modifier.onSizeChanged { viewport = it }) {
        if (size.isEmpty()) return@Canvas
        val start = claimed?.startIn(viewportOrigin)
        val frame = if (claimed != null && start != null) {
            val source = claimed.launch.frame.source
            val progress = claimed.opening.progress
            OpeningGeometry.opening(base.size.toExtent(), size.toExtent(), start.toPoint(), source, progress)
        } else {
            val target = fitted ?: OpeningGeometry.fit(base.size.toExtent(), PlaneRect(Point.ORIGIN, size.toExtent()))
            PhotoFrame(target, target, target, 0f)
        }
        val tile = frame.tile.toComposeRect()
        val visible = frame.visible.toComposeRect()
        val image = frame.image.toComposeRect()
        clipRect(visible.left, visible.top, visible.right, visible.bottom) {
            clipPath(Path().apply { addRoundRect(RoundRect(tile, CornerRadius(frame.radius))) }) {
                if (claimed != null && !claimed.opening.finished) {
                    val backing = claimed.launch.frame.background
                    drawRect(backing, tile.topLeft, tile.size, alpha = 1f - claimed.opening.progress)
                }
                when {
                    full == null || amount == 0f -> drawMapped(base, image)
                    amount == 1f -> drawMapped(full, full.cover(image))
                    else -> {
                        drawContext.canvas.saveLayer(visible, Paint())
                        drawMapped(base, base.cover(image), 1f - amount)
                        drawMapped(full, full.cover(image), amount, BlendMode.Plus)
                        drawContext.canvas.restore()
                    }
                }
            }
        }
    }
}

private fun ClaimedOpening.startIn(viewportOrigin: Offset?): Offset? = when (val phase = opening.phase) {
    OpeningPhase.Waiting -> viewportOrigin
    is OpeningPhase.Expanding -> phase.layout.origin
    OpeningPhase.Done -> null
}

private val ImageBitmap.size: Size get() = Size(width.toFloat(), height.toFloat())

private fun ImageBitmap.cover(bounds: Rect): Rect =
    OpeningGeometry.cover(size.toExtent(), bounds.toPlaneRect()).toComposeRect()

private fun DrawScope.drawMapped(
    image: ImageBitmap,
    target: Rect,
    opacity: Float = 1f,
    blend: BlendMode = BlendMode.SrcOver,
) {
    withTransform({
        translate(target.left, target.top)
        scale(target.width / image.width, target.height / image.height, pivot = Offset.Zero)
    }) {
        drawImage(image, alpha = opacity, blendMode = blend)
    }
}
