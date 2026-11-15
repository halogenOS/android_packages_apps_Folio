// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.registry.ExportIdentity
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.videoeditor.export.ExportNoticeState

sealed interface ExportNotice {
    val kind: SaveKind
    val state: ExportNoticeState

    data class Progress(val export: ExportIdentity, val progress: ExportProgress) : ExportNotice {
        override val kind get() = export.kind
        override val state get() = ExportNoticeState.SAVING
    }

    data class Saved(override val kind: SaveKind, val media: SavedMedia) : ExportNotice {
        override val state get() = ExportNoticeState.SAVED
    }

    data class Failed(val export: ExportIdentity, val failure: ExportFailureReason) : ExportNotice {
        override val kind get() = export.kind
        override val state get() = ExportNoticeState.NOT_SAVED
    }

    data class Stopped(val export: ExportIdentity) : ExportNotice {
        override val kind get() = export.kind
        override val state get() = ExportNoticeState.NOT_SAVED
    }
}

fun ExportOutcome.noticeFor(export: ExportIdentity): ExportNotice = when (this) {
    is ExportOutcome.Completed -> ExportNotice.Saved(export.kind, result.media)
    is ExportOutcome.Failed -> ExportNotice.Failed(export, failure)
    is ExportOutcome.Stopped -> ExportNotice.Stopped(export)
}
