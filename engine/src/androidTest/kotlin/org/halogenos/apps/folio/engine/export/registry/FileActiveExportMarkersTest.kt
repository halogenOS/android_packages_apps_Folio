// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileActiveExportMarkersTest {
    @get:Rule val temporary = TemporaryFolder()

    private val directory by lazy { File(temporary.root, "video-export/active") }
    private val markers by lazy { FileActiveExportMarkers(directory) }
    private val source = ExportSource("content://media/external/video/media/1")
    private val export = ActiveExport(source, Instant.ofEpochMilli(10), SaveKind.Rendered(RenderedKind.VIDEO))

    @Test
    fun aWrittenMarkerIsTakenOnce() = runBlocking {
        markers.write(export)

        assertEquals(export, markers.take(source))
        assertNull(markers.take(source))
    }

    @Test
    fun markersOfTwoSourcesStayApart() = runBlocking {
        val other = export.copy(
            source = ExportSource("content://media/external/video/media/2"),
            kind = SaveKind.Rendered(RenderedKind.AUDIO),
        )
        markers.write(export)
        markers.write(other)
        markers.clear(source)

        assertNull(markers.take(source))
        assertEquals(other, markers.take(other.source))
    }

    @Test
    fun anUnreadableMarkerReadsAsNoneAndGoes() = runBlocking {
        markers.write(export)
        directory.listFiles().orEmpty().single().writeText("not json")

        assertNull(markers.take(source))
        assertEquals(0, directory.listFiles().orEmpty().size)
    }
}
