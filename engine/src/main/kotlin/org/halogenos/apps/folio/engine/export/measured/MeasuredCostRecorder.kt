// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.measured

import java.io.IOException
import java.util.UUID
import org.halogenos.apps.folio.engine.export.progress.ExportCostRepository
import org.halogenos.apps.folio.engine.export.progress.measurements
import org.halogenos.apps.folio.engine.export.receipts.TimingReceipts
import org.halogenos.apps.folio.engine.export.receipts.toReceipt
import org.halogenos.apps.folio.engine.export.registry.ExportRegistry
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.MeasuredExport
import org.halogenos.apps.folio.logging.warn

class MeasuredCostRecorder(private val costs: ExportCostRepository, private val receipts: TimingReceipts?) {
    suspend fun recordCostsOf(exports: ExportRegistry) = exports.finished.collect { finished ->
        (finished.outcome as? ExportOutcome.Completed)?.result?.measured?.let { record(it) }
    }

    private suspend fun record(measured: MeasuredExport) {
        try {
            costs.record(measured.workload, measured.snapshot.measurements)
        } catch (unstored: IllegalStateException) {
            warn("The measured export costs were not stored", unstored)
        }
        val receipt = measured.toReceipt(UUID.randomUUID()) ?: return
        try {
            receipts?.write(receipt)
        } catch (unwritten: IOException) {
            warn("The timing receipt ${receipt.id} was not written", unwritten)
        }
    }
}
