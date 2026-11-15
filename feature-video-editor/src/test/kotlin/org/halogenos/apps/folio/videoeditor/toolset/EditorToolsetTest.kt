// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.toolset

import android.net.Uri
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.tools.canvas.CanvasAspect
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.edit.tools.canvas.CanvasState
import org.halogenos.apps.folio.edit.tools.fade.FadeEnd
import org.halogenos.apps.folio.edit.tools.fade.FadeModule
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.media.audio.analysis.AnalysisCache
import org.halogenos.apps.folio.media.audio.analysis.AnalysisFile
import org.halogenos.apps.folio.media.audio.analysis.AnalysisFiles
import org.halogenos.apps.folio.media.audio.analysis.WaveformAnalysis
import org.halogenos.apps.folio.store.drafts.ClipboardState
import org.halogenos.apps.folio.videoeditor.session.ToolServices
import org.halogenos.apps.folio.videoeditor.session.WorkspaceDialogs
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.halogenos.apps.folio.videoeditor.tools.AdjustmentSharing
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.audio.OriginalAudioWaveform
import org.halogenos.apps.folio.videoeditor.tools.color.ColorToolKey
import org.halogenos.apps.folio.videoeditor.tools.frame.FrameToolKey
import org.halogenos.apps.folio.videoeditor.tools.music.AddedAudioIssue
import org.halogenos.apps.folio.videoeditor.tools.music.AddedInputStatus
import org.halogenos.apps.folio.videoeditor.tools.music.InputAcceptance
import org.halogenos.apps.folio.videoeditor.tools.music.MusicInputController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorToolsetTest {
    private val facts = twoSecondFacts()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val tools = editorToolset(
        ToolServices(EmptyClipboard, MutableStateFlow(null), MutableStateFlow(null), WorkspaceDialogs(), scope),
        OriginalAudioWaveform(WaveformAnalysis(AnalysisCache(NoAnalysisFiles, { 0L }, Clock.systemUTC()))) {},
        NoMusicInputs,
    )

    @After
    fun cancel() = scope.cancel()

    @Test
    fun theFrameTabShowsAnEditOfItsCanvas() {
        val canvas = facts.wholeDocument().with(CanvasModule, EditScope.Whole, CanvasState(CanvasAspect.SQUARE))
        assertEquals(setOf<ToolKey>(FrameToolKey), editedTabs(canvas))
    }

    @Test
    fun theAdjustTabShowsAnEditOfTheFadeItOffers() {
        val fade = FadeModule.default.with(FadeEnd.IN, MediaDuration.ofSeconds(1))
        assertEquals(emptySet<ToolKey>(), editedTabs(facts.wholeDocument()))
        val faded = facts.wholeDocument().with(FadeModule, EditScope.Whole, fade)
        assertEquals(setOf<ToolKey>(ColorToolKey), editedTabs(faded))
    }

    private fun editedTabs(document: VideoDocument): Set<ToolKey> {
        val context = facts.contextOf(document, tools.registry)
        val contributions = runBlocking { tools.contributions(context).first() }
        return tools.toolTabs(context, contributions).filter { it.edited }.mapTo(HashSet()) { it.key }
    }

    private object EmptyClipboard : AdjustmentSharing {
        override val clipboard: StateFlow<ClipboardState> = MutableStateFlow(ClipboardState.Empty)

        override suspend fun copy(host: ToolHost) = Unit

        override suspend fun paste(host: ToolHost) = Unit
    }

    private object NoMusicInputs : MusicInputController {
        override val statuses: StateFlow<Map<ContentUri, AddedInputStatus>> = MutableStateFlow(emptyMap())

        override fun observeInputs(scope: CoroutineScope, inputs: Flow<List<InputRef>>) = Unit

        override fun releaseInputsExcept(uris: Set<ContentUri>) = Unit

        override suspend fun accept(uri: Uri, replacesOriginal: Boolean): InputAcceptance =
            InputAcceptance.Refused(AddedAudioIssue.UNAVAILABLE)
    }

    private object NoAnalysisFiles : AnalysisFiles {
        override fun list(): List<AnalysisFile> = emptyList()

        override fun read(name: String): ByteArray? = null

        override fun write(name: String, bytes: ByteArray) = Unit

        override fun touch(name: String, at: Instant) = Unit

        override fun delete(name: String) = Unit
    }
}
