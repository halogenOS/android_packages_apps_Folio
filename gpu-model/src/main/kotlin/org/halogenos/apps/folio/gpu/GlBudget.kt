// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.media.PixelSize

class GlBudget(val limit: ByteSize) {
    var charged = ByteSize.ZERO
        private set

    var peak = ByteSize.ZERO
        private set

    fun fits(size: ByteSize): Boolean = charged + size <= limit

    fun remainingBeside(reserved: ByteSize): ByteSize = if (reserved < limit) limit - reserved else ByteSize.ZERO

    fun charge(size: ByteSize): Charge {
        if (!fits(size)) throw GlFailure.OutOfMemory.Budget(requested = size, charged = charged, limit = limit)
        charged += size
        peak = maxOf(peak, charged)
        return Charge(size)
    }

    fun admit(frame: PixelSize, capabilities: GlCapabilities) {
        if (frame.longSide > capabilities.maxSide) throw GlFailure.TooLarge(frame, capabilities.maxSide)
        val working = WorkingFormat.RGBA8.workingSet(frame)
        if (working > limit) {
            throw GlFailure.OutOfMemory.Budget(requested = working, charged = ByteSize.ZERO, limit = limit)
        }
    }

    inner class Charge internal constructor(val size: ByteSize) : AutoCloseable {
        private var open = true

        override fun close() {
            if (!open) return
            open = false
            charged -= size
        }
    }

    companion object {
        private val CEILING = 160.mebibytes
        private const val HEAP_SHARE_NUMERATOR = 2
        private const val HEAP_SHARE_DENOMINATOR = 5

        fun limitForHeapClass(heapClass: ByteSize): ByteSize =
            minOf(CEILING, heapClass * HEAP_SHARE_NUMERATOR / HEAP_SHARE_DENOMINATOR)
    }
}
