// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.staged

import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.engine.export.plan.RenderRequest

class RetainedRender(private val resultsDirectory: File, deleting: CoroutineDispatcher) {
    private class Retained(val request: RenderRequest, val staged: StagedRender)

    private val deletions = SupervisorJob()
    private val deletionScope = CoroutineScope(deletions + deleting)
    private var retained: Retained? = null

    val keptBytes: ByteSize @Synchronized get() = ByteSize(retained?.staged?.file?.length() ?: 0)

    @Synchronized
    fun claim(request: RenderRequest): StagedRender? {
        val previous = takeRetained() ?: return null
        if (previous.request == request && previous.staged.file.length() > 0) return previous.staged
        discard(previous.staged)
        return null
    }

    @Synchronized
    fun keep(request: RenderRequest, staged: StagedRender) {
        takeRetained()?.staged?.takeIf { it !== staged }?.let(::discard)
        retained = Retained(request, staged)
    }

    @Synchronized
    fun clear() {
        takeRetained()?.staged?.let(::discard)
    }

    suspend fun clearAndJoin() {
        clear()
        deletions.children.toList().joinAll()
    }

    private fun takeRetained(): Retained? = retained.also { retained = null }

    private fun discard(result: StagedRender) {
        deletionScope.launch {
            result.file.delete()
            result.file.parentFile?.takeIf { it.parentFile == resultsDirectory }?.delete()
        }
    }
}
