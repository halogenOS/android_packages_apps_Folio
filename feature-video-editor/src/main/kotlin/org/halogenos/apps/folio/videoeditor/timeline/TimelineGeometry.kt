// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts

internal sealed interface TimelineHit {
    data object Flag : TimelineHit

    data object Knob : TimelineHit

    data class Handle(val edge: TrimEdge) : TimelineHit

    data class Part(val section: SourceInterval) : TimelineHit

    data object Strip : TimelineHit

    data object Ruler : TimelineHit
}

internal class TimelineGeometry(
    val axis: TimelineAxis,
    val shortestSpan: MediaDuration,
    val horizontalPaddingPx: Float,
    val stripTopPx: Float,
    val stripHeightPx: Float,
    val hitSizePx: Float,
    val playheadLineWidthPx: Float,
    val handleWidthPx: Float,
    val flagWidthPx: Float = 0f,
    val flagHeightPx: Float = 0f,
) {
    val knobTopPx: Float get() = (stripTopPx - hitSizePx / 2).coerceAtLeast(0f)

    fun within(viewport: TimelineViewport): TimelineViewport = viewport.coerceIn(axis.duration, shortestSpan)

    fun timeAt(xPx: Float): SourceTime = axis.timeAt(xPx - horizontalPaddingPx)

    fun playheadXPx(position: SourceTime): Float =
        horizontalPaddingPx + clampedPlayheadXPx(axis, position, playheadLineWidthPx)

    fun playheadAxisXPx(position: SourceTime): Float? =
        (playheadXPx(position) - horizontalPaddingPx).takeIf { axis.isVisible(position) }

    fun handleCenterXPx(time: SourceTime): Float = horizontalPaddingPx + axis.xAt(time)

    fun handleBounds(time: SourceTime): Rect {
        val centerX = handleCenterXPx(time)
        return Rect(centerX - hitSizePx / 2, stripTopPx, centerX + hitSizePx / 2, stripTopPx + stripHeightPx)
    }

    fun knobBounds(playhead: SourceTime): Rect {
        val centerX = playheadXPx(playhead)
        return Rect(centerX - hitSizePx / 2, knobTopPx, centerX + hitSizePx / 2, knobTopPx + hitSizePx)
    }

    fun flagBounds(playhead: SourceTime): Rect {
        val left = (playheadXPx(playhead) - flagWidthPx / 2).coerceIn(horizontalPaddingPx, maxLeftPx(flagWidthPx))
        return Rect(left, 0f, left + flagWidthPx, flagHeightPx)
    }

    fun flagTargetBounds(playhead: SourceTime): Rect {
        val flag = flagBounds(playhead)
        if (flag.isEmpty) return flag
        val width = maxOf(flag.width, hitSizePx)
        val left = (flag.center.x - width / 2).coerceIn(horizontalPaddingPx, maxLeftPx(width))
        return Rect(left, flag.top, left + width, flag.top + maxOf(flag.height, hitSizePx))
    }

    fun flagSpan(playhead: SourceTime): ClosedFloatingPointRange<Float>? =
        flagBounds(playhead).takeIf { axis.isVisible(playhead) }
            ?.let { (it.left - horizontalPaddingPx)..(it.right - horizontalPaddingPx) }

    fun hit(position: Offset, playhead: SourceTime, cuts: VideoCuts, trimHandles: Boolean = true): TimelineHit {
        val playheadVisible = axis.isVisible(playhead)
        if (playheadVisible && flagBounds(playhead).contains(position)) return TimelineHit.Flag
        val edge = TrimEdge.entries
            .filter { trimHandles && axis.isVisible(it.timeOf(cuts)) }
            .filter { handleBounds(it.timeOf(cuts)).contains(position) }
            .minByOrNull { abs(position.x - handleCenterXPx(it.timeOf(cuts))) }
        val inFlagTarget = playheadVisible && flagTargetBounds(playhead).contains(position)
        val inKnob = playheadVisible && knobBounds(playhead).contains(position)
        val handleNearer = edge != null && position.y > stripTopPx && inStrip(position) &&
            abs(position.x - handleCenterXPx(edge.timeOf(cuts))) <= abs(position.x - playheadXPx(playhead))
        return when {
            (inFlagTarget || inKnob) && !handleNearer && playheadIsNearest(position, playhead, cuts) ->
                if (inFlagTarget) TimelineHit.Flag else TimelineHit.Knob
            edge != null -> TimelineHit.Handle(edge)
            else -> partAt(position, cuts)?.let(TimelineHit::Part)
                ?: if (inStrip(position)) TimelineHit.Strip else TimelineHit.Ruler
        }
    }

    fun partAt(position: Offset, cuts: VideoCuts): SourceInterval? = partTargetAt(position, cuts)?.section?.source

    fun partTapAt(position: Offset, cuts: VideoCuts, handle: TimelineHit.Handle): SourceInterval? {
        val inwardDistance = handle.edge.inwardPx(handleCenterXPx(handle.edge.timeOf(cuts)), position.x)
        return partAt(position, cuts).takeIf { inwardDistance > handleWidthPx / 2 }
    }

    fun aboveStrip(position: Offset): Boolean = position.y < stripTopPx

    private fun maxLeftPx(widthPx: Float): Float =
        (horizontalPaddingPx + axis.widthPx - widthPx).coerceAtLeast(horizontalPaddingPx)

    private fun partTargetAt(position: Offset, cuts: VideoCuts): TimelinePartTarget? {
        val axisX = position.x - horizontalPaddingPx
        if (!inStrip(position) || axisX < 0f || axisX > axis.widthPx) return null
        return timelinePartTargets(axis, cuts, hitSizePx)
            .filter { it.tapContains(axisX) }
            .minByOrNull { abs(axisX - it.centerXPx) }
    }

    private fun playheadIsNearest(position: Offset, playhead: SourceTime, cuts: VideoCuts): Boolean {
        val part = partTargetAt(position, cuts) ?: return true
        return abs(position.x - playheadXPx(playhead)) <= abs(position.x - (horizontalPaddingPx + part.centerXPx))
    }

    private fun inStrip(position: Offset): Boolean =
        position.y >= stripTopPx && position.y < stripTopPx + stripHeightPx
}

internal fun clampedPlayheadXPx(axis: TimelineAxis, position: SourceTime, lineWidthPx: Float): Float {
    require(lineWidthPx.isFinite() && lineWidthPx > 0f) { "A playhead line has a width" }
    val halfLine = minOf(lineWidthPx, axis.widthPx) / 2
    val end = SourceTime.START + axis.duration
    val shown = minOf(position, end)
    val x = axis.xAt(shown)
    return when {
        shown == SourceTime.START && axis.visibleRange.start == SourceTime.START -> x.coerceAtLeast(halfLine)
        shown == end && axis.visibleRange.end == end -> x.coerceAtMost(axis.widthPx - halfLine)
        else -> x
    }
}
