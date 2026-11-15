// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.media.encode.EncodeTransport
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportCostModelTest {
    private val workload = encoded("encoder")

    @Test
    fun aMeasurementUsesItsWallShareAndAveragesWithThePreviousExport() {
        val model = ExportCostModel()

        model.record(workload, measurement(ExportStage.VIDEO, units = 10, wallShareNanos = 100))
        model.record(workload, measurement(ExportStage.VIDEO, units = 10, wallShareNanos = 300))

        assertEquals(mapOf(ExportStage.VIDEO to 20.0), model.costs(workload)?.nanosPerUnit)
    }

    @Test
    fun measurementsOfDifferentStagesShareTheEntryOfTheirWorkload() {
        val model = ExportCostModel()

        model.record(workload, measurement(ExportStage.VIDEO, units = 10, wallShareNanos = 100))
        model.record(workload, measurement(ExportStage.CHECKING, units = 4, wallShareNanos = 8))

        assertEquals(mapOf(ExportStage.VIDEO to 10.0, ExportStage.CHECKING to 2.0), model.costs(workload)?.nanosPerUnit)
        assertEquals(1, model.entries().size)
    }

    private fun encoded(encoder: String) = ExportWorkload.Encoded(EncodeTransport.PLANE, encoder, ShortSide(1_080))

    private fun measurement(stage: ExportStage, units: Long, wallShareNanos: Long): ExportStageMeasurement {
        val measured = wallShareNanos.nanoseconds
        return ExportStageMeasurement(stage, units, elapsed = measured, wallShare = measured, ByteSize.ZERO)
    }
}
