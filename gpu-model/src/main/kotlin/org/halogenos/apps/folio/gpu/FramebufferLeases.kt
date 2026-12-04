// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.media.PixelSize

interface PooledFramebuffer {
    val size: PixelSize
    val format: WorkingFormat
}

interface FramebufferStorage<F : PooledFramebuffer> {
    fun allocate(size: PixelSize, format: WorkingFormat, charge: GlBudget.Charge): F

    fun delete(framebuffer: F)
}

class FramebufferLeases<F : PooledFramebuffer>(
    private val budget: GlBudget,
    private val storage: FramebufferStorage<F>,
) : AutoCloseable {
    private val idle = ArrayDeque<F>()
    private val leased = mutableSetOf<F>()

    fun lease(size: PixelSize, format: WorkingFormat): F {
        val framebuffer = idle.firstOrNull { it.size == size && it.format == format }?.also(idle::remove)
            ?: allocate(size, format)
        leased += framebuffer
        return framebuffer
    }

    fun recycle(framebuffer: F) {
        check(leased.remove(framebuffer)) { "The framebuffer is not leased from this pool" }
        idle.addLast(framebuffer)
    }

    fun trimIdle() {
        idle.forEach(storage::delete)
        idle.clear()
    }

    override fun close() {
        (idle + leased).forEach(storage::delete)
        idle.clear()
        leased.clear()
    }

    private fun allocate(size: PixelSize, format: WorkingFormat): F {
        val bytes = format.bytes(size)
        while (!budget.fits(bytes) && idle.isNotEmpty()) storage.delete(idle.removeFirst())
        return storage.allocate(size, format, budget.charge(bytes))
    }
}
