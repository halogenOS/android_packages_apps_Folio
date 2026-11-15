// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.serializer
import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.GlFailureEffect
import org.halogenos.apps.folio.gpu.GlStatus
import org.halogenos.apps.folio.gpu.gl.GlPlatform

fun interface GlFailureReport {
    suspend fun record(failure: GlFailure)
}

class PreviewGlAvailability(private val platform: GlPlatform, private val documents: BuildDocuments) :
    GlFailureReport {
    private val loading = Mutex()
    private var failures: PreviewGlFailures? = null

    suspend fun available(): Boolean = !failures().stopped && platform.status.status() is GlStatus.Available

    override suspend fun record(failure: GlFailure) {
        if (platform.status.recordFailure(failure) != GlFailureEffect.PROCESS) return
        when (val decision = failures().recordFailure()) {
            GlStopDecision.GoOn -> Unit
            is GlStopDecision.StopForProcess -> {
                documents.write(FAILED_PROCESSES_IN_A_ROW, decision.processesInARow)
                if (decision.stopsForBuild) platform.status.markUnavailable()
            }
        }
    }

    private suspend fun failures(): PreviewGlFailures = loading.withLock {
        failures ?: PreviewGlFailures(takeEarlierProcesses()).also { failures = it }
    }

    private suspend fun takeEarlierProcesses(): Int =
        (documents.read(FAILED_PROCESSES_IN_A_ROW) ?: 0).also { documents.delete(FAILED_PROCESSES_IN_A_ROW) }

    private companion object {
        val FAILED_PROCESSES_IN_A_ROW = BuildDocument("previewGlFailedProcessesInARow", Int.serializer())
    }
}
