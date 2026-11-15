// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceSlotsTest {
    private fun metricsOf(window: DpSize, tabBar: TabBar, insets: WorkspaceInsets = WorkspaceInsets()) =
        WorkspaceMetrics.of(window, insets, tabBar, NoPaneMinimums)

    private fun Map<WorkspaceSlot, DpRect>.assertStacked(
        slots: List<WorkspaceSlot>,
        top: Dp,
        bottom: Dp,
        left: Dp,
        right: Dp,
    ) {
        assertEquals(slots, keys.filter { it in slots })
        var next = top
        slots.forEach { slot ->
            val bounds = getValue(slot)
            assertEquals("$slot", DpRect(left, next, right, bounds.bottom), bounds)
            next = bounds.bottom
        }
        assertEquals(bottom, next)
    }

    private fun Map<WorkspaceSlot, DpRect>.heightOf(slot: WorkspaceSlot) = getValue(slot).height

    @Test
    fun portraitStacksEverySlotInReadingOrder() {
        val metrics = metricsOf(DpSize(411.dp, 690.dp), TabBar.HIDDEN)
        val bounds = metrics.slotBounds()
        val slots =
            listOf(
                WorkspaceSlot.HEADER,
                WorkspaceSlot.PREVIEW,
                WorkspaceSlot.TRANSPORT,
                WorkspaceSlot.TIMELINE,
                WorkspaceSlot.PANEL,
            )
        assertEquals(slots, bounds.keys.toList())
        with(metrics.content) { bounds.assertStacked(slots, top, bottom, left, right) }
        assertEquals(SlotHeights.Header, bounds.heightOf(WorkspaceSlot.HEADER))
        assertEquals(metrics.preview, bounds.heightOf(WorkspaceSlot.PREVIEW))
        assertEquals(SlotHeights.Transport, bounds.heightOf(WorkspaceSlot.TRANSPORT))
        assertEquals(metrics.ruler + SlotHeights.Strip, bounds.heightOf(WorkspaceSlot.TIMELINE))
        assertEquals(metrics.panel, bounds.heightOf(WorkspaceSlot.PANEL))
    }

    @Test
    fun aShownTabBarIsTheLastSlotOfEachArrangement() {
        val portrait = metricsOf(DpSize(411.dp, 690.dp), TabBar.SHOWN)
        val portraitBounds = portrait.slotBounds()
        assertEquals(WorkspaceSlot.TABS, portraitBounds.keys.last())
        assertEquals(SlotHeights.Tabs, portraitBounds.heightOf(WorkspaceSlot.TABS))
        assertEquals(portrait.content.bottom, portraitBounds.getValue(WorkspaceSlot.TABS).bottom)

        val landscape = metricsOf(DpSize(700.dp, 400.dp), TabBar.SHOWN)
        val landscapeBounds = landscape.slotBounds()
        val sideWidth = (landscape.arrangement as WorkspaceArrangement.Landscape).sideWidth
        assertEquals(WorkspaceSlot.TABS, landscapeBounds.keys.last())
        assertEquals(SlotHeights.Tabs, landscapeBounds.heightOf(WorkspaceSlot.TABS))
        assertEquals(landscape.content.bottom, landscapeBounds.getValue(WorkspaceSlot.TABS).bottom)
        assertEquals(landscape.content.right - sideWidth, landscapeBounds.getValue(WorkspaceSlot.TABS).left)
    }

    @Test
    fun theSlotsSitInsideTheWindowInsets() {
        val insets = WorkspaceInsets(top = 24.dp, bottom = 17.dp)
        val window = DpSize(411.dp, 731.dp)
        val portrait = metricsOf(window, TabBar.HIDDEN, insets).slotBounds()
        assertEquals(insets.top, portrait.getValue(WorkspaceSlot.HEADER).top)
        assertEquals(window.height - insets.bottom, portrait.getValue(WorkspaceSlot.PANEL).bottom)

        val cutout = WorkspaceInsets(left = 40.dp)
        val landscapeWindow = DpSize(740.dp, 400.dp)
        val landscape = metricsOf(landscapeWindow, TabBar.HIDDEN, cutout).slotBounds()
        assertEquals(cutout.left, landscape.getValue(WorkspaceSlot.PREVIEW).left)
        assertEquals(landscapeWindow.width, landscape.getValue(WorkspaceSlot.HEADER).right)
    }

    @Test
    fun landscapeReadsTheMediaPaneBeforeTheSidePane() {
        val metrics = metricsOf(DpSize(700.dp, 400.dp), TabBar.HIDDEN)
        val sideWidth = (metrics.arrangement as WorkspaceArrangement.Landscape).sideWidth
        val split = metrics.content.right - sideWidth
        val bounds = metrics.slotBounds()
        val media = listOf(WorkspaceSlot.PREVIEW, WorkspaceSlot.TRANSPORT, WorkspaceSlot.TIMELINE)
        val side = listOf(WorkspaceSlot.HEADER, WorkspaceSlot.PANEL)
        assertEquals(media + side, bounds.keys.toList())
        with(metrics.content) {
            bounds.assertStacked(media, top, bottom, left, split)
            bounds.assertStacked(side, top, bottom, split, right)
        }
        assertEquals(SlotHeights.Header, bounds.heightOf(WorkspaceSlot.HEADER))
        assertEquals(metrics.panel, bounds.heightOf(WorkspaceSlot.PANEL))
        assertEquals(metrics.preview, bounds.heightOf(WorkspaceSlot.PREVIEW))
    }
}
