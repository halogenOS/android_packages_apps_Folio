// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import java.time.Instant
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.engine.export.plan.SaveKind

data class ActiveExport(val source: ExportSource, val started: Instant, val kind: SaveKind)

interface ActiveExportMarkers {
    suspend fun write(export: ActiveExport)

    suspend fun take(source: ExportSource): ActiveExport?

    suspend fun clear(source: ExportSource)
}

@Serializable
internal data class StoredActiveExport(
    val source: ExportSource,
    val startedEpochMillis: Long,
    val kind: SaveKind,
) {
    init {
        require(startedEpochMillis > 0) { "An export started after the epoch, not at $startedEpochMillis" }
    }

    fun toActiveExport() = ActiveExport(source, Instant.ofEpochMilli(startedEpochMillis), kind)
}

internal fun ActiveExport.toStored() = StoredActiveExport(source, started.toEpochMilli(), kind)
