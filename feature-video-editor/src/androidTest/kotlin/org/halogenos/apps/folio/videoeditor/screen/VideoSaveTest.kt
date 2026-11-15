// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.session.TrimOutcome
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class VideoSaveTest {
    private val compose: EditorRule = createAndroidComposeRule<ComponentActivity>()
    private val fixtures = EditorFixtures(compose)

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixtures).around(compose)

    @Test
    fun saveCopyOpensTheSaveSheetAndBackClosesIt() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        compose.onNodeWithText(fixtures.text(R.string.video_editor_save_copy)).performClick()
        session.awaitState(EditorState.SaveSheet(EditorView.EDIT))
        compose.onNodeWithText(fixtures.text(R.string.video_save_sheet_title)).assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        session.awaitState(EditorState.Editing(EditorView.EDIT))
    }

    @Test
    fun aTrimmedCopyIsSavedShorterThanTheOriginal() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        val video = session.openedVideo()
        val half = SourceTime.START + video.facts.duration / 2L
        compose.runOnUiThread {
            assertEquals(TrimOutcome.Trimmed, video.trim(SourceTime.START, half))
            session.openSaveSheet()
            session.exports.startOfferedSave()
        }
        session.reached<EditorState.Saved>()
        compose.onNodeWithText(fixtures.text(R.string.video_saved_done)).performClick()
        val saved = checkNotNull(fixtures.finishedWith())
        assertTrue(fixtures.durationOf(saved) < video.facts.duration)
    }
}
