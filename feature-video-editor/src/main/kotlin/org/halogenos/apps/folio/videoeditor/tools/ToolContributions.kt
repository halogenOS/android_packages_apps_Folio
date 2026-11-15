// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.lanes.StripLaneAxis
import org.halogenos.apps.folio.videoeditor.output.SheetOutput

internal data class HostAction(
    @param:StringRes val label: Int,
    val icon: AppIcon? = null,
    val availability: Availability = Availability.Available,
    val run: suspend ToolHost.() -> Unit,
)

internal enum class SaveRowPlacement {
    BEFORE_SUMMARY,
    AFTER_SUMMARY,
}

internal interface SaveRowValue {
    @Composable
    fun text(): String
}

internal interface SaveNote {
    @Composable
    fun text(): String
}

internal interface SaveBadge {
    @Composable
    fun text(): String
}

internal interface PartLabel {
    @Composable
    fun text(): String
}

internal sealed interface SaveRow {
    val placement: SaveRowPlacement

    data class Valued(
        @param:StringRes val label: Int,
        val value: SaveRowValue,
        override val placement: SaveRowPlacement = SaveRowPlacement.AFTER_SUMMARY,
    ) : SaveRow

    data class Custom(
        override val placement: SaveRowPlacement = SaveRowPlacement.AFTER_SUMMARY,
        val content: @Composable ToolHost.(SheetOutput) -> Unit,
    ) : SaveRow
}

internal typealias TabSection = @Composable (ToolHost) -> Unit

internal typealias LaneProvider = @Composable (StripLaneAxis, ToolHost) -> Unit

internal class TrackChoice(
    @param:StringRes val label: Int,
    val pinnedRow: @Composable (ToolHost) -> Unit,
    val panel: @Composable (ToolHost) -> Unit,
)

internal data class ToolContributions(
    val moreItems: List<HostAction> = emptyList(),
    val saveActions: List<HostAction> = emptyList(),
    val tabActions: Map<ToolKey, List<HostAction>> = emptyMap(),
    val saveRows: List<SaveRow> = emptyList(),
    val saveNotes: List<SaveNote> = emptyList(),
    val saveBlockers: List<Availability.Unavailable> = emptyList(),
    val saveBadges: List<SaveBadge> = emptyList(),
    val previewOverlays: Map<ToolKey, TabSection> = emptyMap(),
    val partBadge: (SourceInterval) -> Boolean = { false },
    val partLabel: (SourceInterval) -> PartLabel? = { null },
    val trimHandles: Boolean = false,
    val compare: Boolean = false,
    val previewInset: Dp = 0.dp,
    val previewDocument: (VideoDocument) -> VideoDocument = { it },
    val lanes: Map<ToolKey, LaneProvider> = emptyMap(),
    val trackChoices: Map<ToolKey, List<TrackChoice>> = emptyMap(),
) {
    val tabs: Set<ToolKey> get() = tabActions.keys + trackChoices.keys
}
