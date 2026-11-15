// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.run.ExportOutcome
import org.halogenos.apps.folio.engine.export.run.ExportResult
import org.halogenos.apps.folio.engine.export.run.ExportStop
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.videoeditor.save.SaveNotice
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SaveKindBehaviorTest {
    private val media = SavedMedia("content://media/1", checkNotNull(MimeType.parse("video/mp4")))
    private val saved = ExportOutcome.Completed(ExportResult(media, measured = null))
    private val reason = ExportFailureReason.Classified(FailureClass.ENCODER)
    private val failed = ExportOutcome.Failed(reason, IllegalStateException("encoder"))
    private val stopped = ExportOutcome.Stopped(ExportStop.REQUESTED)
    private val view = EditorView.REVIEW
    private val video = SaveKind.Rendered(RenderedKind.VIDEO).behavior
    private val audio = SaveKind.Rendered(RenderedKind.AUDIO).behavior
    private val frame = SaveKind.Frame.behavior

    @Test
    fun aRenderedSaveShowsTheExportCardWhileAFrameSaveStaysInEditing() {
        val progress = ExportProgress.STARTING
        for (kind in RenderedKind.entries) {
            val running = SaveKind.Rendered(kind).behavior.running(progress, view)
            assertEquals(EditorState.Exporting(kind, progress, view), running)
        }
        assertEquals(EditorState.Editing(view), frame.running(progress, view))
    }

    @Test
    fun aSavedVideoShowsTheSavedCopyAndSavedAudioReturnsToEditing() {
        assertEquals(EditorState.Saved(media), video.finished(exporting(RenderedKind.VIDEO), saved, view))
        assertEquals(EditorState.Editing(view), audio.finished(exporting(RenderedKind.AUDIO), saved, view))
    }

    @Test
    fun aFailureShowsTheFailedCardAndAStopOrARefusalReturnsToEditing() {
        val exporting = exporting(RenderedKind.VIDEO)

        assertEquals(EditorState.Failed(RenderedKind.VIDEO, reason, view), video.finished(exporting, failed, view))
        assertEquals(EditorState.Editing(view), video.finished(exporting, stopped, view))
        assertEquals(EditorState.Editing(view), video.refused(exporting, view))
    }

    @Test
    fun aFrameSaveLeavesTheEditorAsItIsAndReportsItsEndInANotice() {
        val editing = EditorState.Editing(EditorView.EDIT)

        assertEquals(editing, frame.finished(editing, saved, view))
        assertEquals(editing, frame.finished(editing, failed, view))
        assertEquals(editing, frame.refused(editing, view))
        assertEquals(SaveNotice.FrameSaved(media), frame.notice(saved))
        assertEquals(SaveNotice.FrameFailed, frame.notice(failed))
    }

    @Test
    fun onlyAudioAndFrameSavesLeaveANotice() {
        assertEquals(SaveNotice.AudioSaved(media), audio.notice(saved))
        assertNull(video.notice(saved))
        assertNull(audio.notice(failed))
        assertNull(frame.notice(stopped))
    }

    @Test
    fun progressMovesOnlyARunningCard() {
        val moved = ExportProgress.STARTING.copy(shown = 0.5f)
        val exporting = exporting(RenderedKind.VIDEO)
        val stopping = EditorState.Stopping(RenderedKind.AUDIO, ExportProgress.STARTING, view)

        assertEquals(exporting.copy(progress = moved), exporting.withProgress(moved))
        assertEquals(stopping.copy(progress = moved), stopping.withProgress(moved))
        assertNull(EditorState.Editing(view).withProgress(moved))
    }

    private fun exporting(kind: RenderedKind) = EditorState.Exporting(kind, ExportProgress.STARTING, view)
}
