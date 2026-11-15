// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

internal enum class FadeAxis {
    HORIZONTAL,
    VERTICAL,
}

private enum class FadeEnd(val colors: List<Color>) {
    LEADING(listOf(Color.Transparent, Color.Black)),
    TRAILING(listOf(Color.Black, Color.Transparent)),
}

internal fun Modifier.fadingEdges(state: ScrollableState, axis: FadeAxis, length: Dp = EditorSpacing.Fade): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        val mirrored = axis == FadeAxis.HORIZONTAL && layoutDirection == LayoutDirection.Rtl
        val backward = if (mirrored) FadeEnd.TRAILING else FadeEnd.LEADING
        val forward = if (mirrored) FadeEnd.LEADING else FadeEnd.TRAILING
        if (state.canScrollBackward) fadeEdge(axis, backward, length.toPx())
        if (state.canScrollForward) fadeEdge(axis, forward, length.toPx())
    }

private fun DrawScope.fadeEdge(axis: FadeAxis, end: FadeEnd, fade: Float) {
    val extent = if (axis == FadeAxis.HORIZONTAL) size.width else size.height
    val length = minOf(fade, extent / 2)
    if (length <= 0f) return
    val start = if (end == FadeEnd.LEADING) 0f else extent - length
    when (axis) {
        FadeAxis.HORIZONTAL -> drawRect(
            Brush.horizontalGradient(end.colors, startX = start, endX = start + length),
            topLeft = Offset(start, 0f),
            size = Size(length, size.height),
            blendMode = BlendMode.DstIn,
        )
        FadeAxis.VERTICAL -> drawRect(
            Brush.verticalGradient(end.colors, startY = start, endY = start + length),
            topLeft = Offset(0f, start),
            size = Size(size.width, length),
            blendMode = BlendMode.DstIn,
        )
    }
}
