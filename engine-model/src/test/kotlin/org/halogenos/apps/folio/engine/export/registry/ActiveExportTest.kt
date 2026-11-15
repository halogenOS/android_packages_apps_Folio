// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import java.time.Instant
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveExportTest {
    private val export = ActiveExport(
        ExportSource("content://media/external/video/media/1"),
        Instant.ofEpochMilli(10),
        SaveKind.Rendered(RenderedKind.AUDIO),
    )

    @Test
    fun `a marker survives its stored form`() {
        val text = Json.encodeToString(StoredActiveExport.serializer(), export.toStored())

        assertEquals(export, Json.decodeFromString(StoredActiveExport.serializer(), text).toActiveExport())
    }

    @Test
    fun `malformed or invalid markers do not read`() {
        val invalid = listOf(
            "not json",
            "{}",
            """{"source":"","startedEpochMillis":10,"kind":"video"}""",
            """{"source":"content://a","startedEpochMillis":0,"kind":"video"}""",
            """{"source":"content://a","startedEpochMillis":10,"kind":"poster"}""",
        )

        invalid.forEach { text ->
            val read = runCatching { Json.decodeFromString(StoredActiveExport.serializer(), text) }
            assertTrue(text, read.exceptionOrNull() is IllegalArgumentException)
        }
    }
}
