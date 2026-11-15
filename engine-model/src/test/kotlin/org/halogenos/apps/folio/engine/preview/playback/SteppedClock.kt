// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import kotlin.time.Duration
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime

class SteppedClock(var time: MonotonicTime = MonotonicTime(0), private val stepPerRead: Duration = Duration.ZERO) :
    MonotonicClock {
    override fun now(): MonotonicTime = time.also { time += stepPerRead }

    fun pass(duration: Duration) {
        time += duration
    }
}
