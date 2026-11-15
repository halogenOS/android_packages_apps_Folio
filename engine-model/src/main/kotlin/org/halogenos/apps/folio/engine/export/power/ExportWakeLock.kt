// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.power

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.halogenos.apps.folio.engine.export.progress.ExportWork

interface ExportWakeLock {
    fun acquire(timeout: Duration)

    fun release()
}

class WakeLockRenewal(private val lock: ExportWakeLock, private val monotonicNow: () -> Duration) {
    private var renewedAtUnits: Long? = null
    private var expiry: Duration? = null

    fun update(work: ExportWork) {
        if (work.doneUnits == renewedAtUnits) return
        renewedAtUnits = work.doneUnits
        val timeout = (work.remaining ?: Duration.ZERO) * STALL_ALLOWANCE + MARGIN
        val expiresAt = monotonicNow() + timeout
        if (expiry?.let { expiresAt - it < RENEWAL_STEP } == true) return
        lock.acquire(timeout)
        expiry = expiresAt
    }

    private companion object {
        const val STALL_ALLOWANCE = 2
        val MARGIN = 10.minutes
        val RENEWAL_STEP = 1.minutes
    }
}
