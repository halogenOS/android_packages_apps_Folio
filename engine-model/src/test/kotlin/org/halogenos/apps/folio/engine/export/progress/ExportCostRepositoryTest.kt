// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.engine.export.StoredDocuments
import org.halogenos.apps.folio.media.encode.EncodeTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExportCostRepositoryTest {
    private val workload = ExportWorkload.Encoded(EncodeTransport.PLANE, "encoder", ShortSide(1_080))

    @Test
    fun withoutStoredEntriesNoCostIsKnown() = runBlocking {
        assertNull(ExportCostRepository(StoredDocuments()).restore().costs(workload))
    }

    @Test
    fun recordedCostsComeBackThroughTheirStoredForm() = runBlocking {
        val documents = StoredDocuments()
        val time = 100.nanoseconds
        val measured =
            ExportStageMeasurement(ExportStage.VIDEO, units = 10, elapsed = time, wallShare = time, ByteSize.ZERO)

        ExportCostRepository(documents).record(workload, listOf(measured))

        val restored = ExportCostRepository(documents).restore().costs(workload)
        assertEquals(mapOf(ExportStage.VIDEO to 10.0), restored?.nanosPerUnit)
    }
}
