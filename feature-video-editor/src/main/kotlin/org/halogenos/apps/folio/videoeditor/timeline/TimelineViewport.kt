// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import kotlin.math.ceil
import kotlin.math.roundToLong
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime

private val SHORTEST_SPAN = MediaDuration(1)

internal sealed interface TimelineViewport {
    data object Fit : TimelineViewport

    data class Window(val start: SourceTime, val span: MediaDuration) : TimelineViewport {
        init {
            require(!span.isZero) { "A timeline window needs a length" }
        }
    }

    fun visibleRange(duration: MediaDuration): SourceInterval {
        val current = coerceIn(duration)
        val start = (current as? Window)?.start ?: SourceTime.START
        return SourceInterval(start, start + current.spanIn(duration))
    }

    fun isFit(duration: MediaDuration): Boolean = coerceIn(duration) == Fit

    fun coerceIn(duration: MediaDuration, minSpan: MediaDuration = SHORTEST_SPAN): TimelineViewport {
        require(!duration.isZero && !minSpan.isZero) { "A viewport needs a video and a span" }
        val window = this as? Window ?: return Fit
        val span = window.span.coerceIn(minOf(minSpan, duration), duration)
        val start = window.start.us.coerceIn(0, (duration - span).us)
        return windowOrFit(start, span, duration)
    }

    fun panBy(offsetUs: Long, duration: MediaDuration): TimelineViewport {
        val current = coerceIn(duration) as? Window ?: return Fit
        val maxStart = (duration - current.span).us
        val start = when {
            offsetUs > maxStart - current.start.us -> maxStart
            offsetUs < -current.start.us -> 0
            else -> current.start.us + offsetUs
        }
        return windowOrFit(start, current.span, duration)
    }

    fun frameLevel(anchor: SourceTime, duration: MediaDuration, timing: TimelineTiming, scale: FrameScale) =
        withSpan(anchor, frameLevelSpan(duration, timing, scale), duration)

    fun toggleFrameLevel(playhead: SourceTime, duration: MediaDuration, timing: TimelineTiming, scale: FrameScale) =
        if (this == Fit) frameLevel(playhead, duration, timing, scale) else Fit

    fun reveal(time: SourceTime, duration: MediaDuration): TimelineViewport {
        val current = coerceIn(duration) as? Window ?: return Fit
        val target = minOf(time.us, duration.us)
        val requestedStart = when {
            target < current.start.us -> target - current.span.us
            target > current.start.us + current.span.us -> target
            else -> current.start.us
        }
        return window(requestedStart.toDouble(), current.span.us.toDouble(), duration)
    }

    fun playbackReveal(previous: SourceTime, current: SourceTime, duration: MediaDuration): TimelineViewport {
        val range = visibleRange(duration)
        val left = previous.within(range) && !current.within(range)
        return if (left) reveal(current, duration) else this
    }

    fun following(shown: ShownPosition, duration: MediaDuration): TimelineViewport =
        when (shown) {
            is ShownPosition.Played -> shown.previous?.let { playbackReveal(it, shown.current, duration) } ?: this
            is ShownPosition.Requested -> reveal(shown.position, duration)
        }

    fun toSaved(): LongArray = when (this) {
        Fit -> LongArray(0)
        is Window -> longArrayOf(start.us, span.us)
    }

    private fun withSpan(anchor: SourceTime, span: MediaDuration, duration: MediaDuration): TimelineViewport {
        val current = coerceIn(duration)
        val currentStart = (current as? Window)?.start ?: SourceTime.START
        val target = minOf(anchor.us, duration.us)
        val fraction = ((target - currentStart.us).toDouble() / current.spanIn(duration).us).coerceIn(0.0, 1.0)
        return window(target - span.us * fraction, span.us.toDouble(), duration)
    }

    companion object {
        fun window(
            requestedStartUs: Double,
            requestedSpanUs: Double,
            duration: MediaDuration,
            minSpan: MediaDuration = SHORTEST_SPAN,
        ): TimelineViewport {
            require(requestedStartUs.isFinite() && requestedSpanUs.isFinite() && requestedSpanUs > 0.0)
            require(!duration.isZero && !minSpan.isZero) { "A viewport needs a video and a span" }
            val minimum = minOf(minSpan, duration)
            val span = when {
                requestedSpanUs >= duration.us -> duration
                requestedSpanUs <= minimum.us -> minimum
                else -> MediaDuration(requestedSpanUs.roundToLong()).coerceIn(minimum, duration)
            }
            val maxStart = (duration - span).us
            val start = when {
                requestedStartUs <= 0.0 -> 0L
                requestedStartUs >= maxStart -> maxStart
                else -> requestedStartUs.roundToLong()
            }
            return windowOrFit(start, span, duration)
        }

        fun ofSaved(saved: LongArray): TimelineViewport? = when {
            saved.isEmpty() -> Fit
            saved.size == 2 && saved[0] >= 0 && saved[1] > 0 -> Window(SourceTime(saved[0]), MediaDuration(saved[1]))
            else -> null
        }

        private fun windowOrFit(startUs: Long, span: MediaDuration, duration: MediaDuration): TimelineViewport =
            if (startUs == 0L && span == duration) Fit else Window(SourceTime(startUs), span)
    }
}

internal sealed interface ShownPosition {
    data class Played(val previous: SourceTime?, val current: SourceTime) : ShownPosition

    data class Requested(val position: SourceTime) : ShownPosition
}

internal data class FrameScale(val axisWidthPx: Float, val frameWidthPx: Float) {
    init {
        require(axisWidthPx.isFinite() && axisWidthPx > 0f) { "An axis needs a width" }
        require(frameWidthPx.isFinite() && frameWidthPx > 0f) { "A frame needs a width" }
    }
}

internal fun frameLevelSpan(duration: MediaDuration, timing: TimelineTiming, scale: FrameScale): MediaDuration {
    require(!duration.isZero) { "A frame level needs a video" }
    val requestedSpan = timing.meanFrameDurationUs * scale.axisWidthPx / scale.frameWidthPx
    return when {
        requestedSpan >= duration.us -> duration
        requestedSpan <= 1.0 -> SHORTEST_SPAN
        else -> MediaDuration(ceil(requestedSpan).toLong() - 1)
    }
}

private fun TimelineViewport.spanIn(duration: MediaDuration): MediaDuration =
    (this as? TimelineViewport.Window)?.span ?: duration

private fun SourceTime.within(range: SourceInterval): Boolean = this >= range.start && this <= range.end
