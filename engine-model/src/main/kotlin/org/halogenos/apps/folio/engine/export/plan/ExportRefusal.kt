// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.edit.output.RenderRefusal
import org.halogenos.apps.folio.edit.video.UnsupportedContent

sealed interface ExportRefusal {
    data class Content(val content: UnsupportedContent) : ExportRefusal

    data class Rendering(val refusal: RenderRefusal) : ExportRefusal

    data object NoResultTrack : ExportRefusal

    data object SeveralVideoTracks : ExportRefusal
}

class ExportRefused(val refusal: ExportRefusal) : Exception("The export cannot make this result: $refusal")

fun ExportRefusal.failure(): ExportFailure = ExportFailure(FailureClass.UNSUPPORTED_CONTENT, ExportRefused(this))
