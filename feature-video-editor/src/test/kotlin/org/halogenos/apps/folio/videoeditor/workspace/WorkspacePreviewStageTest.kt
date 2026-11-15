// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.ui.Modifier
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.TabDescriptor
import org.halogenos.apps.folio.videoeditor.tools.TemporaryPanel
import org.halogenos.apps.folio.videoeditor.tools.ToolChoice
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.VideoTools
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class WorkspacePreviewStageTest {
    private fun Modifier.gesturesOfOneTool(): Modifier = then(object : Modifier.Element {})

    private val gestures = Modifier.gesturesOfOneTool()

    @Test
    fun theTemporaryPanelThenTheLatestTabClaimOwnsTheGestures() {
        val arbiter = PreviewGestureArbiter()
        assertNull(arbiter.active.value)
        val firstTab = Modifier.gesturesOfOneTool()
        val secondTab = Modifier.gesturesOfOneTool()
        val first = arbiter.claim(PreviewGestureTier.ACTIVE_TAB, firstTab)
        val temporary = arbiter.claim(PreviewGestureTier.TEMPORARY_PANEL, gestures)
        val second = arbiter.claim(PreviewGestureTier.ACTIVE_TAB, secondTab)
        assertSame(gestures, arbiter.active.value)

        temporary.close()
        assertSame(secondTab, arbiter.active.value)
        second.close()
        assertSame(firstTab, arbiter.active.value)
        first.close()
        assertNull(arbiter.active.value)
    }

    @Test
    fun closingAClaimTwiceKeepsTheClaimAfterIt() {
        val arbiter = PreviewGestureArbiter()
        val first = arbiter.claim(PreviewGestureTier.ACTIVE_TAB, gestures)
        first.close()
        val later = Modifier.gesturesOfOneTool()
        arbiter.claim(PreviewGestureTier.ACTIVE_TAB, later)

        first.close()

        assertSame(later, arbiter.active.value)
    }

    @Test
    fun aClaimInsideTheTemporaryPanelWinsOverTheTab() {
        val stage = WorkspacePreviewStage(ToolChoice(VideoTools(listOf(CutTabTool))))
        val panelGestures = Modifier.gesturesOfOneTool()
        stage.claimPreviewGestures(gestures)
        stage.insideTemporaryPanel.claimPreviewGestures(panelGestures).use {
            assertSame(panelGestures, stage.claimedGestures.value)
        }
        assertSame(gestures, stage.claimedGestures.value)
    }

    @Test
    fun theStageInsideTheTemporaryPanelClosesTheSamePanel() {
        val stage = WorkspacePreviewStage(ToolChoice(VideoTools(listOf(CutTabTool))))
        val panel = TemporaryPanel(choices = {}, controls = {})
        stage.openTemporaryPanel(panel)
        assertSame(panel, stage.temporaryPanel.value)

        stage.insideTemporaryPanel.closeTemporaryPanel()

        assertNull(stage.temporaryPanel.value)
    }

    private object CutTabKey : ToolKey

    private object CutTabTool : VideoTool {
        override val key = CutTabKey
        override val tab = TabDescriptor(R.string.video_editor_cut, AppIcon.EDIT)
    }
}
