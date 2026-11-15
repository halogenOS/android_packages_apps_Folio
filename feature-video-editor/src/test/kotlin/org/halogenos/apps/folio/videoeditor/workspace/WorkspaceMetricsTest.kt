// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.size
import androidx.compose.ui.unit.width
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

internal val NoPaneMinimums = PaneMinimums(media = 0.dp, side = 0.dp)

private val TestPanes = PaneMinimums(media = 280.dp, side = 208.dp)

private val FixedSlots = SlotHeights.Header + SlotHeights.Transport + SlotHeights.Ruler + SlotHeights.Strip

private val RulePanels =
    listOf(
        WorkspaceRule.NORMAL to SlotHeights.ControlZoneWithoutScrolling,
        WorkspaceRule.SQUEEZED to SlotHeights.FixedRowAndOneControlRowPanel,
        WorkspaceRule.COMPACT to SlotHeights.FixedRowPanel,
    )

private val PanelOfRule = RulePanels.toMap() + (WorkspaceRule.MINIMAL to SlotHeights.FixedRowPanel)

private val WindowHeights = (0..900).map { it.dp }

class WorkspaceMetricsTest {
    private fun metrics(window: DpSize, insets: WorkspaceInsets, tabBar: TabBar, panes: PaneMinimums) =
        WorkspaceMetrics.of(window, insets, tabBar, panes)

    private fun portrait(height: Dp, tabBar: TabBar) =
        WorkspaceMetrics.of(DpSize(height / 2, height), WorkspaceInsets(), tabBar, NoPaneMinimums)

    private fun landscape(width: Dp, height: Dp, tabBar: TabBar, panes: PaneMinimums = NoPaneMinimums) =
        WorkspaceMetrics.of(DpSize(width, height), WorkspaceInsets(), tabBar, panes)

    private fun heightFor(panel: Dp, tabBar: TabBar) =
        FixedSlots + tabBar.height + panel + SlotHeights.PreviewBeforeHidingTheRuler

    private fun WorkspaceMetrics.portraitRule() = (arrangement as WorkspaceArrangement.Portrait).rule

    private fun WorkspaceMetrics.sideWidth() = (arrangement as WorkspaceArrangement.Landscape).sideWidth

    private fun WorkspaceMetrics.assertFillsTheHeight() {
        val timeline = preview + SlotHeights.Transport + ruler + SlotHeights.Strip
        val side = SlotHeights.Header + panel + tabs
        when (arrangement) {
            is WorkspaceArrangement.Portrait -> assertEquals(content.height, timeline + side)
            is WorkspaceArrangement.Landscape -> {
                assertEquals(content.height, timeline)
                assertEquals(content.height, side)
            }
        }
    }

    @Test
    fun eachRuleBeginsWhereItLeavesThePreviewItsMinimum() {
        val lowerRules = RulePanels.drop(1).map { it.first } + WorkspaceRule.MINIMAL
        for (tabBar in TabBar.entries) {
            RulePanels.zip(lowerRules).forEach { (rulePanel, lowerRule) ->
                val (rule, panel) = rulePanel
                val at = portrait(heightFor(panel, tabBar), tabBar)
                assertEquals(WorkspaceArrangement.Portrait(rule), at.arrangement)
                assertEquals(panel, at.panel)
                assertEquals(SlotHeights.PreviewBeforeHidingTheRuler, at.preview)
                assertEquals(SlotHeights.Ruler, at.ruler)
                at.assertFillsTheHeight()

                val below = portrait(heightFor(panel, tabBar) - 1.dp, tabBar)
                assertEquals(WorkspaceArrangement.Portrait(lowerRule), below.arrangement)
            }
        }
    }

    @Test
    fun everyPortraitHeightIsFilledAndHasThePanelOfItsRule() {
        for (tabBar in TabBar.entries) {
            for (height in WindowHeights) {
                val message = "$tabBar $height"
                val metrics = portrait(height, tabBar)
                val rule = metrics.portraitRule()
                val fixedRowOnly = rule == WorkspaceRule.COMPACT || rule == WorkspaceRule.MINIMAL
                assertEquals(message, PanelOfRule.getValue(rule), metrics.panel)
                assertEquals(message, tabBar.height, metrics.tabs)
                assertEquals(message, fixedRowOnly, metrics.fixedRowOnly)
                if (metrics.preview > 0.dp) metrics.assertFillsTheHeight()
            }
        }
    }

    @Test
    fun onlyMinimalHidesTheRulerAndTheOtherRulesLeaveTheMinimumPreview() {
        for (tabBar in TabBar.entries) {
            for (height in WindowHeights) {
                val message = "$tabBar $height"
                val metrics = portrait(height, tabBar)
                if (metrics.portraitRule() == WorkspaceRule.MINIMAL) {
                    assertEquals(message, 0.dp, metrics.ruler)
                } else {
                    assertEquals(message, SlotHeights.Ruler, metrics.ruler)
                    assertTrue(message, metrics.preview >= SlotHeights.PreviewBeforeHidingTheRuler)
                }
            }
        }
    }

