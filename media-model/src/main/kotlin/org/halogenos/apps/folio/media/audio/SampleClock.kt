// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import kotlin.time.Duration.Companion.microseconds
import org.halogenos.apps.folio.core.time.TickRounding
import org.halogenos.apps.folio.core.time.durationOfTicks
import org.halogenos.apps.folio.core.time.ticksAt
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.dsp.audio.SampleRate

internal fun SampleRate.framesToUs(frames: Long): Long {
    require(frames >= 0) { "A frame count is never negative, got $frames" }
    return durationOfTicks(frames, hertz.toLong()).inWholeMicroseconds
}

internal fun SampleRate.firstFrameAt(offsetUs: Long): Long =
    if (offsetUs <= 0) {
        0
    } else {
        offsetUs.microseconds.ticksAt(hertz.toLong(), TickRounding.UP)
    }

internal fun SampleRate.nearestFrame(us: Long): Long {
    require(us >= 0) { "A time on the sample clock is never negative, got $us" }
    return us.microseconds.ticksAt(hertz.toLong(), TickRounding.NEAREST)
}

internal fun SampleRate.framesBefore(end: SourceTime?, timeUs: Long, frames: Int): Int =
    if (end == null) frames else nearestFrame((end.us - timeUs).coerceAtLeast(0)).coerceAtMost(frames.toLong()).toInt()
