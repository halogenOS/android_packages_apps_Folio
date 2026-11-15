// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import org.halogenos.apps.folio.edit.video.UnsupportedContent
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.videoeditor.tools.Availability

internal sealed interface SaveBlocker {
    data class Source(val content: UnsupportedContent) : SaveBlocker

    data class AnotherExport(val progress: ExportProgress) : SaveBlocker

    data class Tool(val reason: Availability.Unavailable) : SaveBlocker
}

internal sealed interface SaveAvailability {
    data object Allowed : SaveAvailability

    data class Blocked(val blockers: List<SaveBlocker>) : SaveAvailability {
        init {
            require(blockers.isNotEmpty())
        }
    }

    companion object {
        fun of(
            source: UnsupportedContent?,
            otherExport: ExportProgress?,
            tools: List<Availability.Unavailable>,
        ): SaveAvailability {
            val blockers = listOfNotNull(
                source?.let(SaveBlocker::Source),
                otherExport?.let(SaveBlocker::AnotherExport),
            ) + tools.map(SaveBlocker::Tool)
            return if (blockers.isEmpty()) Allowed else Blocked(blockers)
        }
    }
}
