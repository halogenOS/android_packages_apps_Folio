// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.receipts

import java.util.UUID
import kotlin.time.Duration.Companion.microseconds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.engine.export.progress.ExportRestart
import org.halogenos.apps.folio.engine.export.progress.ExportRestartReason
import org.halogenos.apps.folio.engine.export.progress.ExportRetry
import org.halogenos.apps.folio.engine.export.progress.ExportRetryReason
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageMeasurement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimingReceiptTest {
    private val id = UUID.fromString("0b6f3f9e-8a1e-4f0e-9a43-0d6a51c7d3a1")

    @Test
    fun `an export without a measured stage leaves no receipt`() {
        assertNull(receipt())
    }

    @Test
    fun `a stage measured beside another records two concurrent jobs`() {
        val receipt = receipt(
            ExportStageMeasurement(ExportStage.VIDEO, 10, elapsed = 4.microseconds, 2.microseconds, ByteSize(20)),
            restarts = listOf(ExportRestart(ExportStage.VIDEO, ExportRestartReason.FULL_DECODE, total = 5)),
            retries = listOf(ExportRetry(ExportStage.CHECKING, ExportRetryReason.OPERATING_RATE)),
        )

        val json = Json.parseToJsonElement(Json.encodeToString(TimingReceipt.serializer(), checkNotNull(receipt)))
            .jsonObject
        assertEquals(1, json.getValue("version").jsonPrimitive.int)
        assertEquals(id.toString(), json.getValue("id").jsonPrimitive.content)
        assertEquals(2_000L, json.getValue("elapsedNanos").jsonPrimitive.long)
        val stage = json.getValue("stages").jsonArray.single().jsonObject
        assertEquals("video", stage.getValue("stage").jsonPrimitive.content)
        assertEquals(4_000L, stage.getValue("elapsedNanos").jsonPrimitive.long)
        assertEquals(10L, stage.getValue("units").jsonPrimitive.long)
        assertEquals(20L, stage.getValue("bytes").jsonPrimitive.long)
        assertEquals(2_000L, stage.getValue("wallShareNanos").jsonPrimitive.long)
        assertEquals(2, stage.getValue("concurrentJobs").jsonPrimitive.int)
        val restart = json.getValue("restarts").jsonArray.single().jsonObject
        assertEquals("full-decode", restart.getValue("reason").jsonPrimitive.content)
        assertEquals(5L, restart.getValue("total").jsonPrimitive.long)
        val retry = json.getValue("retries").jsonArray.single().jsonObject
        assertEquals("checking", retry.getValue("stage").jsonPrimitive.content)
    }

    private fun receipt(
        vararg stages: ExportStageMeasurement,
        restarts: List<ExportRestart> = emptyList(),
        retries: List<ExportRetry> = emptyList(),
    ) = TimingReceipt.of(id, 2.microseconds, stages.toList(), restarts, retries, codecs = emptyList())
}
