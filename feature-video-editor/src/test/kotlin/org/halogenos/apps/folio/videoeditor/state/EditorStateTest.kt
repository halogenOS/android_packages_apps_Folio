// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.state

import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.edit.draft.EditorView
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorStateTest {
    private val failed = ExportFailureReason.Classified(FailureClass.INTERRUPTED)

    @Test
    fun reviewAndTheSaveSheetReturnToTheViewTheyLeft() {
        val editing = EditorState.Editing(EditorView.EDIT)
        val reviewing = EditorState.Editing(EditorView.REVIEW)
        assertEquals(reviewing, editing.toReview())
        assertNull(reviewing.toReview())
        assertEquals(editing, reviewing.backToEditing())
        assertEquals(EditorState.SaveSheet(EditorView.REVIEW), reviewing.toSaveSheet())
        assertEquals(reviewing, EditorState.SaveSheet(EditorView.REVIEW).withoutSaveSheet())
        assertEquals(reviewing, EditorState.Failed(RenderedKind.VIDEO, failed, EditorView.REVIEW).backToEditing())
    }

    @Test
    fun aFinishedEditorTakesNoFurtherState() {
        val holder = EditorStateHolder(EditorState.Editing(EditorView.EDIT))
        holder.finish { EditorState.Editing(EditorView.EDIT) }
        holder.show(EditorState.SaveSheet(EditorView.EDIT))
        holder.move(EditorState::toReview)
        assertEquals(EditorState.Editing(EditorView.EDIT), holder.state.value)
        assertEquals(false, holder.editing)
    }
}
