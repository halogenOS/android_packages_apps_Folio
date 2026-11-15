// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.memory

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments

class BuildDocumentMemory<T : Any>(private val documents: BuildDocuments, name: String, entry: KSerializer<T>) :
    DeviceMemory<T> {
    private val document = BuildDocument(name, ListSerializer(entry))

    override suspend fun load(): List<T> = documents.read(document).orEmpty()

    override suspend fun save(entries: List<T>) = documents.write(document, entries)
}
