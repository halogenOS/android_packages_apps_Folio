// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.memory.InstalledMemory
import org.halogenos.apps.folio.core.memory.SpareMemory

class GlBudget(val limit: ByteSize, private val spare: SpareMemory) {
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
        refusalOf(frame, capabilities)?.let { throw it }
        val working = WorkingFormat.RGBA8.workingSet(frame)
        val available = spare.beforeLowMemory()
        if (working > available) throw GlFailure.OutOfMemory.LowMemory(requested = working, spare = available)
    }

    fun refusalOf(frame: PixelSize, capabilities: GlCapabilities): GlFailure? {
        val working = WorkingFormat.RGBA8.workingSet(frame)
        return when {
            frame.longSide > capabilities.maxSide -> GlFailure.TooLarge(frame, capabilities.maxSide)
            working > limit -> GlFailure.OutOfMemory.Budget(requested = working, charged = ByteSize.ZERO, limit = limit)
            else -> null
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
        private const val DEVICE_MEMORY_SHARE_DENOMINATOR = 24
        private const val LOW_RAM_DEVICE_MEMORY_SHARE_DENOMINATOR = 48

        fun limitFor(memory: InstalledMemory): ByteSize {
            val denominator =
                if (memory.lowRamDevice) LOW_RAM_DEVICE_MEMORY_SHARE_DENOMINATOR else DEVICE_MEMORY_SHARE_DENOMINATOR
            return minOf(CEILING, memory.total / denominator)
        }
    }
}
