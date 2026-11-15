// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.cut

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.video.RemoveResult
import org.halogenos.apps.folio.edit.video.SplitBlocker
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.edit.video.VideoSection
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.HostActionChip
import org.halogenos.apps.folio.videoeditor.timeline.TimelineSizes
import org.halogenos.apps.folio.videoeditor.timeline.clockText
import org.halogenos.apps.folio.videoeditor.timeline.currentLocale
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

private val CutButtonHeight = 56.dp
private val CutButtonIconSize = 20.dp
private val ProgressSize = 16.dp
private val ProgressStroke = 2.dp
private val InfoRowHeight = 28.dp

@Composable
internal fun CutPinnedRow(cuts: CutOperations) {
    val selected by cuts.selectedSection.collectAsState()
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = TimelineSizes.HorizontalPadding, vertical = TimelineSizes.Unit),
        horizontalArrangement = Arrangement.spacedBy(TimelineSizes.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        selected?.let { SectionActions(cuts, it) } ?: CutHereButton(cuts, Modifier.weight(1f))
    }
}

private sealed interface CutDetailChip {
    data object ExactTimes : CutDetailChip

    data object Sections : CutDetailChip

    data class Action(val action: HostAction) : CutDetailChip
}

@Composable
internal fun CutDetails(cuts: CutOperations, host: ToolHost) {
    val document by host.document.collectAsState()
    val selected by cuts.selectedSection.collectAsState()
    selected?.let { SelectedSectionRow(it) }
    val sections = NumberFormat.getIntegerInstance(currentLocale()).format(document.cuts.sections.size)
    val sectionsLabel = stringResource(R.string.video_cut_sections)
    val exactTimesLabel = stringResource(R.string.video_cut_exact_times)
    val chips = listOf(CutDetailChip.ExactTimes, CutDetailChip.Sections) +
        host.tabActions(CutToolKey).map(CutDetailChip::Action)
    ChipStrip(chips) { chip ->
        when (chip) {
            CutDetailChip.ExactTimes -> EditorChip(exactTimesLabel, cuts::showExactTimes)
            CutDetailChip.Sections -> EditorChip(sectionsLabel, cuts::showSections, badge = sections)
            is CutDetailChip.Action -> HostActionChip(chip.action, host)
        }
    }
    DurationTotals(document.cuts)
}

@Composable
private fun RowScope.SectionActions(cuts: CutOperations, selected: VideoSection) {
    val removal by cuts.removal.collectAsState()
    val lastKept = removal is RemoveResult.Blocked
    val lastKeptReason = stringResource(R.string.video_cut_last_section)
    val label = when {
        selected.removed -> R.string.video_cut_restore
        lastKept -> R.string.video_cut_remove_last
        else -> R.string.video_cut_remove
    }
    FilledTonalButton(
        { if (selected.removed) cuts.restoreSelected() else cuts.removeSelected() },
        Modifier.weight(1f)
            .height(CutButtonHeight)
            .semantics { if (lastKept) stateDescription = lastKeptReason },
        enabled = !lastKept,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
    }
    TextButton({ cuts.clearSelection() }, Modifier.weight(1f).height(CutButtonHeight)) {
        Text(stringResource(R.string.video_cut_done), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CutHereButton(cuts: CutOperations, modifier: Modifier) {
    val pending by cuts.pending.collectAsState()
    val availability by cuts.availability.collectAsState()
    val unavailable = availability as? CutAvailability.Unavailable
    val queued = stringResource(R.string.video_cut_queued)
    val reason = if (pending) queued else unavailable?.let { stringResource(it.reason) }
    val label = when {
        pending -> R.string.video_cut_label_queued
        unavailable != null -> unavailable.label
        else -> R.string.video_cut_here
    }
    Button(
        cuts::cutAtShownFrame,
        modifier.height(CutButtonHeight).semantics { reason?.let { stateDescription = it } },
        enabled = unavailable == null,
    ) {
        if (pending) {
            CircularProgressIndicator(
                Modifier.size(ProgressSize),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = ProgressStroke,
            )
        } else {
            AppIconImage(AppIcon.EDIT, size = CutButtonIconSize)
        }
        Text(
            stringResource(label),
            Modifier.padding(start = TimelineSizes.Gap),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun SelectedSectionRow(selected: VideoSection) {
    val locale = currentLocale()
    InfoRow {
        InfoLabel(R.string.video_cut_selected_section, Modifier.weight(1f))
        InfoValue(
            stringResource(
                R.string.video_cut_section_span,
                selected.visible.start.clockText(locale),
                selected.visible.end.clockText(locale),
            ),
        )
    }
}

@Composable
private fun DurationTotals(cuts: VideoCuts) {
    InfoRow(Arrangement.spacedBy(TimelineSizes.HorizontalPadding)) {
        Total(R.string.video_timeline_kept, cuts.resultDuration)
        Total(R.string.video_timeline_removed, cuts.removedDuration)
    }
}

@Composable
private fun Total(@StringRes label: Int, duration: MediaDuration) {
    Row(horizontalArrangement = Arrangement.spacedBy(TimelineSizes.Gap)) {
        InfoLabel(label)
        InfoValue(duration.clockText(currentLocale()))
    }
}

@Composable
private fun InfoRow(
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(TimelineSizes.Gap),
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(InfoRowHeight).padding(horizontal = TimelineSizes.HorizontalPadding),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun InfoLabel(@StringRes label: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(label),
        modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun InfoValue(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.tabular(),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
    )
}

@get:StringRes
private val CutAvailability.Unavailable.reason: Int
    get() = when (this) {
        CutAvailability.Loading -> R.string.video_cut_loading
        CutAvailability.VideoFailed -> R.string.video_cut_video_failed
        CutAvailability.FrameFailed -> R.string.video_cut_frame_failed
        is CutAvailability.Blocked -> blocker.reason
    }

@get:StringRes
private val CutAvailability.Unavailable.label: Int
    get() = when (this) {
        CutAvailability.Loading -> R.string.video_cut_label_loading
        CutAvailability.VideoFailed, CutAvailability.FrameFailed -> R.string.video_cut_label_failed
        is CutAvailability.Blocked -> blocker.label
    }

@get:StringRes
private val SplitBlocker.reason: Int
    get() = when (this) {
        SplitBlocker.TOO_MANY_CUTS -> R.string.video_editor_cut_too_many
        SplitBlocker.AT_CUT -> R.string.video_cut_at_cut
        SplitBlocker.AT_OUTER_END -> R.string.video_cut_at_outer_end
        SplitBlocker.IN_REMOVED -> R.string.video_cut_in_removed
        SplitBlocker.OUTSIDE_KEPT -> R.string.video_cut_outside
    }

@get:StringRes
private val SplitBlocker.label: Int
    get() = when (this) {
        SplitBlocker.TOO_MANY_CUTS -> R.string.video_cut_label_too_many
        SplitBlocker.AT_CUT -> R.string.video_cut_label_at_cut
        SplitBlocker.AT_OUTER_END -> R.string.video_cut_label_at_end
        SplitBlocker.IN_REMOVED -> R.string.video_cut_label_removed
        SplitBlocker.OUTSIDE_KEPT -> R.string.video_cut_label_outside
    }
