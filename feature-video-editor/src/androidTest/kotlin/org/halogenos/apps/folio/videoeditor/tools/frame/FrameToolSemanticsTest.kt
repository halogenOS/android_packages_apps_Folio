// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.frame

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.geometry.CropAdjustment
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.tools.frame.FrameModule
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.geometry.label
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.screen.EditorFixtures
import org.halogenos.apps.folio.videoeditor.screen.EditorRule
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.tools.frame.FrameToolKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class FrameToolSemanticsTest {
    private val compose: EditorRule = createAndroidComposeRule<ComponentActivity>()
    private val fixtures = EditorFixtures(compose)

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixtures).around(compose)

    @Test
    fun theCropAdjustmentsAreRadioButtonsNextToRotateAndFlip() {
        fixtures.openTab(FrameToolKey)
        fixtures.scrollThroughChoices(CropAdjustment.entries.map { fixtures.text(it.label) })
        listOf(R.string.video_frame_rotate, R.string.video_frame_flip_horizontal, R.string.video_frame_flip_vertical)
            .forEach { compose.onNodeWithContentDescription(fixtures.text(it)).assertExists() }
    }

    @Test
    fun theAspectPanelOffersEveryAspectAndKeepsTheCropFrame() {
        fixtures.openTab(FrameToolKey)
        compose.onNodeWithText(fixtures.text(CropAspect.FREEFORM.label)).performClick()
        fixtures.scrollThroughChoices(CropAspect.entries.map { fixtures.text(it.label) })
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_frame_crop_area)).assertExists()
    }

    @Test
    fun aCropDragIsOneUndoStep() {
        val video = fixtures.openTab(FrameToolKey)
        val steps = video.historyState.value.undo.size
        dragCropCorner { up() }
        assertNotEquals(CropRegion.FULL, video.frame().crop)
        assertEquals(steps + 1, video.historyState.value.undo.size)
    }

    @Test
    fun aCancelledCropDragLeavesTheCropAsItWas() {
        val video = fixtures.openTab(FrameToolKey)
        val steps = video.historyState.value.undo.size
        dragCropCorner { cancel() }
        assertEquals(CropRegion.FULL, video.frame().crop)
        assertEquals(steps, video.historyState.value.undo.size)
        assertNull(video.historyState.value.gestureStart)
    }

    private fun dragCropCorner(end: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_frame_crop_area)).performTouchInput {
            down(topLeft)
            moveBy(Offset(width / 4f, height / 4f))
            end()
        }
        compose.waitForIdle()
    }

    private fun OpenedVideo.frame(): GeometryState = document.value.modules.effective(FrameModule, EditScope.Whole)
}
