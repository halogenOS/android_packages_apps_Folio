// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.source

import kotlin.time.Duration
import org.halogenos.apps.folio.core.time.TickRounding
import org.halogenos.apps.folio.core.time.ticksAt
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.audio.framesToUs

class CodecDelayTrim(private val delay: Duration, private val rate: SampleRate) {
    init {
        require(!delay.isNegative()) { "A codec delay is never negative, got $delay" }
    }

    private var remaining = delay.ticksAt(rate.hertz.toLong(), TickRounding.NEAREST)

    data class Trimmed(val first: Int, val frames: Int, val timeUs: Long)

    fun consume(timeUs: Long, frames: Int): Trimmed {
        require(frames >= 0) { "A decoded buffer holds whole frames, got $frames" }
        val skipped = minOf(remaining, frames.toLong()).toInt()
        remaining -= skipped
        val presented = Math.subtractExact(timeUs, delay.inWholeMicroseconds)
        return Trimmed(
            first = skipped,
            frames = frames - skipped,
            timeUs = Math.addExact(presented, rate.framesToUs(skipped.toLong())),
        )
    }
}
