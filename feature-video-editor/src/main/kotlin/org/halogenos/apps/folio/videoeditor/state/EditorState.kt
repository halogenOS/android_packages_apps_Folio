// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.state

import androidx.annotation.StringRes
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.videoeditor.R

internal enum class OpenFailure(@param:StringRes val message: Int) {
    UNREADABLE(R.string.video_editor_open_unreadable),
    NOT_A_VIDEO(R.string.video_editor_open_not_a_video),
    PROTECTED(R.string.video_editor_open_protected),
    NO_DECODER(R.string.video_editor_open_no_decoder),
}

internal sealed interface EditorState {
    data object Opening : EditorState

    data class OpenFailed(val reason: OpenFailure) : EditorState

    data class Editing(val view: EditorView) : EditorState

    data class SaveSheet(val returnTo: EditorView) : EditorState

    sealed interface Export : EditorState {
        val kind: RenderedKind
        val returnTo: EditorView
    }

    data class Exporting(
        override val kind: RenderedKind,
        val progress: ExportProgress,
        override val returnTo: EditorView,
    ) : Export

    data class Stopping(
        override val kind: RenderedKind,
        val progress: ExportProgress,
        override val returnTo: EditorView,
    ) : Export

    data class Failed(
        override val kind: RenderedKind,
        val reason: ExportFailureReason,
        override val returnTo: EditorView,
    ) : Export

    data class Saved(val media: SavedMedia) : EditorState
}

internal val EditorState.view: EditorView
    get() = when (this) {
        is EditorState.Editing -> view
        is EditorState.SaveSheet -> returnTo
        is EditorState.Export -> returnTo
        EditorState.Opening, is EditorState.OpenFailed, is EditorState.Saved -> EditorView.EDIT
    }
