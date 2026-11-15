// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

interface HoldClock {
    fun markNow(): TimeMark

    suspend fun suspendUntil(deadline: TimeMark)
}

object MonotonicHoldClock : HoldClock {
    override fun markNow(): TimeMark = TimeSource.Monotonic.markNow()

    override suspend fun suspendUntil(deadline: TimeMark) = delay(-deadline.elapsedNow())
}
