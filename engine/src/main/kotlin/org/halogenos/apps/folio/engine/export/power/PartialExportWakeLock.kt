// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.power

import android.os.PowerManager
import kotlin.time.Duration

private const val WAKE_LOCK_TAG = "folio:export"

class PartialExportWakeLock(power: PowerManager) : ExportWakeLock {
    private val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
        setReferenceCounted(false)
    }

    override fun acquire(timeout: Duration) {
        require(timeout.isPositive()) { "A wake lock is held for a positive time, not $timeout" }
        lock.acquire(timeout.inWholeMilliseconds)
    }

    override fun release() = lock.release()
}
