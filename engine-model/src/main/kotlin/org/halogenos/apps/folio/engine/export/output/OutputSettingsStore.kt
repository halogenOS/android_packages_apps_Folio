// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.output

import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.halogenos.apps.folio.edit.output.OutputPreset

class OutputSettingsStore(private val documents: BuildDocuments) {
    suspend fun load(): OutputPreset = documents.read(LAST_ACCEPTED) ?: OutputPreset.Original

    suspend fun save(preset: OutputPreset) = documents.write(LAST_ACCEPTED, preset)

    private companion object {
        val LAST_ACCEPTED = BuildDocument("lastOutputPreset", OutputPreset.serializer())
    }
}
