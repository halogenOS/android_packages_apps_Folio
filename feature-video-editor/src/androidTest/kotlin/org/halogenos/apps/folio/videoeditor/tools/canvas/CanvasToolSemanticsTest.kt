// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.canvas

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.geometry.CanvasPlacement
import org.halogenos.apps.folio.edit.tools.canvas.CanvasAspect
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.edit.tools.canvas.CanvasState
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.screen.EditorFixtures
import org.halogenos.apps.folio.videoeditor.screen.EditorRule
import org.halogenos.apps.folio.videoeditor.screen.radioChoice
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.tools.frame.FrameToolKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class CanvasToolSemanticsTest {
    private val compose: EditorRule = createAndroidComposeRule<ComponentActivity>()
    private val fixtures = EditorFixtures(compose)

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixtures).around(compose)

    @Test
    fun theCanvasChoicesAreRadioButtonsNextToAReset() {
        openCanvasPanel()
        val aspects = CanvasAspect.entries.map { aspect ->
            aspect.ratio?.let { fixtures.text(R.string.video_canvas_ratio, it.width, it.height) }
                ?: fixtures.text(R.string.video_canvas_original)
        }
        fixtures.scrollThroughChoices(aspects)
        compose.onNode(radioChoice(fixtures.text(R.string.video_canvas_ratio, 1, 1))).performClick()
        val options = listOf(R.string.video_canvas_fit, R.string.video_canvas_fill, R.string.video_canvas_blur)
        fixtures.scrollThroughChoices(options.map(fixtures::text))
        val reset = fixtures.text(R.string.video_canvas_reset)
        compose.onNode(hasScrollToNodeAction() and hasAnyDescendant(radioChoice(fixtures.text(options.first()))))
            .performScrollToNode(hasText(reset))
        compose.onNodeWithText(reset).assertExists()
    }

    @Test
    fun thePreviewMovesTheVideoOnlyOnAPlacedCanvas() {
        openCanvasPanel()
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_canvas_gestures)).assertDoesNotExist()
        compose.onNode(radioChoice(fixtures.text(R.string.video_canvas_ratio, 1, 1))).performClick()
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_canvas_gestures)).assertExists()
    }

    @Test
    fun theCropFrameStepsAsideWhileTheCanvasPanelIsOpen() {
        fixtures.openTab(FrameToolKey)
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_frame_crop_area)).assertExists()
        compose.onNodeWithText(fixtures.text(R.string.video_canvas)).performClick()
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_frame_crop_area)).assertDoesNotExist()
    }

    @Test
    fun aDragOnTheCanvasIsOneUndoStep() {
        val video = openCanvasPanel()
        compose.onNode(radioChoice(fixtures.text(R.string.video_canvas_ratio, 1, 1))).performClick()
        val square = video.canvas()
        val steps = video.historyState.value.undo.size
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_canvas_gestures)).performTouchInput {
            down(center)
            moveBy(Offset(0f, height / 4f))
            up()
        }
        compose.waitForIdle()
        assertNotEquals(CanvasPlacement.CENTERED, video.canvas().placement)
        assertEquals(steps + 1, video.historyState.value.undo.size)
        compose.runOnUiThread { video.undo() }
        assertEquals(square, video.canvas())
    }

    private fun openCanvasPanel(): OpenedVideo = fixtures.openTab(FrameToolKey).also {
        compose.onNodeWithText(fixtures.text(R.string.video_canvas)).performClick()
    }

    private fun OpenedVideo.canvas(): CanvasState = document.value.modules.effective(CanvasModule, EditScope.Whole)
}
