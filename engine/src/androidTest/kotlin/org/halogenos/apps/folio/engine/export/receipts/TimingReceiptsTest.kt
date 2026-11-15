// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.receipts

import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.time.Duration.Companion.microseconds
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageMeasurement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TimingReceiptsTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun aReceiptIsWrittenAsItsRecord() = runBlocking {
        val directory = File(temporary.root, "receipts")
        val receipt = receipt()

        TimingReceipts(directory).write(receipt)

        val written = File(directory, "${receipt.id}.json").readText()
        assertEquals(receipt, Json.decodeFromString(TimingReceipt.serializer(), written))
    }

    @Test
    fun anUnwritableDirectoryFailsTheWrite() {
        val directory = temporary.newFile("not-a-directory")

        assertThrows(IOException::class.java) { runBlocking { TimingReceipts(directory).write(receipt()) } }
    }

    private fun receipt() = checkNotNull(
        TimingReceipt.of(
            UUID.randomUUID(),
            elapsed = 2.microseconds,
            measurements = listOf(
                ExportStageMeasurement(ExportStage.VIDEO, 10, 1.microseconds, 1.microseconds, ByteSize(20)),
            ),
            restarts = emptyList(),
            retries = emptyList(),
            codecs = emptyList(),
        ),
    )
}
