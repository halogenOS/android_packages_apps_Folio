// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.engine.export.registry.exportSource
import org.halogenos.apps.folio.engine.preview.TransportCapabilities
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboard
import org.halogenos.apps.folio.store.drafts.StoredRead
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.state.EditorStateHolder
import org.halogenos.apps.folio.videoeditor.state.RunningExport
import org.halogenos.apps.folio.videoeditor.state.openFailure
import org.halogenos.apps.folio.videoeditor.state.runningExport
import org.halogenos.apps.folio.videoeditor.state.toSaveSheet
import org.halogenos.apps.folio.videoeditor.state.withoutSaveSheet
import org.halogenos.apps.folio.videoeditor.tools.ToolChoice
import org.halogenos.apps.folio.videoeditor.tools.VideoTools
import org.halogenos.apps.folio.videoeditor.transport.VideoEditorPlaybackScope

internal enum class BackOutcome {
    HANDLED,
    ASK_DISCARD,
    CLOSE,
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class VideoEditorSession(
    val content: ContentUri,
    private val services: VideoEditorServices,
    toolsOf: (ToolServices) -> VideoTools,
) : ViewModel() {
    private val screen = EditorStateHolder()
    private val mutableOpened = MutableStateFlow<OpenedVideo?>(null)
    private val mutableClosed = MutableStateFlow(false)
    private val completion = Mutex()
    private val clipboard = AdjustmentClipboard(services.clipboard, StoredRead.Missing)
    private val exportSource = content.exportSource

    val state: StateFlow<EditorState> get() = screen.state
    val opened: StateFlow<OpenedVideo?> = mutableOpened.asStateFlow()
    val closed: StateFlow<Boolean> = mutableClosed.asStateFlow()
    val playbacks = VideoEditorPlaybackScope(services.previews)
    val dialogs = WorkspaceDialogs()
    private val tools = toolsOf(
        ToolServices(SessionAdjustmentSharing(clipboard), opened, playbacks.clocks, dialogs, viewModelScope),
    )
    val choice = ToolChoice(tools)
    val runningExport: StateFlow<RunningExport?> = services.exports.runningExport(viewModelScope)
    private val otherExport = runningExport.map { it?.takeIf { it.source != exportSource }?.progress }
    val restricted: StateFlow<Boolean> = otherExport.map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = false)

    private val sourceTransport = playbacks.clocks.map { it?.source }
    private val capabilities: Flow<TransportCapabilities?> =
        sourceTransport.flatMapLatest { it?.capabilities ?: flowOf(null) }
    private val shownFrame: Flow<SourceTime?> = sourceTransport.flatMapLatest { transport ->
        transport?.state?.map { it.takeUnless { state -> state.playing }?.acknowledged } ?: flowOf(null)
    }
    val exports = SessionExports(screen, services, exportSource, opened, playbacks, viewModelScope)

    private val transportBusy: Flow<Boolean> = sourceTransport.flatMapLatest { transport ->
        transport?.state?.map { it.playing || it.settling } ?: flowOf(false)
    }

    private val opening = viewModelScope.launch {
        clipboard.refresh()
        val source = try {
            services.sources.read(content)
        } catch (failure: DecodeFailure) {
            return@launch screen.show(EditorState.OpenFailed(failure.openFailure))
        }
        val video = OpenedVideo(
            source,
            content,
            services.drafts.read(content, source.facts, tools.registry),
            services.outputs.load(),
            tools,
            choice,
            screen,
            services.drafts,
            playbacks.clocks,
            capabilities,
            runningExport.map { it?.kind },
            otherExport,
            shownFrame,
            transportBusy,
            filmstripOf = { shown ->
                services.filmstrips.filmstrip(source, viewModelScope, shown, exactAllowed = restricted.map { !it })
            },
            viewModelScope,
        )
        mutableOpened.value = video
        exports.open(video.restoredView)
    }

    init {
        addCloseable { services.closing.launch { close(keepDraft = true) } }
        viewModelScope.launch {
            state.first { it is EditorState.Saved }
            finish()
        }
        viewModelScope.launch {
            state.map { it is EditorState.Export }.distinctUntilChanged().filter { !it }.collect {
                playbacks.dropShownFrame()
            }
        }
    }

    fun back(): BackOutcome = when (val current = state.value) {
        is EditorState.SaveSheet -> BackOutcome.HANDLED.also { dismissSaveSheet() }
        is EditorState.Exporting, is EditorState.Stopping -> BackOutcome.HANDLED
        is EditorState.Failed -> BackOutcome.HANDLED.also { opened.value?.backToEditing() }
        is EditorState.Editing -> when {
            current.view == EditorView.REVIEW -> BackOutcome.HANDLED.also { opened.value?.backToEditing() }
            opened.value?.document?.value?.changed == true -> BackOutcome.ASK_DISCARD
            else -> BackOutcome.CLOSE
        }
        EditorState.Opening, is EditorState.OpenFailed, is EditorState.Saved -> BackOutcome.CLOSE
    }

    fun openSaveSheet() = screen.move(EditorState::toSaveSheet)

    fun dismissSaveSheet() = screen.move(EditorState::withoutSaveSheet)

    fun trimMemory() {
        opened.value?.trimMemory()
        playbacks.trimMemory()
    }

    suspend fun finish() {
        val last = state.value
        close(keepDraft = last is EditorState.Exporting || last is EditorState.Stopping)
    }

    private suspend fun close(keepDraft: Boolean) = withContext(NonCancellable) {
        completion.withLock {
            if (closed.value) return@withLock
            screen.finish { it as? EditorState.Saved ?: EditorState.Editing(EditorView.EDIT) }
            opening.cancelAndJoin()
            exports.finish()
            playbacks.closeAndJoin()
            opened.value?.close(keepDraft)
            mutableOpened.value = null
            mutableClosed.value = true
        }
    }
}
