// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.video.Fades

sealed interface FrameTime {
    data object Source : FrameTime

    data class Result(val time: ResultTime, val lastFrame: ResultTime) : FrameTime
}

fun Fades.gainAt(frame: FrameTime): Float =
    when (frame) {
        FrameTime.Source -> FULL_GAIN
        is FrameTime.Result -> {
            val shown = minOf(frame.time, frame.lastFrame)
            minOf(ramp(shown - ResultTime.START, fadeIn), ramp(frame.lastFrame - shown, fadeOut))
        }
    }

private const val FULL_GAIN = 1f

private fun ramp(elapsed: MediaDuration, length: MediaDuration): Float =
    if (length.isZero) FULL_GAIN else (elapsed / length).toFloat().coerceIn(0f, FULL_GAIN)
