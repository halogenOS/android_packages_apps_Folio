// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolSelectionTest {
    private val context = twoSecondFacts().contextOf()
    private val blocker = Availability.Unavailable(PixelEffectBlocker.WithoutPreviewPasses)
    private val save = HostAction(R.string.video_editor_save_frame) {}
    private val lane: LaneProvider = { _, _ -> }
    private val choice = TrackChoice(R.string.video_music_add, pinnedRow = {}, panel = {})

    private object ShownKey : ToolKey

    private object OtherKey : ToolKey

    private val shown = Tool(ShownKey, ToolContributions(saveActions = listOf(save)))

    private fun selectionWith(other: ToolContributions) =
        ToolSelection(shown, context, mapOf(ShownKey to shown.contributions(context), OtherKey to other))

    @Test
    fun aSaveActionIsHeldByTheSaveBlockerOfAnotherTool() {
        val held = selectionWith(ToolContributions(saveBlockers = listOf(blocker))).moreItems.single()

        assertEquals(blocker, held.availability)
        assertEquals(Availability.Available, selectionWith(ToolContributions()).moreItems.single().availability)
    }

    @Test
    fun anotherToolAddsLanesAndTrackChoicesOnlyToTheTabItNames() {
        val selection = selectionWith(
            ToolContributions(
                lanes = mapOf(ShownKey to lane),
                trackChoices = mapOf(ShownKey to listOf(choice), OtherKey to listOf(choice)),
            ),
        )

        assertEquals(listOf(lane), selection.lanes)
        assertEquals(listOf(choice), selection.trackChoices(ShownKey))
    }

    private class Tool(override val key: ToolKey, private val contributed: ToolContributions) : VideoTool {
        override val tab = TabDescriptor(R.string.video_editor_cut, AppIcon.EDIT)

        override fun contributions(context: ToolContext) = contributed
    }
}
