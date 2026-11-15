// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.power

import android.os.PowerManager
import java.util.concurrent.Executor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

fun thermalStatusIsHot(status: Int): Boolean = status >= PowerManager.THERMAL_STATUS_SEVERE

class PowerManagerThermalStatus(private val power: PowerManager) : ThermalStatus {
    override fun hot(): Flow<Boolean> = callbackFlow {
        val listener = PowerManager.OnThermalStatusChangedListener { trySend(thermalStatusIsHot(it)) }
        power.addThermalStatusListener(Executor { it.run() }, listener)
        trySend(thermalStatusIsHot(power.currentThermalStatus))
        awaitClose { power.removeThermalStatusListener(listener) }
    }.conflate().distinctUntilChanged()
}
