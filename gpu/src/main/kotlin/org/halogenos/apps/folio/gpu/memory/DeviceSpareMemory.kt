// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.memory

import android.app.ActivityManager
import android.content.Context
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.memory.SpareMemory

class DeviceSpareMemory(context: Context) : SpareMemory {
    private val activities = checkNotNull(context.getSystemService(ActivityManager::class.java))

    override fun beforeLowMemory(): ByteSize {
        val memory = ActivityManager.MemoryInfo().also(activities::getMemoryInfo)
        return ByteSize(maxOf(memory.availMem - memory.threshold, 0L))
    }
}
