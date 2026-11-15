// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.store.extensions.android.util.replaceText

private const val MARKER_EXTENSION = "json"

class FileActiveExportMarkers(private val directory: File) : ActiveExportMarkers {
    override suspend fun write(export: ActiveExport) = withContext(Dispatchers.IO) {
        markerOf(export.source).replaceText(Json.encodeToString(StoredActiveExport.serializer(), export.toStored()))
    }

    override suspend fun take(source: ExportSource): ActiveExport? = withContext(Dispatchers.IO) {
        val marker = markerOf(source)
        read(marker).also { marker.delete() }?.takeIf { it.source == source }
    }

    override suspend fun clear(source: ExportSource) = withContext(Dispatchers.IO) { markerOf(source).delete() }

    private fun read(marker: AtomicFile): ActiveExport? {
        val text = try {
            marker.readFully().decodeToString()
        } catch (_: FileNotFoundException) {
            return null
        }
        return try {
            Json.decodeFromString(StoredActiveExport.serializer(), text).toActiveExport()
        } catch (unreadable: IllegalArgumentException) {
            warn("An unreadable export marker reads as none", unreadable)
            null
        }
    }

    private fun markerOf(source: ExportSource) = AtomicFile(File(directory, "${source.digest}.$MARKER_EXTENSION"))
}
