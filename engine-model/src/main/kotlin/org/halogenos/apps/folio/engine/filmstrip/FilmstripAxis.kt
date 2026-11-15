// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimeInterval
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.video.KeptFrames

internal interface FilmstripAxis<T : TimePoint<T>> {
    val frames: FrameIndex
    val whole: TimeInterval<T>

    fun frameShownAt(time: T): SourceTime
}

internal class SourceAxis(override val frames: FrameIndex, end: SourceTime) : FilmstripAxis<SourceTime> {
    override val whole = SourceInterval(SourceTime.START, end)

    override fun frameShownAt(time: SourceTime): SourceTime = frames.at(time).time
}

internal class ResultAxis(private val kept: KeptFrames) : FilmstripAxis<ResultTime> {
    override val frames: FrameIndex = kept.source

    override val whole = ResultInterval(ResultTime.START, kept.timeline.end)

    override fun frameShownAt(time: ResultTime): SourceTime = kept.sourceTime(kept.shownAt(time))
}
