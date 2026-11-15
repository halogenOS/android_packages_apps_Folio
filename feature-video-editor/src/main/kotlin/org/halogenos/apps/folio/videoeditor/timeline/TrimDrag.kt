// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts

internal data class TrimDragStep(val time: SourceTime, val haptics: List<TimelineHaptic>)

internal class TrimDrag(
    frames: FrameIndex,
    origin: VideoCuts,
    edge: TrimEdge,
    initialAxis: TimelineAxis,
    touchDownXPx: Float,
    snapping: TrimSnapping,
) {
    private val originTime = edge.timeOf(origin)
    private val grabOffsetUs = initialAxis.timeAt(touchDownXPx).us - originTime.us
    private val limits = edge.limits(frames, origin)
    private val snap = TimelineSnap(
        initialAxis,
        snapping.targets(origin).filter { it in limits },
        snapping.radiusPx,
    )
    private val haptics = TimelineHaptics()

    fun moveAt(positionXPx: Float, axis: TimelineAxis): TrimDragStep {
        val requestedUs = axis.timeAt(positionXPx).us - grabOffsetUs
        val requested = SourceTime(requestedUs.coerceIn(limits.start.us, limits.endInclusive.us))
        val result = snap.snap(requested, axis, excluding = originTime)
        val atLimit = requestedUs <= limits.start.us || requestedUs >= limits.endInclusive.us
        return TrimDragStep(result.time, listOfNotNull(haptics.snap(result), haptics.trimLimit(atLimit)))
    }
}

internal sealed interface TrimSnapping {
    val radiusPx: Float

    fun targets(cuts: VideoCuts): List<SourceTime>

    data class Snapping(val playhead: SourceTime, val keyframes: List<SourceTime>, override val radiusPx: Float) :
        TrimSnapping {
        override fun targets(cuts: VideoCuts) = snapTargets(cuts, keyframes, playhead)
    }

    data object Free : TrimSnapping {
        override val radiusPx = 0f

        override fun targets(cuts: VideoCuts) = emptyList<SourceTime>()
    }
}
