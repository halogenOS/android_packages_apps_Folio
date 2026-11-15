// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import androidx.compose.runtime.Composable
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.TabDescriptor
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.pixelEffectAvailability

internal object MarkupToolKey : ToolKey

internal class MarkupTool : VideoTool {
    override val key = MarkupToolKey
    override val tab = TabDescriptor(R.string.video_markup, AppIcon.EDIT)
    override val modules = listOf(MarkupModule)

    private val state = MarkupToolState()

    override fun availability(context: ToolContext): Availability = context.pixelEffectAvailability()

    override fun contributions(context: ToolContext) = ToolContributions(
        partBadge = { part ->
            val modules = context.document.modules
            modules[MarkupModule, context.document.cuts.partScope(part.start)]?.annotations?.isNotEmpty() == true
        },
    )

    @Composable
    override fun PinnedRow(host: ToolHost) = MarkupActionStrip(host, state)

    @Composable
    override fun Panel(host: ToolHost) = MarkupStyleControls(host, state)

    @Composable
    override fun PreviewOverlay(host: ToolHost) = MarkupPreviewOverlay(host, state)

    @Composable
    override fun Dialog(host: ToolHost) = MarkupDialogs(host, state)
}
