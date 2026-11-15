// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.tools.color.ColorModule
import org.halogenos.apps.folio.edit.tools.fade.FadeEnd
import org.halogenos.apps.folio.edit.tools.fade.FadeModule
import org.halogenos.apps.folio.edit.tools.filter.FilterModule
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoToolsTest {
    private val facts = twoSecondFacts()
    private val cut = CutEditingTool()

    @Test
    fun theTabBarAppearsOnlyWithTwoTabs() {
        assertFalse(VideoTools(listOf(FakeTool("first"))).showsTabBar)
        assertTrue(VideoTools(listOf(FakeTool("first"), FakeTool("second"))).showsTabBar)
        assertFalse(VideoTools(listOf(FakeTool("cut"), FakeTool("action", tabbed = false))).showsTabBar)
    }

    @Test
    fun theRegistryFollowsTheToolOrder() {
        val tools = VideoTools(
            listOf(FakeTool("color", listOf(ColorModule)), FakeTool("filter", listOf(FilterModule))),
        )
        assertEquals(listOf(ColorModule, FilterModule), tools.registry.modules)
    }

    @Test
    fun toolsShareNoIdAndNoTab() {
        assertThrows(IllegalArgumentException::class.java) { VideoTools(listOf(FakeTool("same"), FakeTool("same"))) }
        assertThrows(IllegalArgumentException::class.java) { VideoTools(listOf(FakeTool("hidden", tabbed = false))) }
    }

    @Test
    fun comparisonDropsTheModulesOfEveryComparedToolAndKeepsTheOthers() {
        val effect = FakeTool("effect", listOf(ColorModule), ToolContributions(compare = true))
        val fade = FakeTool("fade", listOf(FadeModule))
        val tools = VideoTools(listOf(effect, fade))
        val context = facts.contextOf(registry = tools.registry)
        assertEquals(listOf(ColorModule), tools.comparisonModules(runBlocking { tools.contributions(context).first() }))
    }

    @Test
    fun aTabShowsAnEditWhenItsToolHasOne() {
        val tools = VideoTools(listOf(cut, FakeTool("plain", listOf(FadeModule))))
        val document = facts.wholeDocument()
        val split = document.copy(cuts = document.cuts.split(splitAtOneSecond(document.cuts)))
        assertEquals(listOf(true, false), tools.tabsIn(facts.contextOf(split, tools.registry)).map { it.edited })
        assertEquals(listOf(false, false), tools.tabsIn(facts.contextOf(document, tools.registry)).map { it.edited })
    }

    @Test
    fun aTabShowsAnEditOfAToolThatAddsActionsToIt() {
        val adjust = FakeTool("adjust")
        val action = HostAction(R.string.video_editor_cut) {}
        val fade = FakeTool(
            "fade",
            listOf(FadeModule),
            ToolContributions(tabActions = mapOf(adjust.key to listOf(action))),
            tabbed = false,
        )
        val tools = VideoTools(listOf(adjust, fade))
        val plain = facts.wholeDocument()
        val fadeIn = FadeModule.default.with(FadeEnd.IN, MediaDuration.ofSeconds(1))
        val faded = plain.with(FadeModule, EditScope.Whole, fadeIn)
        assertEquals(listOf(false), tools.tabsIn(facts.contextOf(plain, tools.registry)).map { it.edited })
        assertEquals(listOf(true), tools.tabsIn(facts.contextOf(faded, tools.registry)).map { it.edited })
    }

    @Test
    fun aTabIsKeyedByItsToolAndFindsItBack() {
        val plain = FakeTool("plain")
        val tools = VideoTools(listOf(cut, plain))
        val keys = tools.tabsIn(facts.contextOf()).map { it.key }
        assertEquals(listOf(cut.key, plain.key), keys)
        assertEquals(listOf(cut, plain), keys.map(tools::tool))
    }

    @Test
    fun aTabIsLockedWhileASaveRestrictsItsTool() {
        val tools = VideoTools(listOf(cut, BusyTool("restricted", Availability.Restricted)))
        assertEquals(listOf(false, true), tools.tabsIn(facts.contextOf(saveBusy = true)).map { it.locked })
        assertEquals(listOf(false, false), tools.tabsIn(facts.contextOf()).map { it.locked })
    }

    @Test
    fun aTabIsLockedByTheRestrictedCaseAndNotByItsReason() {
        val other = BusyTool("other", Availability.Unavailable(PixelEffectBlocker.WithoutPreviewPasses))
        val tabs = VideoTools(listOf(other)).tabsIn(facts.contextOf(saveBusy = true))
        assertEquals(listOf(false), tabs.map { it.locked })
    }

    @Test
    fun theFirstTabIsChosenAndChoosingATabEndsComparing() {
        val plain = FakeTool("plain")
        val tools = VideoTools(listOf(cut, plain))
        val choice = ToolChoice(tools)
        assertEquals(cut, choice.active.value)
        choice.compare(holding = true)
        choice.select(plain.key)
        assertEquals(plain, choice.active.value)
        assertFalse(choice.comparing.value)
    }

    private fun splitAtOneSecond(cuts: VideoCuts) =
        cuts.splitAt(facts.frames, SourceTime.START + MediaDuration.ofSeconds(1)) as SplitResult.Splits

    private class BusyTool(name: String, private val whileSaving: Availability) : VideoTool {
        override val key = NamedKey(name)
        override val tab = TabDescriptor(R.string.video_editor_cut, AppIcon.EDIT)

        override fun availability(context: ToolContext): Availability =
            if (context.saveBusy) whileSaving else Availability.Available
    }

    private class FakeTool(
        name: String,
        override val modules: List<EditModule<*>> = emptyList(),
        private val contributions: ToolContributions = ToolContributions(),
        tabbed: Boolean = true,
    ) : VideoTool {
        override val key = NamedKey(name)
        override val tab = TabDescriptor(R.string.video_editor_cut, AppIcon.EDIT).takeIf { tabbed }

        override fun contributions(context: ToolContext): ToolContributions = contributions
    }

    private data class NamedKey(val name: String) : ToolKey

    private class CutEditingTool : VideoTool {
        override val key = NamedKey("cut")
        override val tab = TabDescriptor(R.string.video_editor_cut, AppIcon.EDIT)

        override fun edited(document: VideoDocument): Boolean = document.cuts.changed
    }

    private fun VideoTools.tabsIn(context: ToolContext) =
        toolTabs(context, runBlocking { contributions(context).first() })
}
