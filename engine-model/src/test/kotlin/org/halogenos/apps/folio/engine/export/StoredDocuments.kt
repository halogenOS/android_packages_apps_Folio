// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export

import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments

class StoredDocuments : BuildDocuments {
    val stored = mutableMapOf<String, String>()

    override suspend fun <T : Any> read(document: BuildDocument<T>): T? =
        stored[document.name]?.let { Json.decodeFromString(document.serializer, it) }

    override suspend fun <T : Any> write(document: BuildDocument<T>, value: T) {
        stored[document.name] = Json.encodeToString(document.serializer, value)
    }

    override suspend fun delete(document: BuildDocument<*>) {
        stored.remove(document.name)
    }
}
