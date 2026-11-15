// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.speed

import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.tools.speed.SpeedModule
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ScopeChoice
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.cut.CutToolKey
import org.halogenos.apps.folio.videoeditor.tools.partsWithOwnState

internal object SpeedToolKey : ToolKey

internal class SpeedTool : VideoTool {
    override val key = SpeedToolKey
    override val modules = listOf(SpeedModule)

    override fun availability(context: ToolContext): Availability =
        if (context.saveBusy) Availability.Restricted else Availability.Available

    override fun contributions(context: ToolContext): ToolContributions {
        val document = context.document
        return ToolContributions(
            tabActions = mapOf(CutToolKey to listOf(speedAction(context))),
            saveNotes = listOf(SpeedSaveNote.PREVIEW_UNAVAILABLE)
                .takeIf { context.transport?.rates != true && edited(document) }
                .orEmpty(),
            partBadge = context.partsWithOwnState(SpeedModule),
            partLabel = { part -> document.partRate(part).takeIf { it != Rate.NORMAL }?.let(::SpeedPartLabel) },
        )
    }

    private fun speedAction(context: ToolContext): HostAction {
        val part = context.selectedKeptPart()
        return HostAction(
            label = R.string.video_editor_speed,
            icon = AppIcon.SKIP_FORWARD,
            availability = if (part == null) {
                Availability.Unavailable(SpeedBlocker.NEEDS_PART)
            } else {
                availability(context)
            },
            run = {
                if (part != null) {
                    chooseScope(ScopeChoice.SELECTED_PART)
                    stage.openTemporaryPanel(speedPanel)
                }
            },
        )
    }
}

private fun VideoDocument.scopeOf(part: SourceInterval): EditScope.Part = cuts.partScope(part.start)

private fun VideoDocument.partRate(part: SourceInterval): Rate = modules.effective(SpeedModule, scopeOf(part)).rate

private fun ToolContext.selectedKeptPart(): EditScope.Part? =
    selection?.takeIf { selected -> document.cuts.sections.any { it.source == selected && !it.removed } }
        ?.let(document::scopeOf)
