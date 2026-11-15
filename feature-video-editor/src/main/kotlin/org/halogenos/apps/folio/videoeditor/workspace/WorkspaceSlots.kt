// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntOffset

internal enum class WorkspaceSlot {
    HEADER,
    PREVIEW,
    TRANSPORT,
    TIMELINE,
    PANEL,
    TABS,
}

private val PortraitSlots = listOf(
    WorkspaceSlot.HEADER,
    WorkspaceSlot.PREVIEW,
    WorkspaceSlot.TRANSPORT,
    WorkspaceSlot.TIMELINE,
    WorkspaceSlot.PANEL,
)

private val MediaPaneSlots = listOf(WorkspaceSlot.PREVIEW, WorkspaceSlot.TRANSPORT, WorkspaceSlot.TIMELINE)

private val SidePaneSlots = listOf(WorkspaceSlot.HEADER, WorkspaceSlot.PANEL)

internal fun WorkspaceMetrics.slotBounds(): Map<WorkspaceSlot, DpRect> = when (arrangement) {
    is WorkspaceArrangement.Portrait -> stack(withTabs(PortraitSlots), left = content.left, right = content.right)
    is WorkspaceArrangement.Landscape -> {
        val split = content.right - arrangement.sideWidth
        stack(MediaPaneSlots, left = content.left, right = split) +
            stack(withTabs(SidePaneSlots), left = split, right = content.right)
    }
}

private fun WorkspaceMetrics.withTabs(slots: List<WorkspaceSlot>): List<WorkspaceSlot> = when (tabBar) {
    TabBar.SHOWN -> slots + WorkspaceSlot.TABS
    TabBar.HIDDEN -> slots
}

private fun WorkspaceMetrics.stack(slots: List<WorkspaceSlot>, left: Dp, right: Dp): Map<WorkspaceSlot, DpRect> {
    var top = content.top
    return slots.associateWith { slot -> DpRect(left, top, right, top + height(slot)).also { top = it.bottom } }
}

private fun WorkspaceMetrics.height(slot: WorkspaceSlot): Dp = when (slot) {
    WorkspaceSlot.HEADER -> SlotHeights.Header
    WorkspaceSlot.PREVIEW -> preview
    WorkspaceSlot.TRANSPORT -> SlotHeights.Transport
    WorkspaceSlot.TIMELINE -> ruler + SlotHeights.Strip + lanes
    WorkspaceSlot.PANEL -> panel
    WorkspaceSlot.TABS -> tabs
}

@Composable
internal fun WorkspaceLayout(
    metrics: WorkspaceMetrics,
    modifier: Modifier,
    content: @Composable (WorkspaceSlot) -> Unit,
) {
    val bounds = remember(metrics) { metrics.slotBounds() }
    val readingOrder = remember(bounds) { bounds.keys.toList() }
    Layout(
        content = {
            WorkspaceSlot.entries.filter { it in bounds }.forEach { slot ->
                key(slot) {
                    Box(
                        Modifier.layoutId(slot).semantics {
                            isTraversalGroup = true
                            traversalIndex = readingOrder.indexOf(slot).toFloat()
                        },
                        propagateMinConstraints = true,
                    ) {
                        content(slot)
                    }
                }
            }
        },
        modifier = modifier.semantics { isTraversalGroup = true },
    ) { measurables, constraints ->
        val placed = bounds.map { (slot, rect) ->
            val topLeft = IntOffset(rect.left.roundToPx(), rect.top.roundToPx())
            val size = Constraints.fixed(rect.right.roundToPx() - topLeft.x, rect.bottom.roundToPx() - topLeft.y)
            measurables.first { it.layoutId == slot }.measure(size) to topLeft
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placed.forEach { (placeable, topLeft) -> placeable.place(topLeft) }
        }
    }
}
