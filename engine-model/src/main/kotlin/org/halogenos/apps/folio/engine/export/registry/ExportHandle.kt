// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.registry

import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.ExportRun
import org.halogenos.apps.folio.engine.export.run.ExportStop

sealed interface ExportStatus {
    data class Running(val progress: ExportProgress, val watchers: Int, val stop: ExportStop?) : ExportStatus {
        init {
            require(watchers >= 0) { "An export has no fewer than zero watchers" }
        }
    }

    data class Finished(val outcome: ExportOutcome, val seen: Boolean) : ExportStatus
}

data class ExportSpec(val source: ExportSource, val kind: SaveKind, val run: ExportRun)

interface ExportHandle {
    val identity: ExportIdentity
    val status: StateFlow<ExportStatus>

    fun stop(reason: ExportStop)

    fun detach()
}

sealed interface ExportStart {
    data class Started(val handle: ExportHandle) : ExportStart

    data class Busy(val running: ExportHandle) : ExportStart
}

fun interface RunningExports {
    fun find(id: ExportId): ExportHandle?
}
