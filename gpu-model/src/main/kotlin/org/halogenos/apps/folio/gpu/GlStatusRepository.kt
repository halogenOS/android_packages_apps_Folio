// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments

class GlStatusRepository(private val documents: BuildDocuments, private val probe: suspend () -> GlStatus?) {
    private val lock = Mutex()

    suspend fun status(): GlStatus = lock.withLock {
        documents.read(STATUS) ?: probe()?.also { documents.write(STATUS, it) } ?: GlStatus.Unavailable
    }

    suspend fun markUnavailable() = lock.withLock { documents.write(STATUS, GlStatus.Unavailable) }

    suspend fun recordFailure(failure: GlFailure): GlFailureEffect = failure.kind.effect.also { effect ->
        if (effect == GlFailureEffect.BUILD) markUnavailable()
    }

    private companion object {
        val STATUS = BuildDocument("gpuStatus", GlStatus.serializer())
    }
}