    @Test
    fun minimalGivesTheHeightOfTheHiddenRulerToThePreview() {
        val height = heightFor(SlotHeights.FixedRowPanel, TabBar.SHOWN) - SlotHeights.Ruler
        val metrics = portrait(height, TabBar.SHOWN)
        assertEquals(WorkspaceArrangement.Portrait(WorkspaceRule.MINIMAL), metrics.arrangement)
        assertEquals(0.dp, metrics.ruler)
        assertEquals(SlotHeights.PreviewBeforeHidingTheRuler, metrics.preview)
        metrics.assertFillsTheHeight()
    }

    @Test
    fun aTallerWindowNeverGetsAMoreCrowdedRuleOrASmallerPanel() {
        for (tabBar in TabBar.entries) {
            WindowHeights.map { portrait(it, tabBar) }.zipWithNext().forEach { (lower, higher) ->
                assertTrue(higher.portraitRule().crowding <= lower.portraitRule().crowding)
                assertTrue(higher.panel >= lower.panel)
                if (higher.arrangement == lower.arrangement) assertTrue(higher.preview >= lower.preview)
            }
        }
    }

    @Test
    fun aHiddenTabBarGivesItsHeightToTheRules() {
        for (height in WindowHeights) {
            val withoutTabs = portrait(height, TabBar.HIDDEN)
            val withTabs = portrait(height + TabBar.SHOWN.height, TabBar.SHOWN)
            assertEquals("$height", withTabs.arrangement, withoutTabs.arrangement)
            assertEquals("$height", withTabs.preview, withoutTabs.preview)
            assertEquals("$height", withTabs.panel, withoutTabs.panel)
            assertEquals("$height", withTabs.ruler, withoutTabs.ruler)
            assertEquals("$height", 0.dp, withoutTabs.tabs)
        }
    }

    @Test
    fun aWindowIsTooSmallOnlyBelowTheUsablePreviewAndHidesTheRulerFirst() {
        val flags = WindowHeights.map { portrait(it, TabBar.SHOWN).tooSmall }
        assertTrue(flags.first())
        assertFalse(flags.last())
        assertEquals(flags.sortedDescending(), flags)
        val firstUsable = WindowHeights[flags.indexOf(false)]
        val usable = portrait(firstUsable, TabBar.SHOWN)
        assertTrue(usable.preview >= SlotHeights.PreviewUsable)
        assertTrue(portrait(firstUsable - 1.dp, TabBar.SHOWN).preview < SlotHeights.PreviewUsable)
        assertEquals(0.dp, usable.ruler)
    }

    @Test
    fun aPreviewThatCannotFitIsEmptyAndTooSmall() {
        val metrics = portrait(SlotHeights.Header, TabBar.SHOWN)
        assertEquals(WorkspaceArrangement.Portrait(WorkspaceRule.MINIMAL), metrics.arrangement)
        assertEquals(0.dp, metrics.preview)
        assertTrue(metrics.tooSmall)
    }

    @Test
    fun aWideWindowIsLandscapeAndFillsTheHeightInBothPanes() {
        val insets = WorkspaceInsets(top = 24.dp, bottom = 16.dp)
        val height = heightFor(SlotHeights.ControlZoneWithoutScrolling, TabBar.SHOWN) + insets.top + insets.bottom
        val window = DpSize(height * 2, height)
        val withTabs = metrics(window, insets, TabBar.SHOWN, NoPaneMinimums)
        assertTrue(withTabs.arrangement is WorkspaceArrangement.Landscape)
        assertEquals(SlotHeights.Ruler, withTabs.ruler)
        withTabs.assertFillsTheHeight()

        val withoutTabs = metrics(window, insets, TabBar.HIDDEN, NoPaneMinimums)
        assertEquals(withTabs.preview, withoutTabs.preview)
        assertEquals(withTabs.panel + TabBar.SHOWN.height, withoutTabs.panel)
        withoutTabs.assertFillsTheHeight()
    }

    @Test
    fun aLowLandscapeHidesTheRuler() {
        var hidden = 0
        var shown = 0
        for (height in WindowHeights) {
            val message = "$height"
            val metrics = landscape(1000.dp, height, TabBar.HIDDEN)
            if (metrics.preview > 0.dp) metrics.assertFillsTheHeight()
            if (metrics.ruler == 0.dp) {
                hidden++
                assertTrue(message, metrics.preview < SlotHeights.PreviewBeforeHidingTheRuler + SlotHeights.Ruler)
            } else {
                shown++
                assertEquals(message, SlotHeights.Ruler, metrics.ruler)
                assertTrue(message, metrics.preview >= SlotHeights.PreviewBeforeHidingTheRuler)
            }
        }
        assertTrue(hidden > 0 && shown > 0)
        assertTrue(landscape(1000.dp, SlotHeights.Transport, TabBar.HIDDEN).tooSmall)
    }

