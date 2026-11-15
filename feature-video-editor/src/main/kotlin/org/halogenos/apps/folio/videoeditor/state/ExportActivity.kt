// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.registry.ExportHandle
import org.halogenos.apps.folio.engine.export.registry.ExportRegistry
import org.halogenos.apps.folio.engine.export.registry.ExportSource
import org.halogenos.apps.folio.engine.export.registry.ExportStatus

internal data class RunningExport(val source: ExportSource, val kind: SaveKind, val progress: ExportProgress)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun ExportRegistry.runningExport(scope: CoroutineScope): StateFlow<RunningExport?> =
    latest.flatMapLatest { handle -> handle?.runningExport() ?: flowOf(null) }
        .stateIn(scope, SharingStarted.Eagerly, initialValue = null)

private fun ExportHandle.runningExport() = status.map { status ->
    (status as? ExportStatus.Running)?.let { RunningExport(identity.source, identity.kind, it.progress) }
}
