// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.history.EditHistory
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.history.VideoEditHistory
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.RemoveResult
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.TrimResult
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.edit.video.VideoSection
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.filmstrip.Filmstrip
import org.halogenos.apps.folio.engine.preview.PreviewClocks
import org.halogenos.apps.folio.engine.preview.TransportCapabilities
import org.halogenos.apps.folio.engine.source.VideoSource
import org.halogenos.apps.folio.store.drafts.StoredRead
import org.halogenos.apps.folio.store.drafts.VideoDraftStore
import org.halogenos.apps.folio.store.drafts.restoredDraft
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.edit.document.referencedInputs
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.state.EditorStateHolder
import org.halogenos.apps.folio.videoeditor.state.backToEditing
import org.halogenos.apps.folio.videoeditor.state.toReview
import org.halogenos.apps.folio.videoeditor.state.view
import org.halogenos.apps.folio.videoeditor.tools.ScopeChoice
import org.halogenos.apps.folio.videoeditor.tools.ToolChoice
import org.halogenos.apps.folio.videoeditor.tools.VideoTools

internal class OpenedVideo(
    val source: VideoSource,
    val content: ContentUri,
    val draftRead: StoredRead<DraftRead>,
    initialOutput: OutputPreset,
    private val editorTools: VideoTools,
    choice: ToolChoice,
    private val screen: EditorStateHolder,
    private val draftStore: VideoDraftStore,
    clocks: StateFlow<PreviewClocks?>,
    capabilities: Flow<TransportCapabilities?>,
    running: Flow<SaveKind?>,
    otherExport: Flow<ExportProgress?>,
    shownFrame: Flow<SourceTime?>,
    transportBusy: Flow<Boolean>,
    filmstripOf: (shown: Flow<Boolean>) -> Filmstrip,
    private val scope: CoroutineScope,
) {
    private val restored = draftRead.restoredDraft
    private val history = VideoEditHistory(VideoDocument(VideoCuts(source.facts.duration))).apply {
        restored?.let {
            restore(it.document, it.undo, it.redo)
            select(it.ui.selection)
        }
    }
    private val mutableOutput = MutableStateFlow(restored?.output ?: initialOutput)
    private val mutableScopeChoice = MutableStateFlow(ScopeChoice.WHOLE)
    private val mutableViewportGesture = MutableStateFlow(false)

    val facts: SourceFacts get() = source.facts

    val restoredView: EditorView = restored?.ui?.view ?: EditorView.EDIT

    val historyState: StateFlow<HistoryState<VideoDocument>> get() = history.state

    val document: StateFlow<VideoDocument> = history.state.map { it.current }.eagerly(history.document)

    val selection: StateFlow<SourceInterval?> get() = history.selection

    val plan: StateFlow<RenderPlan<PlanTarget.Preview>> = document.map(::planOf).eagerly(planOf(history.document))

    val playhead = PlayheadMemory(
        restored?.sourcePosition ?: SourceTime.START,
        plan,
        screen.state.map { it.view },
        clocks,
        scope,
    )

    val output: StateFlow<OutputPreset> = mutableOutput.asStateFlow()

    val viewportGesture: StateFlow<Boolean> = mutableViewportGesture.asStateFlow()

    val editScope: StateFlow<EditScope> = combine(document, selection, mutableScopeChoice, ::scopeOf)
        .eagerly(scopeOf(document.value, selection.value, mutableScopeChoice.value))

    val selectedSection: StateFlow<VideoSection?> = combine(document, selection, ::sectionOf)
        .eagerly(sectionOf(document.value, selection.value))

    val drafts = DraftRecovery(content, facts, draftStore, latestDrafts(), scope)

    val filmstrip: Filmstrip = filmstripOf(
        combine(screen.state, history.state, viewportGesture, transportBusy) { state, edits, viewport, busy ->
            (state is EditorState.Editing || state is EditorState.SaveSheet) &&
                !edits.gestureActive && !viewport && !busy
        },
    )

    val tools = SessionTools(this, editorTools, choice, capabilities, running, otherExport, shownFrame, scope)

    val shownPlan: StateFlow<RenderPlan<*>> = combine(screen.state, plan, tools.previewPlan, ::shownPlanOf)
        .eagerly(shownPlanOf(screen.state.value, plan.value, tools.previewPlan.value))

    init {
        editorTools.observeInputs(
            scope,
            history.state.map { it.current.inputs },
        )
        scope.launch {
            val elsewhere = draftStore.inputsOfOtherDrafts(content, editorTools.registry)
            history.state.collect { edits ->
                editorTools.releaseInputsExcept(elsewhere + edits.referencedInputs.map { it.uri })
            }
        }
    }

    fun planOf(document: VideoDocument): RenderPlan<PlanTarget.Preview> =
        RenderPlanner(document, facts, editorTools.registry).plan(PlanTarget.Preview, LoudnessLookup.PENDING)

    fun edit(change: (VideoDocument) -> VideoDocument) {
        if (screen.editing) history.change(change(history.document))
    }

    fun select(part: SourceInterval?) {
        if (screen.editing) history.select(part)
    }

    fun beginGesture(): EditHistory<VideoDocument>.Gesture? = history.takeIf { screen.editing }?.beginGesture()

    fun undo(): Boolean = screen.editing && history.undo()

    fun redo(): Boolean = screen.editing && history.redo()

    fun cutAt(position: SourceTime): SplitResult {
        val split = document.value.cuts.splitAt(facts.frames, position)
        if (split is SplitResult.Splits) edit { it.split(split) }
        return split
    }

    fun removeSelected(): RemoveResult? {
        val part = selection.value ?: return null
        val removal = document.value.cuts.remove(part, facts.frames)
        if (removal is RemoveResult.Removed) edit { it.copy(cuts = removal.cuts) }
        return removal
    }

    fun restoreSelected() {
        val part = selection.value ?: return
        edit { it.copy(cuts = it.cuts.restore(part)) }
    }

    fun trim(start: SourceTime, end: SourceTime): TrimOutcome {
        if (!screen.editing) return TrimOutcome.NotEditing
        val before = history.document
        return when (val trimmed = before.cuts.trim(boundaryAt(start), boundaryAt(end), facts.frames)) {
            is TrimResult.Blocked -> TrimOutcome.Blocked(trimmed.blocker)
            is TrimResult.Trimmed if trimmed.cuts == before.cuts -> TrimOutcome.Unchanged
            is TrimResult.Trimmed -> {
                history.change(before.copy(cuts = trimmed.cuts))
                TrimOutcome.Trimmed
            }
        }
    }

    fun startReview() {
        if (!screen.editing) return
        history.commitGestures()
        playhead.reviewFromSource()
        screen.move(EditorState::toReview)
    }

    fun backToEditing(position: ResultTime? = null) {
        position?.let(playhead::rememberResult)
        screen.move(EditorState::backToEditing)
    }

    fun setOutput(preset: OutputPreset) {
        mutableOutput.value = preset
    }

    fun chooseScope(choice: ScopeChoice) {
        mutableScopeChoice.value = choice
    }

    fun setViewportGestureActive(active: Boolean) {
        mutableViewportGesture.value = active
    }

    internal fun trimMemory() = filmstrip.clear()

    internal suspend fun close(keepDraft: Boolean) {
        drafts.stop()
        filmstrip.close()
        if (keepDraft) return
        editorTools.releaseInputsExcept(draftStore.inputsOfOtherDrafts(content, editorTools.registry))
        drafts.delete()
    }

    private fun latestDrafts(): StateFlow<VideoDraft> =
        combine(history.state, playhead.source, output, screen.state, selection, ::draftOf)
            .eagerly(
                draftOf(history.state.value, playhead.source.value, output.value, screen.state.value, selection.value),
            )

    private fun shownPlanOf(state: EditorState, result: RenderPlan<*>, edited: RenderPlan<*>): RenderPlan<*> =
        if (state == EditorState.Editing(EditorView.EDIT)) edited else result

    private fun <T> Flow<T>.eagerly(initial: T): StateFlow<T> = stateIn(scope, SharingStarted.Eagerly, initial)

    private fun boundaryAt(time: SourceTime): SourceTime = facts.frames.editBoundary(time, facts.end)

    private fun scopeOf(document: VideoDocument, selection: SourceInterval?, choice: ScopeChoice): EditScope =
        when (choice) {
            ScopeChoice.WHOLE -> EditScope.Whole
            ScopeChoice.SELECTED_PART -> selection?.let { document.cuts.partScope(it.start) } ?: EditScope.Whole
        }

    private fun sectionOf(document: VideoDocument, selection: SourceInterval?): VideoSection? =
        document.cuts.sections.firstOrNull { it.source == selection }
}
