// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.DpRect
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorShapes

private data class WorkspaceLayers(val transportAndTimeline: DpRect, val dock: DpRect)

private fun WorkspaceMetrics.layers(): WorkspaceLayers {
    val bounds = slotBounds()
    val transport = bounds.getValue(WorkspaceSlot.TRANSPORT)
    val timeline = bounds.getValue(WorkspaceSlot.TIMELINE)
    return WorkspaceLayers(
        transportAndTimeline = DpRect(transport.left, transport.top, transport.right, timeline.bottom),
        dock = bounds.getValue(WorkspaceSlot.PANEL),
    )
}

@Composable
internal fun Modifier.workspaceBackdrop(metrics: WorkspaceMetrics): Modifier {
    val stage = EditorColors.stage
    val surface = EditorColors.surface
    val dock = EditorColors.dock
    val layers = remember(metrics) { metrics.layers() }
    return drawBehind {
        drawRect(stage)
        drawRect(surface, windowArea(layers.transportAndTimeline, metrics.content, toWindowBottom = false))
        drawDock(dock, windowArea(layers.dock, metrics.content, toWindowBottom = true))
    }
}

private fun DrawScope.windowArea(slots: DpRect, content: DpRect, toWindowBottom: Boolean): Rect = Rect(
    left = if (slots.left <= content.left) 0f else slots.left.toPx(),
    top = slots.top.toPx(),
    right = if (slots.right >= content.right) size.width else slots.right.toPx(),
    bottom = if (toWindowBottom) size.height else slots.bottom.toPx(),
)

private fun DrawScope.drawDock(color: Color, area: Rect) {
    val radius = EditorShapes.ContainerRadius.toPx()
    clipRect {
        drawRoundRect(color, area.topLeft, Size(area.width, area.height + radius), CornerRadius(radius))
    }
}

private fun DrawScope.drawRect(color: Color, area: Rect) = drawRect(color, area.topLeft, area.size)
