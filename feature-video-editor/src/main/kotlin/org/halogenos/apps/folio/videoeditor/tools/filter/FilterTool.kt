// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.filter

import androidx.compose.runtime.Composable
import org.halogenos.apps.folio.edit.tools.filter.FilterModule
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.TabDescriptor
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.partsWithOwnState
import org.halogenos.apps.folio.videoeditor.tools.pixelEffectAvailability

internal object FilterToolKey : ToolKey

internal class FilterTool : VideoTool {
    override val key = FilterToolKey
    override val tab = TabDescriptor(R.string.video_filter_tab, AppIcon.FILTER)
    override val modules = listOf(FilterModule)

    override fun availability(context: ToolContext): Availability = context.pixelEffectAvailability()

    override fun contributions(context: ToolContext) =
        ToolContributions(compare = true, partBadge = context.partsWithOwnState(FilterModule))

    @Composable
    override fun PinnedRow(host: ToolHost) = FilterChoices(host)

    @Composable
    override fun Panel(host: ToolHost) = FilterStrengthControls(host)
}
