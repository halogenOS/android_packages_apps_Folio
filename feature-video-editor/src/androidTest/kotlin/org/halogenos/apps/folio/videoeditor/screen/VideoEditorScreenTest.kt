// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.TrimOutcome
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class VideoEditorScreenTest {
    private val compose: EditorRule = createAndroidComposeRule<ComponentActivity>()
    private val fixtures = EditorFixtures(compose)

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixtures).around(compose)

    @Test
    fun aVideoOpensForEditingAtItsStart() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        assertEquals(SourceTime.START, session.openedVideo().playhead.source.value)
        compose.onNodeWithText(fixtures.text(R.string.video_editor_save_copy)).assertIsEnabled()
    }

    @Test
    fun closingAnUneditedVideoFinishesWithoutACopy() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        compose.onNodeWithContentDescription(fixtures.text(UiR.string.close)).performClick()
        assertNull(fixtures.finishedWith())
    }

    @Test
    fun closingAfterATrimAsksBeforeTheEditsAreDiscarded() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        val video = session.openedVideo()
        trimToFirstHalf(video)
        compose.onNodeWithContentDescription(fixtures.text(UiR.string.close)).performClick()
        compose.onNodeWithText(fixtures.text(R.string.video_editor_keep_editing)).performClick()
        assertTrue(video.document.value.changed)
        compose.onNodeWithContentDescription(fixtures.text(UiR.string.close)).performClick()
        compose.onNodeWithText(fixtures.text(R.string.video_editor_discard_title)).assertIsDisplayed()
        compose.onNodeWithText(fixtures.text(R.string.video_editor_discard)).performClick()
        assertNull(fixtures.finishedWith())
    }

    @Test
    fun theReviewGoesBackToEditingWithTheEditsKept() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        val video = session.openedVideo()
        trimToFirstHalf(video)
        compose.runOnUiThread { video.startReview() }
        session.awaitState(EditorState.Editing(EditorView.REVIEW))
        compose.onNodeWithText(fixtures.text(R.string.video_result_back_to_editing)).performClick()
        session.awaitState(EditorState.Editing(EditorView.EDIT))
        assertTrue(video.document.value.changed)
    }

    private fun trimToFirstHalf(video: OpenedVideo) {
        val half = SourceTime.START + video.facts.duration / 2L
        assertEquals(TrimOutcome.Trimmed, compose.runOnUiThread { video.trim(SourceTime.START, half) })
    }
}
