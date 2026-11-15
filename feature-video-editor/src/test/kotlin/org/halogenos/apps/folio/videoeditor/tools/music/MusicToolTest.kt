// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.ModuleStates
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.edit.tools.music.MusicModule
import org.halogenos.apps.folio.edit.tools.music.MusicState
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.tools.audio.AudioToolKey
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicToolTest {
    private val facts = twoSecondFacts()
    private val reference =
        InputRef(ContentUri("content://audio/1"), size = 10, modified = null, name = "Tone", digest = null)
    private val document = VideoDocument(
        VideoCuts(facts.duration),
        ModuleStates.EMPTY.with(
            MusicModule,
            EditScope.Whole,
            MusicState(AddedAudio(reference, length = facts.duration, trimEnd = facts.duration)),
        ),
    )

    @Test
    fun anAddedAudioFileBlocksSavingUntilTheInputControllerValidatesIt() {
        val controller = Controller()
        val tool = MusicTool(controller, MutableStateFlow(AudioAnalysisState.Loading), shownIn = AudioToolKey)
        val context = facts.contextOf(document, ModuleRegistry(listOf(MusicModule)))

        val validated = AddedInputStatus.Ready(sessionOnly = false, AudioAnalysisState.Loading)
        val blockers = runBlocking {
            tool.contributionFlow(context).map { it.saveBlockers.isEmpty() }.take(2).onEach { ready ->
                if (!ready) controller.statuses.value = mapOf(reference.uri to validated)
            }.toList()
        }
        assertEquals(listOf(false, true), blockers)
    }

    private class Controller : MusicInputController {
        override val statuses = MutableStateFlow<Map<ContentUri, AddedInputStatus>>(emptyMap())

        override fun observeInputs(scope: CoroutineScope, inputs: Flow<List<InputRef>>) = Unit

        override fun releaseInputsExcept(uris: Set<ContentUri>) = Unit

        override suspend fun accept(uri: Uri, replacesOriginal: Boolean): InputAcceptance =
            InputAcceptance.Refused(AddedAudioIssue.UNAVAILABLE)
    }
}
