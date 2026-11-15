// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import kotlin.math.roundToLong
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.videoeditor.lanes.SourceAxis

internal class TimelineAxis(
    val duration: MediaDuration,
    override val widthPx: Float,
    val viewport: TimelineViewport = TimelineViewport.Fit,
) : SourceAxis {
    init {
        require(!duration.isZero) { "A timeline needs a video" }
        require(widthPx.isFinite() && widthPx > 0f) { "A timeline needs a width" }
    }

    override val visibleRange: SourceInterval = viewport.visibleRange(duration)
    val usPerPx: Double = visibleRange.duration.us.toDouble() / widthPx
    val isFit: Boolean = viewport.isFit(duration)

    override fun timeAt(xPx: Float): SourceTime {
        require(xPx.isFinite()) { "A position on the timeline is finite" }
        val fraction = (xPx.toDouble() / widthPx).coerceIn(0.0, 1.0)
        return visibleRange.start + MediaDuration((fraction * visibleRange.duration.us).roundToLong())
    }

    override fun xAt(time: SourceTime): Float {
        val shown = minOf(time.us, duration.us) - visibleRange.start.us
        return (shown.toDouble() / visibleRange.duration.us * widthPx).toFloat()
    }

    fun offsetAt(distancePx: Float): Long {
        require(distancePx.isFinite()) { "A distance on the timeline is finite" }
        return (distancePx * usPerPx).roundToLong()
    }

    fun isVisible(time: SourceTime): Boolean = time >= visibleRange.start && time <= visibleRange.end

    override fun clip(interval: SourceInterval): SourceInterval? = interval.intersection(visibleRange)
}
