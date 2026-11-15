// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import kotlin.math.abs
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts

internal data class SnapResult(val time: SourceTime, val target: SourceTime?) {
    fun isNewTarget(previous: SnapResult?): Boolean = target != null && target != previous?.target
}

internal class TimelineSnap(
    private val initialAxis: TimelineAxis,
    targets: List<SourceTime>,
    private val radiusPx: Float,
) {
    init {
        require(radiusPx.isFinite() && radiusPx >= 0f) { "A snap radius is a width" }
    }

    private val targetsUs = targets.map { minOf(it.us, initialAxis.duration.us) }.distinct().sorted().toLongArray()

    fun snap(time: SourceTime, axis: TimelineAxis = initialAxis, excluding: SourceTime? = null): SnapResult {
        val bounded = minOf(time.us, axis.duration.us)
        val radiusUs = axis.offsetAt(radiusPx)
        val first = (bounded - radiusUs).coerceAtLeast(0)
        val last = if (radiusUs > axis.duration.us - bounded) axis.duration.us else bounded + radiusUs
        val from = targetsUs.binarySearch(first).let { if (it >= 0) it else -it - 1 }
        val nearest = (from until targetsUs.size).asSequence()
            .map { targetsUs[it] }
            .takeWhile { it <= last }
            .filter { it != excluding?.us }
            .minWithOrNull(compareBy<Long> { abs(it - bounded) }.thenBy { it })
            ?.let(::SourceTime)
        return SnapResult(nearest ?: SourceTime(bounded), nearest)
    }
}

internal fun snapTargets(
    cuts: VideoCuts,
    keyframes: List<SourceTime>,
    playhead: SourceTime? = null,
): List<SourceTime> = cuts.boundaries + cuts.start + cuts.end + listOfNotNull(playhead) + keyframes
