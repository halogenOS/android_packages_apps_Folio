// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.bytes.ByteSize

@Serializable
data class ExportStageCosts(val nanosPerUnit: Map<ExportStage, Double>) {
    init {
        require(nanosPerUnit.isNotEmpty()) { "Measured costs name at least one stage" }
        require(nanosPerUnit.values.all { it.isFinite() && it > 0 }) { "A measured cost is positive" }
    }
}

data class ExportStageMeasurement(
    val stage: ExportStage,
    val units: Long,
    val elapsed: Duration,
    val wallShare: Duration,
    val bytes: ByteSize,
) {
    init {
        require(units > 0) { "A measurement counts processed units" }
        require(wallShare.isPositive() && wallShare <= elapsed) { "A stage shares at most its own measured time" }
    }

    val nanosPerUnit: Double get() = wallShare.toDouble(DurationUnit.NANOSECONDS) / units
}

@Serializable
data class ExportCostEntry(val workload: ExportWorkload, val costs: ExportStageCosts)

class ExportCostModel(restored: List<ExportCostEntry> = emptyList()) {
    private val lock = Any()
    private val entries = restored.associate { it.workload to it.costs }.toMutableMap()

    fun costs(workload: ExportWorkload): ExportStageCosts? = synchronized(lock) { entries[workload] }

    fun record(workload: ExportWorkload, measurement: ExportStageMeasurement) = synchronized(lock) {
        val previous = entries[workload]?.nanosPerUnit.orEmpty()
        val measured = measurement.nanosPerUnit
        val averaged = previous[measurement.stage]?.let { (it + measured) / 2 } ?: measured
        entries[workload] = ExportStageCosts(previous + (measurement.stage to averaged))
    }

    fun entries(): List<ExportCostEntry> =
        synchronized(lock) { entries.map { (workload, costs) -> ExportCostEntry(workload, costs) } }
}
