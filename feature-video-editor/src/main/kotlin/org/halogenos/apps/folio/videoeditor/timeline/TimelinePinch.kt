// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import kotlin.math.abs
import org.halogenos.apps.folio.core.video.MediaDuration

internal class TimelinePinch(
    axis: TimelineAxis,
    firstXPx: Float,
    secondXPx: Float,
    private val minSpan: MediaDuration,
) {
    init {
        require(firstXPx.isFinite() && secondXPx.isFinite()) { "A pinch starts at two finite positions" }
    }

    private val originSpanUs = axis.visibleRange.duration.us
    private val axisWidthPx = axis.widthPx
    private val centroidXPx = (firstXPx + secondXPx) / 2
    private val distancePx = abs(secondXPx - firstXPx)
    private val anchorUs = axis.timeAt(centroidXPx).us
    private val anchorFraction = (centroidXPx.toDouble() / axisWidthPx).coerceIn(0.0, 1.0)

    fun update(firstXPx: Float, secondXPx: Float, duration: MediaDuration): TimelineViewport {
        require(firstXPx.isFinite() && secondXPx.isFinite()) { "A pinch moves to two finite positions" }
        val zoom = if (distancePx > 0f) abs(secondXPx - firstXPx).toDouble() / distancePx else 1.0
        val requestedSpan = originSpanUs / zoom
        val span = TimelineViewport.window(0.0, requestedSpan, duration, minSpan).visibleRange(duration).duration.us
        val centroidShift = (firstXPx + secondXPx) / 2 - centroidXPx
        val requestedStart = anchorUs - anchorFraction * span - centroidShift * span / axisWidthPx
        return TimelineViewport.window(requestedStart, requestedSpan, duration, minSpan)
    }
}
