// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

import kotlin.time.Duration

data class ClockAnchor(val media: SourceTime, val systemTime: Duration, val rate: Float) {
    init {
        require(rate.isFinite() && rate >= 0f) { "A media clock runs at a finite rate of at least zero, not $rate" }
    }

    fun positionAt(time: Duration): SourceTime =
        media + MediaDuration(((time - systemTime).coerceAtLeast(Duration.ZERO) * rate.toDouble()).inWholeMicroseconds)
}
