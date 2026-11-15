// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.power

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.engine.export.progress.ExportWork
import org.junit.Assert.assertEquals
import org.junit.Test

class WakeLockRenewalTest {
    private var now = Duration.ZERO
    private val lock = RecordingWakeLock()
    private val renewal = WakeLockRenewal(lock) { now }

    @Test
    fun `the first update holds the lock for ten minutes and no new units keep it`() {
        renewal.update(ExportWork(doneUnits = 0, remaining = null))
        now += 2.minutes
        renewal.update(ExportWork(doneUnits = 0, remaining = null))

        assertEquals(listOf(10.minutes), lock.timeouts)
    }

    @Test
    fun `advancing units renew the lock once its expiry moves by a minute`() {
        renewal.update(ExportWork(doneUnits = 0, remaining = null))
        now = 59_999.milliseconds
        renewal.update(ExportWork(doneUnits = 5, remaining = null))
        assertEquals(listOf(10.minutes), lock.timeouts)

        now = 1.minutes
        renewal.update(ExportWork(doneUnits = 6, remaining = null))
        assertEquals(listOf(10.minutes, 10.minutes), lock.timeouts)
    }

    @Test
    fun `the timeout is twice the time left plus ten minutes`() {
        renewal.update(ExportWork(doneUnits = 0, remaining = null))
        renewal.update(ExportWork(doneUnits = 1, remaining = 40.seconds))

        assertEquals(listOf(10.minutes, 10.minutes + 80.seconds), lock.timeouts)
    }

    @Test
    fun `a restart that lowers the done units still renews the lock`() {
        renewal.update(ExportWork(doneUnits = 50, remaining = null))
        now = 1.minutes
        renewal.update(ExportWork(doneUnits = 0, remaining = null))

        assertEquals(2, lock.timeouts.size)
    }

    private class RecordingWakeLock : ExportWakeLock {
        val timeouts = mutableListOf<Duration>()

        override fun acquire(timeout: Duration) {
            timeouts += timeout
        }

        override fun release() = Unit
    }
}
