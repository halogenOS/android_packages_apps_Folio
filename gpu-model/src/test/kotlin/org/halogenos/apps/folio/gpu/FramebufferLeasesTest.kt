// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.memory.SpareMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class FramebufferLeasesTest {
    private class StoredFramebuffer(
        override val size: PixelSize,
        override val format: WorkingFormat,
        val charge: GlBudget.Charge,
    ) : PooledFramebuffer

    private class RecordingStorage : FramebufferStorage<StoredFramebuffer> {
        val deleted = mutableListOf<StoredFramebuffer>()

        override fun allocate(size: PixelSize, format: WorkingFormat, charge: GlBudget.Charge) =
            StoredFramebuffer(size, format, charge)

        override fun delete(framebuffer: StoredFramebuffer) {
            deleted += framebuffer
            framebuffer.charge.close()
        }
    }

    private val small = PixelSize(64, 64)
    private val large = PixelSize(128, 64)
    private val frame = WorkingFormat.RGBA8.bytes(small)
    private val storage = RecordingStorage()

    private fun leasesWithin(limit: ByteSize): Pair<GlBudget, FramebufferLeases<StoredFramebuffer>> {
        val budget = GlBudget(limit, SpareMemory { limit })
        return budget to FramebufferLeases(budget, storage)
    }

    @Test
    fun anIdleFramebufferIsLeasedAgainOnlyForItsOwnSizeAndFormat() {
        val (_, leases) = leasesWithin(frame * 16)
        val first = leases.lease(small, WorkingFormat.RGBA8)
        leases.recycle(first)

        assertNotSame(first, leases.lease(small, WorkingFormat.RGBA16F))
        assertNotSame(first, leases.lease(large, WorkingFormat.RGBA8))
        assertSame(first, leases.lease(small, WorkingFormat.RGBA8))
        assertEquals(emptyList<StoredFramebuffer>(), storage.deleted)
    }

    @Test
    fun anAllocationThatDoesNotFitFreesTheOldestIdleFramebuffersFirst() {
        val (budget, leases) = leasesWithin(frame * 3)
        val oldest = leases.lease(small, WorkingFormat.RGBA8)
        val newer = leases.lease(small, WorkingFormat.RGBA8)
        val kept = leases.lease(small, WorkingFormat.RGBA8)
        leases.recycle(oldest)
        leases.recycle(newer)

        leases.lease(large, WorkingFormat.RGBA8)

        assertEquals(listOf(oldest, newer), storage.deleted)
        assertEquals(frame * 3, budget.charged)
        leases.recycle(kept)
        assertSame(kept, leases.lease(small, WorkingFormat.RGBA8))
    }

    @Test
    fun leasedFramebuffersAreNeverFreedToMakeRoom() {
        val (budget, leases) = leasesWithin(frame * 2)
        leases.lease(small, WorkingFormat.RGBA8)
        leases.lease(small, WorkingFormat.RGBA8)

        val refused = assertThrows(GlFailure.OutOfMemory.Budget::class.java) {
            leases.lease(small, WorkingFormat.RGBA8)
        }

        assertEquals(frame * 2, refused.charged)
        assertEquals(emptyList<StoredFramebuffer>(), storage.deleted)
        assertEquals(frame * 2, budget.charged)
    }

    @Test
    fun trimmingFreesEveryIdleFramebufferAndGivesItsBytesBack() {
        val (budget, leases) = leasesWithin(frame * 16)
        val idle = List(2) { leases.lease(small, WorkingFormat.RGBA8) }
        val leased = leases.lease(large, WorkingFormat.RGBA8)
        idle.forEach(leases::recycle)

        leases.trimIdle()

        assertEquals(idle, storage.deleted)
        assertEquals(leased.charge.size, budget.charged)
        assertNotSame(idle.first(), leases.lease(small, WorkingFormat.RGBA8))
    }

    @Test
    fun closingFreesIdleAndLeasedFramebuffers() {
        val (budget, leases) = leasesWithin(frame * 16)
        val idle = leases.lease(small, WorkingFormat.RGBA8)
        val leased = leases.lease(small, WorkingFormat.RGBA8)
        leases.recycle(idle)

        leases.close()

        assertEquals(setOf(idle, leased), storage.deleted.toSet())
        assertEquals(ByteSize.ZERO, budget.charged)
    }

    @Test
    fun onlyALeasedFramebufferIsRecycled() {
        val (_, leases) = leasesWithin(frame * 16)
        val framebuffer = leases.lease(small, WorkingFormat.RGBA8)
        leases.recycle(framebuffer)

        assertThrows(IllegalStateException::class.java) { leases.recycle(framebuffer) }
    }
}
