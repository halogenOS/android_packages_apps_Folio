// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments

class ExportCostRepository(private val documents: BuildDocuments) {
    private val lock = Mutex()

    suspend fun restore(): ExportCostModel = lock.withLock { read() }

    suspend fun record(workload: ExportWorkload, measurements: List<ExportStageMeasurement>) = lock.withLock {
        val model = read()
        measurements.forEach { model.record(workload, it) }
        documents.write(ENTRIES, model.entries())
    }

    private suspend fun read() = ExportCostModel(documents.read(ENTRIES).orEmpty())

    private companion object {
        val ENTRIES = BuildDocument("exportCosts", ListSerializer(ExportCostEntry.serializer()))
    }
}
