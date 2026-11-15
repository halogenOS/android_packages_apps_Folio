// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.annotation.StringRes
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.videoeditor.R

private val ONE_MICROSECOND = MediaDuration(1)

internal data class TrimBounds(val start: SourceTime, val end: SourceTime)

internal enum class TrimEdge(@param:StringRes val label: Int, val readingRankAfterParts: Int) {
    START(R.string.video_timeline_trim_start, readingRankAfterParts = 1) {
        override fun timeOf(cuts: VideoCuts) = cuts.start

        override fun previewTime(frames: FrameIndex, cuts: VideoCuts) = cuts.start

        override fun boundsAt(time: SourceTime, cuts: VideoCuts) = TrimBounds(time, cuts.end)

        override fun limits(frames: FrameIndex, cuts: VideoCuts): ClosedRange<SourceTime> {
            val latest = cuts.keptParts.filter { it.start < cuts.end }.mapNotNull { part ->
                val end = minOf(part.end, cuts.end)
                frames.at(end - ONE_MICROSECOND).time.takeIf { it >= part.start && it < end }
            }
            return SourceTime.START..(latest.maxOrNull() ?: cuts.start)
        }

        override fun adjacent(frames: FrameIndex, sourceEnd: SourceTime, time: SourceTime, step: FrameStep) =
            frames.adjacent(frames.at(time), step).time

        override fun inwardPx(fromXPx: Float, toXPx: Float) = toXPx - fromXPx
    },
    END(R.string.video_timeline_trim_end, readingRankAfterParts = 2) {
        override fun timeOf(cuts: VideoCuts) = cuts.end

        override fun previewTime(frames: FrameIndex, cuts: VideoCuts) = frames.lastKeptFrame(cuts.end, cuts.sourceEnd)

        override fun boundsAt(time: SourceTime, cuts: VideoCuts) = TrimBounds(cuts.start, time)

        override fun limits(frames: FrameIndex, cuts: VideoCuts): ClosedRange<SourceTime> {
            val earliest = cuts.keptParts.filter { it.end > cuts.start }.mapNotNull { part ->
                val start = maxOf(part.start, cuts.start)
                frames.atOrAfter(start)?.time
                    ?.takeIf { it < part.end }
                    ?.let { frames.editBoundary(it + ONE_MICROSECOND, cuts.sourceEnd) }
            }
            return (earliest.minOrNull() ?: cuts.end)..cuts.sourceEnd
        }

        override fun adjacent(
            frames: FrameIndex,
            sourceEnd: SourceTime,
            time: SourceTime,
            step: FrameStep,
        ): SourceTime {
            val previous = step == FrameStep.PREVIOUS
            if (time >= sourceEnd) return if (previous) frames.last.time else time
            val current = frames.atOrAfter(time) ?: return if (previous) frames.last.time else sourceEnd
            val adjacent = frames.adjacent(current, step)
            return if (step == FrameStep.NEXT && adjacent == current) sourceEnd else adjacent.time
        }

        override fun inwardPx(fromXPx: Float, toXPx: Float) = fromXPx - toXPx
    },
    ;

    abstract fun timeOf(cuts: VideoCuts): SourceTime

    abstract fun previewTime(frames: FrameIndex, cuts: VideoCuts): SourceTime

    abstract fun boundsAt(time: SourceTime, cuts: VideoCuts): TrimBounds

    abstract fun limits(frames: FrameIndex, cuts: VideoCuts): ClosedRange<SourceTime>

    abstract fun adjacent(frames: FrameIndex, sourceEnd: SourceTime, time: SourceTime, step: FrameStep): SourceTime

    abstract fun inwardPx(fromXPx: Float, toXPx: Float): Float
}

internal fun adjacentPlayheadFrame(frames: FrameIndex, time: SourceTime, step: FrameStep): SourceTime =
    when {
        time <= frames.last.time -> frames.adjacent(frames.at(time), step).time
        step == FrameStep.PREVIOUS -> frames.last.time
        else -> time
    }

private val VideoCuts.keptParts: List<SourceInterval> get() = parts.filterNot { it in removed }
