// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.cut

import androidx.compose.runtime.Composable
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.TabDescriptor
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool

internal object CutToolKey : ToolKey

internal class CutTool(private val cuts: CutOperations) : VideoTool {
    override val key = CutToolKey
    override val tab = TabDescriptor(R.string.video_editor_cut, AppIcon.EDIT)

    override fun contributions(context: ToolContext) = ToolContributions(trimHandles = true)

    override fun edited(document: VideoDocument): Boolean = document.cuts.changed

    @Composable
    override fun PinnedRow(host: ToolHost) = CutPinnedRow(cuts)

    @Composable
    override fun LoadingRow(host: ToolHost) = CutPinnedRow(cuts)

    @Composable
    override fun Panel(host: ToolHost) = CutDetails(cuts, host)
}
