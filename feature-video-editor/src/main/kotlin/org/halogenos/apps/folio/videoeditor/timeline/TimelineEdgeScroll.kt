// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.runtime.withFrameNanos
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

private const val VISIBLE_WINDOWS_PER_SECOND = 2

internal class TimelineEdgeRequest(val positionXPx: Float, val move: () -> Unit)

internal class TimelineEdgeScroll {
    private val requests = MutableStateFlow<TimelineEdgeRequest?>(null)

    var request: TimelineEdgeRequest?
        get() = requests.value
        set(value) {
            requests.value = value
        }

    suspend fun run(
        speedUsPerSecond: (TimelineEdgeRequest) -> Double,
        pan: (TimelineEdgeRequest, offsetUs: Long) -> Boolean,
    ): Nothing {
        while (true) {
            requests.first { it != null && speedUsPerSecond(it) != 0.0 }
            scrollWhileHeld(speedUsPerSecond, pan)
        }
    }

    private suspend fun scrollWhileHeld(
        speedUsPerSecond: (TimelineEdgeRequest) -> Double,
        pan: (TimelineEdgeRequest, offsetUs: Long) -> Boolean,
    ) {
        var previousFrameNs: Long? = null
        var remainingUs = 0.0
        while (true) {
            val frameNs = withFrameNanos { it }
            val request = requests.value ?: return
            val speed = speedUsPerSecond(request).takeIf { it != 0.0 } ?: return
            val elapsed = previousFrameNs?.let { (frameNs - it).nanoseconds } ?: Duration.ZERO
            previousFrameNs = frameNs
            remainingUs += speed * elapsed.toDouble(DurationUnit.SECONDS)
            val offsetUs = remainingUs.roundToLong()
            if (offsetUs != 0L) remainingUs = if (pan(request, offsetUs)) remainingUs - offsetUs else 0.0
        }
    }
}

internal fun timelineEdgeScrollSpeed(positionXPx: Float, widthPx: Float, edgeWidthPx: Float): Float {
    require(positionXPx.isFinite()) { "An edge position is finite" }
    require(widthPx.isFinite() && widthPx > 0f) { "An edge scroll needs a width" }
    require(edgeWidthPx.isFinite() && edgeWidthPx >= 0f) { "An edge is a width" }
    val edge = minOf(edgeWidthPx, widthPx / 2)
    if (edge == 0f) return 0f
    val intensity = when {
        positionXPx < edge -> -(edge - positionXPx) / edge
        positionXPx > widthPx - edge -> (positionXPx - (widthPx - edge)) / edge
        else -> 0f
    }.coerceIn(-1f, 1f)
    return intensity * widthPx * VISIBLE_WINDOWS_PER_SECOND
}
