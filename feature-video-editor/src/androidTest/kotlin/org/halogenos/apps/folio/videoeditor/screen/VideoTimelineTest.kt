// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

private const val HALFWAY = 0.5f

class VideoTimelineTest {
    private val compose: EditorRule = createAndroidComposeRule<ComponentActivity>()
    private val fixtures = EditorFixtures(compose)

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixtures).around(compose)

    @Test
    fun movingThePlayheadShowsALaterFrame() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        shownFrame(session) { it == SourceTime.START }
        scrubHalfway()
        val shown = shownFrame(session) { it > SourceTime.START }
        assertTrue(shown < session.openedVideo().facts.end)
    }

    @Test
    fun cutHereSplitsTheVideoAtTheShownFrame() {
        val session = fixtures.open(fixtures.video())
        session.reached<EditorState.Editing>()
        shownFrame(session) { it == SourceTime.START }
        scrubHalfway()
        val shown = shownFrame(session) { it > SourceTime.START }
        compose.onNodeWithText(fixtures.text(R.string.video_cut_here)).performClick()
        val cuts = runBlocking { session.openedVideo().document.first { it.cuts.splits.isNotEmpty() }.cuts }
        assertEquals(listOf(shown), cuts.splits)
    }

    private fun scrubHalfway() {
        compose.onNodeWithContentDescription(fixtures.text(R.string.video_timeline_playhead))
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(HALFWAY)) }
    }

    private fun shownFrame(session: VideoEditorSession, accepted: (SourceTime) -> Boolean): SourceTime = runBlocking {
        val transport = session.playbacks.clocks.filterNotNull().first().source
        checkNotNull(transport.state.first { !it.settling && it.acknowledged?.let(accepted) == true }.acknowledged)
    }
}
