// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.engine.export.plan.exportFailureReason
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.ExportStop

data class FinishedExport(val identity: ExportIdentity, val outcome: ExportOutcome)

class ExportRegistry(
    private val markers: ActiveExportMarkers,
    private val scope: CoroutineScope,
    private val clock: Clock,
) : RunningExports {
    private val starts = Mutex()
    private val mutableLatest = MutableStateFlow<RegistryHandle?>(null)
    val latest: StateFlow<ExportHandle?> = mutableLatest.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val finished: Flow<FinishedExport> = latest.filterNotNull().flatMapLatest { handle ->
        handle.status.filterIsInstance<ExportStatus.Finished>().take(1)
            .map { FinishedExport(handle.identity, it.outcome) }
    }

    suspend fun start(spec: ExportSpec): ExportStart = starts.withLock {
        running()?.let { return@withLock ExportStart.Busy(it) }
        markers.write(ActiveExport(spec.source, clock.instant(), spec.kind))
        val handle = RegistryHandle(ExportIdentity(ExportId.random(), spec.source, spec.kind), spec)
        mutableLatest.value = handle
        ExportStart.Started(handle)
    }

    override fun find(id: ExportId): ExportHandle? = mutableLatest.value?.takeIf { it.identity.id == id }

    fun attach(source: ExportSource): ExportHandle? =
        mutableLatest.value?.takeIf { it.identity.source == source && it.attach() }

    suspend fun interrupted(source: ExportSource): ActiveExport? = starts.withLock {
        if (running()?.identity?.source == source) null else markers.take(source)
    }

    private fun running(): RegistryHandle? = mutableLatest.value?.takeIf { it.status.value is ExportStatus.Running }

    private inner class RegistryHandle(override val identity: ExportIdentity, private val spec: ExportSpec) :
        ExportHandle {
        private val mutableStatus = MutableStateFlow<ExportStatus>(
            ExportStatus.Running(ExportProgress.STARTING, watchers = 1, stop = null),
        )
        override val status: StateFlow<ExportStatus> = mutableStatus.asStateFlow()
        private val run = scope.launch(start = CoroutineStart.UNDISPATCHED) { finish(outcome()) }

        override fun stop(reason: ExportStop) {
            val before = mutableStatus.getAndUpdate { status ->
                if (status is ExportStatus.Running && status.stop == null) status.copy(stop = reason) else status
            }
            if (before is ExportStatus.Running && before.stop == null) run.cancel()
        }

        fun attach(): Boolean {
            val before = mutableStatus.getAndUpdate { status ->
                when (status) {
                    is ExportStatus.Running -> status.copy(watchers = status.watchers + 1)
                    is ExportStatus.Finished -> status.copy(seen = true)
                }
            }
            return before is ExportStatus.Running ||
                (before is ExportStatus.Finished && !before.seen && before.outcome is ExportOutcome.Failed)
        }

        override fun detach() = mutableStatus.update { status ->
            when (status) {
                is ExportStatus.Running -> {
                    check(status.watchers > 0) { "An export is detached more often than it was attached" }
                    status.copy(watchers = status.watchers - 1)
                }
                is ExportStatus.Finished -> status
            }
        }

        private suspend fun outcome(): ExportOutcome = try {
            ExportOutcome.Completed(spec.run.run(::report))
        } catch (failure: Exception) {
            stopRequest()?.outcomeOf(failure) ?: ExportOutcome.Failed(failure.exportFailureReason, failure)
        }

        private fun report(progress: ExportProgress) = mutableStatus.update { status ->
            if (status is ExportStatus.Running) status.copy(progress = progress) else status
        }

        private fun stopRequest(): ExportStop? = (mutableStatus.value as? ExportStatus.Running)?.stop

        private suspend fun finish(outcome: ExportOutcome) = withContext(NonCancellable) {
            markers.clear(spec.source)
            if ((outcome as? ExportOutcome.Stopped)?.reason?.discardsResult == true) spec.run.discardResult()
            mutableStatus.update { status ->
                val watched = status is ExportStatus.Running && status.watchers > 0
                ExportStatus.Finished(outcome, seen = watched)
            }
        }
    }
}
