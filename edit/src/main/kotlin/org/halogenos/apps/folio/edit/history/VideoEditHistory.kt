// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.history

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.edit.document.VideoDocument

class VideoEditHistory(initial: VideoDocument) {
    private val history = EditHistory(initial)
    private val mutableSelection = MutableStateFlow<SourceInterval?>(null)

    val state: StateFlow<HistoryState<VideoDocument>> get() = history.state

    val selection: StateFlow<SourceInterval?> = mutableSelection.asStateFlow()

    val document: VideoDocument get() = history.current

    fun select(part: SourceInterval?) {
        mutableSelection.value = part?.takeIf { it in parts }
    }

    fun change(next: VideoDocument) {
        history.change(next)
        followSelection()
    }

    fun beginGesture(): EditHistory<VideoDocument>.Gesture {
        val selectionAtStart = selection.value
        return history.beginGesture(onCancel = { mutableSelection.value = selectionAtStart })
    }

    fun commitGestures() = history.commitGestures()

    fun undo(): Boolean = history.undo().also { if (it) followSelection() }

    fun redo(): Boolean = history.redo().also { if (it) followSelection() }

    fun restore(document: VideoDocument, undo: List<VideoDocument>, redo: List<VideoDocument>) =
        history.restore(document, undo, redo).also { followSelection() }

    private val parts: List<SourceInterval> get() = document.cuts.sections.map { it.source }

    private fun followSelection() {
        val part = selection.value ?: return
        mutableSelection.value = parts.firstOrNull { it == part }
            ?: parts.firstOrNull { it.start == part.start && it.end < part.end }
    }
}
