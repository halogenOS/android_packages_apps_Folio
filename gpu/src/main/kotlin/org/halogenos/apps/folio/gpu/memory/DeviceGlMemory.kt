// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.memory

import android.app.ActivityManager
import android.content.Context
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.memory.InstalledMemory
import org.halogenos.apps.folio.gpu.GlBudget

class DeviceGlMemory(context: Context) {
    private val spare = DeviceSpareMemory(context)
    private val limit = GlBudget.limitFor(
        checkNotNull(context.getSystemService(ActivityManager::class.java)).installedMemory(),
    )

    fun budget(): GlBudget = GlBudget(limit, spare)
}

private fun ActivityManager.installedMemory(): InstalledMemory {
    val memory = ActivityManager.MemoryInfo().also(::getMemoryInfo)
    return InstalledMemory(total = ByteSize(memory.totalMem), lowRamDevice = isLowRamDevice)
}
