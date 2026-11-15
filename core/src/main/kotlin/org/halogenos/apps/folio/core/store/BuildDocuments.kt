// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.store

import kotlinx.serialization.KSerializer

class BuildDocument<T : Any>(val name: String, val serializer: KSerializer<T>)

interface BuildDocuments {
    suspend fun <T : Any> read(document: BuildDocument<T>): T?

    suspend fun <T : Any> write(document: BuildDocument<T>, value: T)

    suspend fun delete(document: BuildDocument<*>)
}
