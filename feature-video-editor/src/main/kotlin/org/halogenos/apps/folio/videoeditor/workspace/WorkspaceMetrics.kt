// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.width
import org.halogenos.apps.folio.videoeditor.timeline.TimelineSizes

internal object SlotHeights {
    val Header = 48.dp
    val Transport = 48.dp
    val Ruler = 16.dp
    val Strip = 48.dp
    val Lane = TimelineSizes.LaneHeight + TimelineSizes.Unit
    val Tabs = 60.dp
    val ControlZoneWithoutScrolling = 176.dp
    val FixedRowPanel = 64.dp
    val FixedRowAndOneControlRowPanel = 112.dp
    val PreviewBeforeHidingTheRuler = 160.dp
    val PreviewUsable = 96.dp
}

private val SidePaneMaximum = 360.dp
private const val SIDE_PANE_PERCENT = 45

internal data class WorkspaceInsets(
    val left: Dp = 0.dp,
    val top: Dp = 0.dp,
    val right: Dp = 0.dp,
    val bottom: Dp = 0.dp,
) {
    init {
        require(left >= 0.dp && top >= 0.dp && right >= 0.dp && bottom >= 0.dp) { "Window insets are never negative" }
    }
}

internal data class PaneMinimums(val media: Dp, val side: Dp)

internal enum class WorkspaceRule(val crowding: Int, val panel: Dp) {
    NORMAL(crowding = 0, SlotHeights.ControlZoneWithoutScrolling),
    SQUEEZED(crowding = 1, SlotHeights.FixedRowAndOneControlRowPanel),
    COMPACT(crowding = 2, SlotHeights.FixedRowPanel),
    MINIMAL(crowding = 3, SlotHeights.FixedRowPanel),
}

internal enum class TabBar(val height: Dp) {
    SHOWN(SlotHeights.Tabs),
    HIDDEN(0.dp),
}

internal sealed interface WorkspaceArrangement {
    data class Portrait(val rule: WorkspaceRule) : WorkspaceArrangement

    data class Landscape(val sideWidth: Dp) : WorkspaceArrangement
}

internal data class WorkspaceMetrics(
    val arrangement: WorkspaceArrangement,
    val content: DpRect,
    val preview: Dp,
    val ruler: Dp,
    val lanes: Dp,
    val panel: Dp,
    val tabBar: TabBar,
) {
    val tabs: Dp get() = tabBar.height

    val tooSmall: Boolean get() = preview < SlotHeights.PreviewUsable

    val fixedRowOnly: Boolean get() = panel < SlotHeights.FixedRowAndOneControlRowPanel

    companion object {
        fun of(
            window: DpSize,
            insets: WorkspaceInsets,
            tabBar: TabBar,
            panes: PaneMinimums,
            laneCount: Int = 0,
        ): WorkspaceMetrics {
            val content = DpRect(
                left = insets.left,
                top = insets.top,
                right = max(insets.left, window.width - insets.right),
                bottom = max(insets.top, window.height - insets.bottom),
            )
            val side = min(SidePaneMaximum, content.width * SIDE_PANE_PERCENT / 100)
            val landscape = content.width > content.height && side >= panes.side && content.width - side >= panes.media
            val lanes = SlotHeights.Lane * laneCount
            return if (landscape) landscape(content, side, tabBar, lanes) else portrait(content, tabBar, lanes)
        }
    }
}

private fun portrait(content: DpRect, tabBar: TabBar, lanes: Dp): WorkspaceMetrics = with(SlotHeights) {
    val remaining = content.height - Header - Transport - Ruler - Strip - lanes - tabBar.height
    val rule = WorkspaceRule.entries.sortedBy { it.crowding }
        .firstOrNull { remaining - it.panel >= PreviewBeforeHidingTheRuler } ?: WorkspaceRule.MINIMAL
    fitTimelineRows(
        WorkspaceArrangement.Portrait(rule),
        content,
        preview = remaining - rule.panel,
        lanes = lanes,
        panel = rule.panel,
        tabBar = tabBar,
    )
}

private fun landscape(content: DpRect, sideWidth: Dp, tabBar: TabBar, lanes: Dp) = with(SlotHeights) {
    fitTimelineRows(
        WorkspaceArrangement.Landscape(sideWidth),
        content,
        preview = content.height - Transport - Ruler - Strip - lanes,
        lanes = lanes,
        panel = (content.height - Header - tabBar.height).coerceAtLeast(0.dp),
        tabBar = tabBar,
    )
}

private fun fitTimelineRows(
    arrangement: WorkspaceArrangement,
    content: DpRect,
    preview: Dp,
    lanes: Dp,
    panel: Dp,
    tabBar: TabBar,
): WorkspaceMetrics = with(SlotHeights) {
    val ruler = if (preview < PreviewBeforeHidingTheRuler) 0.dp else Ruler
    WorkspaceMetrics(
        arrangement = arrangement,
        content = content,
        preview = (preview + Ruler - ruler).coerceAtLeast(0.dp),
        ruler = ruler,
        lanes = lanes,
        panel = panel,
        tabBar = tabBar,
    )
}