    @Test
    fun theSidePaneTakesAtMostItsMaximumWidth() {
        val narrow = landscape(700.dp, 400.dp, TabBar.SHOWN).sideWidth()
        val wide = landscape(1000.dp, 400.dp, TabBar.SHOWN).sideWidth()
        val wider = landscape(1400.dp, 400.dp, TabBar.SHOWN).sideWidth()
        assertTrue(narrow < wide)
        assertEquals(wide, wider)
        assertTrue(narrow <= 700.dp / 2)
    }

    @Test
    fun theWindowInsideItsInsetsDecidesTheOrientation() {
        val window = DpSize(560.dp, 520.dp)
        val bare = metrics(window, WorkspaceInsets(), TabBar.HIDDEN, NoPaneMinimums)
        assertTrue(bare.arrangement is WorkspaceArrangement.Landscape)
        val sideInsets = WorkspaceInsets(left = 30.dp, right = 30.dp)
        val inset = metrics(window, sideInsets, TabBar.HIDDEN, NoPaneMinimums)
        assertEquals(DpSize(window.width - sideInsets.left - sideInsets.right, window.height), inset.content.size)
        assertTrue(inset.arrangement is WorkspaceArrangement.Portrait)
        assertTrue(landscape(480.dp, 480.dp, TabBar.HIDDEN).arrangement is WorkspaceArrangement.Portrait)
    }

    @Test
    fun aLandscapeWindowLeavesBothPanesTheirMinimums() {
        for (height in listOf(300.dp, 340.dp, 400.dp)) {
            for (width in (300..800 step 20).map { it.dp }) {
                val message = "$width x $height"
                val metrics = landscape(width, height, TabBar.HIDDEN, TestPanes)
                if (metrics.preview > 0.dp) metrics.assertFillsTheHeight()
                val arrangement = metrics.arrangement
                if (arrangement is WorkspaceArrangement.Landscape) {
                    assertTrue(message, metrics.content.width > metrics.content.height)
                    assertTrue(message, arrangement.sideWidth >= TestPanes.side)
                    assertTrue(message, metrics.content.width - arrangement.sideWidth >= TestPanes.media)
                }
            }
        }
    }

    @Test
    fun aWideWindowWithoutRoomForBothPanesStacksItsSlots() {
        assertTrue(landscape(700.dp, 400.dp, TabBar.HIDDEN).arrangement is WorkspaceArrangement.Landscape)
        val crowded = landscape(700.dp, 400.dp, TabBar.HIDDEN, PaneMinimums(media = 700.dp, side = 700.dp))
        assertTrue(crowded.arrangement is WorkspaceArrangement.Portrait)
        crowded.assertFillsTheHeight()
    }

    @Test
    fun eachPaneMinimumAloneKeepsAWideWindowInPortrait() {
        val width = 700.dp
        val side = landscape(width, 400.dp, TabBar.HIDDEN).sideWidth()
        val media = width - side
        val fits = landscape(width, 400.dp, TabBar.HIDDEN, PaneMinimums(media = media, side = side))
        assertEquals(WorkspaceArrangement.Landscape(sideWidth = side), fits.arrangement)
        val wideMedia = landscape(width, 400.dp, TabBar.HIDDEN, PaneMinimums(media = media + 1.dp, side = 0.dp))
        assertTrue(wideMedia.arrangement is WorkspaceArrangement.Portrait)
        val wideSide = landscape(width, 400.dp, TabBar.HIDDEN, PaneMinimums(media = 0.dp, side = side + 1.dp))
        assertTrue(wideSide.arrangement is WorkspaceArrangement.Portrait)
    }

    @Test
    fun theContentIsTheWindowWithoutItsInsets() {
        val insets = WorkspaceInsets(left = 10.dp, top = 24.dp, right = 20.dp, bottom = 17.dp)
        val window = DpSize(411.dp, 731.dp)
        val metrics = metrics(window, insets, TabBar.SHOWN, NoPaneMinimums)
        assertEquals(insets.left, metrics.content.left)
        assertEquals(insets.top, metrics.content.top)
        assertEquals(window.width - insets.right, metrics.content.right)
        assertEquals(window.height - insets.bottom, metrics.content.bottom)
    }

    @Test
    fun insetsLargerThanTheWindowLeaveNoContent() {
        val window = DpSize(100.dp, 100.dp)
        val insets = WorkspaceInsets(top = 80.dp, bottom = 80.dp)
        val metrics = metrics(window, insets, TabBar.SHOWN, NoPaneMinimums)
        assertEquals(DpSize(window.width, 0.dp), metrics.content.size)
        assertTrue(metrics.tooSmall)
    }

    @Test
    fun negativeInsetsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { WorkspaceInsets(top = (-1).dp) }
    }
}
