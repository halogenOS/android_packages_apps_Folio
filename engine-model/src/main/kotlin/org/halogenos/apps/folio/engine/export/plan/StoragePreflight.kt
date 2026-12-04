// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.time.TickRounding
import org.halogenos.apps.folio.core.time.ticksAt
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.video.BitRate

data class StoragePreflightResult(val required: ByteSize, val missing: ByteSize) {
    val allowed: Boolean get() = missing == ByteSize.ZERO
}

object StoragePreflight {
    val RESERVE: ByteSize = 64.mebibytes

    fun check(usable: ByteSize, estimatedResult: ByteSize): StoragePreflightResult =
        required(usable, estimatedResult * 2 + RESERVE)

    private fun required(usable: ByteSize, required: ByteSize) =
        StoragePreflightResult(required, if (required > usable) required - usable else ByteSize.ZERO)
}

object SizeEstimate {
    private const val CONTAINER_OVERHEAD_DIVISOR = 100L

    fun encoded(duration: MediaDuration, rates: List<BitRate>): ByteSize {
        val bitsPerSecond = rates.fold(0L) { total, rate -> Math.addExact(total, rate.bitsPerSecond) }
        if (bitsPerSecond == 0L) return ByteSize.ZERO
        val bits = duration.duration.ticksAt(bitsPerSecond, TickRounding.UP)
        val payload = ceilingDivide(bits, Byte.SIZE_BITS.toLong())
        return ByteSize(Math.addExact(payload, ceilingDivide(payload, CONTAINER_OVERHEAD_DIVISOR)))
    }

    private fun ceilingDivide(value: Long, divisor: Long): Long = if (value == 0L) 0L else 1 + (value - 1) / divisor
}
