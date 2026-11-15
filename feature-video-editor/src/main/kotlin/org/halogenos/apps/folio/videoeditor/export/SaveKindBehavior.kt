// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.videoeditor.save.SaveNotice
import org.halogenos.apps.folio.videoeditor.state.EditorState

internal sealed interface SaveKindBehavior {
    val joinsOnFinish: Boolean get() = false
    val remembersOutput: Boolean get() = false
    val failedNotice: SaveNotice? get() = null

    fun running(progress: ExportProgress, returnTo: EditorView): EditorState

    fun completed(current: EditorState, media: SavedMedia, returnTo: EditorView): EditorState

    fun failed(current: EditorState, reason: ExportFailureReason, returnTo: EditorView): EditorState

    fun refused(current: EditorState, returnTo: EditorView): EditorState

    fun completedNotice(media: SavedMedia): SaveNotice? = null
}

internal val SaveKind.behavior: SaveKindBehavior
    get() = when (this) {
        is SaveKind.Rendered -> when (kind) {
            RenderedKind.VIDEO -> VideoSave
            RenderedKind.AUDIO -> AudioSave
        }
        SaveKind.Frame -> FrameSave
    }

internal fun SaveKindBehavior.finished(current: EditorState, outcome: ExportOutcome, returnTo: EditorView) =
    when (outcome) {
        is ExportOutcome.Completed -> completed(current, outcome.result.media, returnTo)
        is ExportOutcome.Failed -> failed(current, outcome.failure, returnTo)
        is ExportOutcome.Stopped -> refused(current, returnTo)
    }

internal fun SaveKindBehavior.notice(outcome: ExportOutcome): SaveNotice? = when (outcome) {
    is ExportOutcome.Completed -> completedNotice(outcome.result.media)
    is ExportOutcome.Failed -> failedNotice
    is ExportOutcome.Stopped -> null
}

internal fun EditorState.withProgress(progress: ExportProgress): EditorState? = when (this) {
    is EditorState.Exporting -> copy(progress = progress)
    is EditorState.Stopping -> copy(progress = progress)
    else -> null
}

private sealed class CardSave(private val kind: RenderedKind) : SaveKindBehavior {
    override fun running(progress: ExportProgress, returnTo: EditorView) =
        EditorState.Exporting(kind, progress, returnTo)

    override fun failed(current: EditorState, reason: ExportFailureReason, returnTo: EditorView) =
        EditorState.Failed(kind, reason, returnTo)

    override fun refused(current: EditorState, returnTo: EditorView) = EditorState.Editing(returnTo)
}

private data object VideoSave : CardSave(RenderedKind.VIDEO) {
    override val remembersOutput = true

    override fun completed(current: EditorState, media: SavedMedia, returnTo: EditorView) = EditorState.Saved(media)
}

private data object AudioSave : CardSave(RenderedKind.AUDIO) {
    override fun completed(current: EditorState, media: SavedMedia, returnTo: EditorView) =
        EditorState.Editing(returnTo)

    override fun completedNotice(media: SavedMedia) = SaveNotice.AudioSaved(media)
}

private data object FrameSave : SaveKindBehavior {
    override val joinsOnFinish = true
    override val failedNotice = SaveNotice.FrameFailed

    override fun running(progress: ExportProgress, returnTo: EditorView) = EditorState.Editing(returnTo)

    override fun completed(current: EditorState, media: SavedMedia, returnTo: EditorView) = current

    override fun failed(current: EditorState, reason: ExportFailureReason, returnTo: EditorView) = current

    override fun refused(current: EditorState, returnTo: EditorView) = current

    override fun completedNotice(media: SavedMedia) = SaveNotice.FrameSaved(media)
}
