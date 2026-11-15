// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.video.MediaDuration

@JvmInline
value class MonotonicTime(val nanos: Long) : Comparable<MonotonicTime> {
    operator fun minus(earlier: MonotonicTime): Duration = (nanos - earlier.nanos).nanoseconds

    operator fun plus(duration: Duration) = MonotonicTime(nanos + duration.inWholeNanoseconds)

    fun since(earlier: MonotonicTime): MediaDuration = MediaDuration((this - earlier).inWholeMicroseconds)

    override fun compareTo(other: MonotonicTime): Int = nanos.compareTo(other.nanos)
}

fun interface MonotonicClock {
    fun now(): MonotonicTime
}

object SystemMonotonicClock : MonotonicClock {
    override fun now() = MonotonicTime(System.nanoTime())
}
