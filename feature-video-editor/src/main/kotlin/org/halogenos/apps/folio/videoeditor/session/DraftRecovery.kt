// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.draft.VideoDraftUi
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.store.drafts.VideoDraftStore
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.state.view

internal class DraftRecovery(
    private val content: ContentUri,
    facts: SourceFacts,
    private val store: VideoDraftStore,
    latest: StateFlow<VideoDraft>,
    private val scope: CoroutineScope,
) {
    private val writer = VideoDraftWriter(scope, latest) { store.write(content, facts, it) }

    val writes: StateFlow<DraftWriteState> get() = writer.state

    fun flush() {
        scope.launch { writer.flush() }
    }

    suspend fun stop() = writer.stop()

    suspend fun delete() = store.delete(content)
}

internal fun draftOf(
    edits: HistoryState<VideoDocument>,
    position: SourceTime,
    preset: OutputPreset,
    state: EditorState,
    selected: SourceInterval?,
) = VideoDraft(
    edits.committed,
    undo = edits.undo.toList(),
    redo = edits.redo.toList(),
    sourcePosition = position,
    output = preset,
    ui = VideoDraftUi(state.view, selected),
)
