// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.edit.draft.EditorView

internal class EditorStateHolder(initial: EditorState = EditorState.Opening) {
    private val mutableState = MutableStateFlow(initial)
    private var finished = false

    val state: StateFlow<EditorState> = mutableState.asStateFlow()

    val editing: Boolean get() = !finished && state.value == EditorState.Editing(EditorView.EDIT)

    fun show(next: EditorState) {
        if (!finished) mutableState.value = next
    }

    fun move(transition: EditorState.() -> EditorState?) {
        if (!finished) state.value.transition()?.let { mutableState.value = it }
    }

    fun finish(last: (EditorState) -> EditorState) {
        finished = true
        mutableState.value = last(state.value)
    }
}

internal fun EditorState.toReview(): EditorState? =
    EditorState.Editing(EditorView.REVIEW).takeIf { this == EditorState.Editing(EditorView.EDIT) }

internal fun EditorState.backToEditing(): EditorState? = when (this) {
    EditorState.Editing(EditorView.REVIEW) -> EditorState.Editing(EditorView.EDIT)
    is EditorState.Failed -> EditorState.Editing(returnTo)
    else -> null
}

internal fun EditorState.toSaveSheet(): EditorState? =
    (this as? EditorState.Editing)?.let { EditorState.SaveSheet(it.view) }

internal fun EditorState.withoutSaveSheet(): EditorState? =
    (this as? EditorState.SaveSheet)?.let { EditorState.Editing(it.returnTo) }
