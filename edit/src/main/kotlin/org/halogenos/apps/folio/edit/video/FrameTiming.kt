// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.time.TickRounding
import org.halogenos.apps.folio.core.time.ticksAt
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart

@Serializable
@JvmInline
value class FrameRate(val perSecond: Int) : Comparable<FrameRate> {
    init {
        require(perSecond > 0) { "A frame rate is positive" }
    }

    fun slot(time: ResultTime): Long = time.sinceStart.duration.ticksAt(perSecond.toLong(), TickRounding.DOWN)

    override fun compareTo(other: FrameRate): Int = perSecond.compareTo(other.perSecond)

    companion object {
        fun averageOf(frames: Int, over: MediaDuration): FrameRate =
            FrameRate((frames / over.inSeconds).roundToInt().coerceAtLeast(1))
    }
}

fun FrameIndex.nominalRate(over: CutPlan): FrameRate {
    val retained = over.spans.sumOf { span -> startingIn(span).let { it.last - it.first + 1 } }
    require(retained > 0) { "No frame lies in a kept span" }
    return FrameRate.averageOf(retained, over.duration)
}

internal fun FrameIndex.timesIn(interval: SourceInterval): Sequence<SourceTime> =
    generateSequence(atOrAfter(interval.start)) { frame -> adjacent(frame, FrameStep.NEXT).takeIf { it != frame } }
        .map(Frame::time)
        .takeWhile { it in interval }
