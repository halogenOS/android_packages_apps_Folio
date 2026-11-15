// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

enum class TickRounding(val partialTickBias: (tickUnit: Long) -> Long) {
    DOWN({ 0 }),
    NEAREST({ it / 2 }),
    UP({ it - 1 }),
}

fun Duration.ticksAt(perSecond: Long, rounding: TickRounding): Long {
    require(!isNegative() && perSecond > 0) { "Ticks at $perSecond per second cannot cover $this" }
    val second = 1.seconds.inWholeNanoseconds
    val nanoseconds = inWholeNanoseconds
    val partial = Math.multiplyExact(nanoseconds % second, perSecond)
    return Math.addExact(
        Math.multiplyExact(nanoseconds / second, perSecond),
        (partial + rounding.partialTickBias(second)) / second,
    )
}

fun durationOfTicks(ticks: Long, perSecond: Long): Duration {
    require(ticks >= 0 && perSecond > 0) { "$ticks ticks at $perSecond per second last no duration" }
    val partial = Math.multiplyExact(ticks % perSecond, 1.seconds.inWholeNanoseconds) / perSecond
    return (ticks / perSecond).seconds + partial.nanoseconds
}
