// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.inspection

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.core.video.SourceTime

enum class Presentation {
    EXACT,
    KEYFRAME_FIRST,
}

data class InspectionRequest(
    val version: Int,
    val time: SourceTime,
    val presentation: Presentation = Presentation.EXACT,
    val end: SourceTime? = null,
) {
    val target: SourceTime get() = end ?: time
}

data class InspectionProgress(
    val requested: InspectionRequest,
    val presented: InspectionRequest? = null,
    private val waiting: List<Int> = emptyList(),
) {
    val presenting: Boolean get() = presented?.version != requested.version && requested.version in waiting

    internal fun waiting(request: InspectionRequest) = copy(waiting = waiting + request.version)

    internal fun done(request: InspectionRequest) = copy(waiting = waiting - request.version)
}

class InspectionQueue(
    private val scope: CoroutineScope,
    first: SourceTime,
    presentation: Presentation = Presentation.EXACT,
    end: SourceTime? = null,
    private val present: suspend (InspectionRequest) -> Boolean,
) {
    private val turns = Mutex()
    private val progress = MutableStateFlow(InspectionProgress(InspectionRequest(0, first, presentation, end)))

    val state: StateFlow<InspectionProgress> = progress.asStateFlow()

    val requested: InspectionRequest get() = progress.value.requested

    val presented: InspectionRequest? get() = progress.value.presented

    fun request(
        time: SourceTime,
        presentation: Presentation = Presentation.EXACT,
        end: SourceTime? = null,
    ): InspectionRequest = progress.updateAndGet {
        it.copy(requested = InspectionRequest(it.requested.version + 1, time, presentation, end))
    }.requested

    fun resolve(request: InspectionRequest, time: SourceTime): InspectionRequest {
        val exact = request.copy(time = time)
        progress.update { if (it.requested.version == request.version) it.copy(requested = exact) else it }
        return exact
    }

    fun isCurrent(request: InspectionRequest): Boolean = request.version == requested.version

    suspend fun awaitSuperseded(request: InspectionRequest) {
        progress.first { it.requested.version != request.version }
    }

    fun markPresented(request: InspectionRequest) =
        progress.update { if (it.requested.version == request.version) it.copy(presented = request) else it }

    fun forgetPresented() = progress.update { it.copy(presented = null) }

    fun submit(request: InspectionRequest) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { await(request) }
    }

    suspend fun await(request: InspectionRequest): Boolean {
        progress.update { it.waiting(request) }
        try {
            return turns.withLock { isCurrent(request) && presented?.version != request.version && present(request) }
        } finally {
            progress.update { it.done(request) }
        }
    }

    suspend fun <T> exclusive(block: suspend () -> T): T = turns.withLock { block() }
}
