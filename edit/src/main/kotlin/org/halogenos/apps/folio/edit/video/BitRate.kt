// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class BitRate(val bitsPerSecond: Long) : Comparable<BitRate> {
    init {
        require(bitsPerSecond > 0) { "A bit rate is positive" }
    }

    val wholeKbps: Long get() = bitsPerSecond / BITS_PER_KILOBIT

    val megabitsPerSecond: Double get() = bitsPerSecond.toDouble() / BITS_PER_MEGABIT

    override fun compareTo(other: BitRate): Int = bitsPerSecond.compareTo(other.bitsPerSecond)

    companion object {
        const val BITS_PER_KILOBIT = 1_000L
        const val BITS_PER_MEGABIT = 1_000_000L
        const val KILOBITS_PER_MEGABIT = BITS_PER_MEGABIT / BITS_PER_KILOBIT

        fun ofKbps(kbps: Long) = BitRate(Math.multiplyExact(kbps, BITS_PER_KILOBIT))
    }
}
