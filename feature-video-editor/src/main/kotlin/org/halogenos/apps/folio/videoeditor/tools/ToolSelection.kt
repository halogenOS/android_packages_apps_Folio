// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import org.halogenos.apps.folio.core.video.SourceInterval

internal class ToolSelection(
    val tool: VideoTool,
    val context: ToolContext,
    val contributions: Map<ToolKey, ToolContributions>,
) {
    private val all = contributions.values

    val active: ToolContributions = contributions.getValue(tool.key)

    val previewOverlays: List<TabSection> = all.mapNotNull { it.previewOverlays[tool.key] }

    val lanes: List<LaneProvider> = all.mapNotNull { it.lanes[tool.key] }

    val saveBlockers: List<Availability.Unavailable> = all.flatMap { it.saveBlockers }

    val moreItems: List<HostAction> =
        all.flatMap { it.moreItems } + all.flatMap { it.saveActions }.map { it.heldBy(saveBlockers) }

    val saveRows: List<SaveRow> = all.flatMap { it.saveRows }

    val saveNotes: List<SaveNote> = all.flatMap { it.saveNotes }

    val saveBadges: List<SaveBadge> = all.flatMap { it.saveBadges }

    private val partBadges = all.map { it.partBadge }

    private val partLabels = all.map { it.partLabel }

    fun tabActions(tab: ToolKey): List<HostAction> = all.flatMap { it.tabActions[tab].orEmpty() }

    fun trackChoices(tab: ToolKey): List<TrackChoice> = all.flatMap { it.trackChoices[tab].orEmpty() }

    fun hasPartBadge(part: SourceInterval): Boolean = partBadges.any { it(part) }

    fun partLabel(part: SourceInterval): PartLabel? = partLabels.firstNotNullOfOrNull { it(part) }
}

private fun HostAction.heldBy(blockers: List<Availability.Unavailable>): HostAction =
    if (availability == Availability.Available && blockers.isNotEmpty()) copy(availability = blockers.first()) else this
