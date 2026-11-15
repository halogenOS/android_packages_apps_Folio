// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.edit.video.ResultTimeline

sealed interface PositionKind<T : TimePoint<T>> {
    fun over(kept: KeptFrames): PlanPositions<T>

    data object Source : PositionKind<SourceTime> {
        override fun over(kept: KeptFrames) = PlanPositions.Source(kept)
    }

    data object Result : PositionKind<ResultTime> {
        override fun over(kept: KeptFrames) = PlanPositions.Result(kept)
    }
}

sealed class PlanPositions<T : TimePoint<T>>(val kept: KeptFrames) {
    abstract val kind: PositionKind<T>

    abstract val frames: FrameIndex

    abstract fun sourceOf(position: T): SourceTime

    abstract fun positionOf(source: SourceTime): T

    fun snap(position: T): T = positionOf((frames.atOrAfter(sourceOf(position)) ?: frames.last).time)

    fun endPosition(position: T): T? = position.takeIf { frames.atOrAfter(sourceOf(it)) == null }

    fun following(timeline: ResultTimeline, cap: FrameRate?): PlanPositions<T> =
        if (timeline == kept.timeline && cap == kept.cap) this else kind.over(KeptFrames(kept.source, timeline, cap))

    class Source(kept: KeptFrames) : PlanPositions<SourceTime>(kept) {
        override val kind: PositionKind<SourceTime> get() = PositionKind.Source

        override val frames: FrameIndex get() = kept.source

        override fun sourceOf(position: SourceTime): SourceTime = position

        override fun positionOf(source: SourceTime): SourceTime = source
    }

    class Result(kept: KeptFrames) : PlanPositions<ResultTime>(kept) {
        override val kind: PositionKind<ResultTime> get() = PositionKind.Result

        override val frames: FrameIndex get() = kept.frames

        override fun sourceOf(position: ResultTime): SourceTime = kept.timeline.sourceAt(position)

        override fun positionOf(source: SourceTime): ResultTime =
            kept.keptAt(source)?.let(kept::resultTime) ?: kept.timeline.nearestResultAt(source)
    }
}
