// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.output

import org.halogenos.apps.folio.videoeditor.output.SheetOutput
import org.halogenos.apps.folio.videoeditor.output.customStart
import org.halogenos.apps.folio.videoeditor.output.lastWritable
import org.halogenos.apps.folio.videoeditor.tools.SaveRow
import org.halogenos.apps.folio.videoeditor.tools.SaveRowPlacement
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool

internal object OutputToolKey : ToolKey

private val outputRows = ToolContributions(
    saveRows = listOf(
        SaveRow.Custom(SaveRowPlacement.BEFORE_SUMMARY) { output -> OutputPresetRow(this, output.customStart) },
        SaveRow.Custom { output ->
            val resolving = output is SheetOutput.Resolving
            output.lastWritable?.let { CustomOutputRows(this, it.resolution, resolving) }
        },
    ),
)

internal class OutputTool : VideoTool {
    override val key = OutputToolKey

    override fun contributions(context: ToolContext) = outputRows
}
