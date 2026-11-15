// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.run

import kotlin.time.Duration
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.progress.ExportMeterSnapshot
import org.halogenos.apps.folio.engine.export.progress.ExportWorkload
import org.halogenos.apps.folio.engine.export.staged.TrackCodecs

data class SavedMedia(val uri: String, val type: MimeType)

data class MeasuredExport(
    val workload: ExportWorkload,
    val snapshot: ExportMeterSnapshot,
    val codecs: List<TrackCodecs>,
    val elapsed: Duration,
)

data class ExportResult(val media: SavedMedia, val measured: MeasuredExport?)

sealed interface ExportOutcome {
    data class Completed(val result: ExportResult) : ExportOutcome

    data class Failed(val failure: ExportFailureReason, val cause: Exception) : ExportOutcome

    data class Stopped(val reason: ExportStop) : ExportOutcome
}
