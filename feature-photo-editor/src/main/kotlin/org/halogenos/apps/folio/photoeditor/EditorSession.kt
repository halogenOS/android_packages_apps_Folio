// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.photoeditor.draft.DraftKeeper
import org.halogenos.apps.folio.photoeditor.save.SavedPhoto
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboard
import org.halogenos.apps.folio.store.drafts.StoredRead
import org.halogenos.apps.folio.store.library.Resolution
import org.halogenos.apps.folio.store.library.version
import org.halogenos.apps.folio.store.reads.MediaRead

sealed interface EditorPhase {
    data object Opening : EditorPhase

    data class Unopenable(val failure: OpenFailure) : EditorPhase

    class Editing(val edit: PhotoEdit) : EditorPhase

    data class Finished(val saved: SavedPhoto?) : EditorPhase
}

class EditorSession(private val target: EditTarget, private val services: PhotoEditorServices) : ViewModel() {
    private val mutablePhase = MutableStateFlow<EditorPhase>(EditorPhase.Opening)

    val phase: StateFlow<EditorPhase> = mutablePhase.asStateFlow()

    init {
        viewModelScope.launch { mutablePhase.value = open() }
    }

    fun trimMemory() {
        (phase.value as? EditorPhase.Editing)?.edit?.trimMemory()
    }

    private suspend fun open(): EditorPhase {
        val file = when (val found = services.resolver.resolveWhenAvailable(target.source)) {
            is Resolution.Found -> found.file.takeIf { it.kind == MediaKind.IMAGE }
                ?: return EditorPhase.Unopenable(OpenFailure.NOT_A_PHOTO)
            Resolution.Missing -> return EditorPhase.Unopenable(OpenFailure.MISSING)
            Resolution.NotMedia -> return EditorPhase.Unopenable(OpenFailure.NOT_A_PHOTO)
            is Resolution.Denied -> return EditorPhase.Unopenable(OpenFailure.NO_ACCESS)
        }
        val photo = when (val read = services.loadPhoto(file.version)) {
            is MediaRead.Read -> read.value
            MediaRead.Missing -> return EditorPhase.Unopenable(OpenFailure.MISSING)
            is MediaRead.Denied -> return EditorPhase.Unopenable(OpenFailure.NO_ACCESS)
            is MediaRead.Unsupported, is MediaRead.Failed -> return EditorPhase.Unopenable(OpenFailure.UNREADABLE)
        }
        val draft = services.drafts.read(target.source)
        val edit = PhotoEdit(
            file = file,
            decoded = photo,
            target = target,
            restored = when (draft) {
                is StoredRead.Read -> draft.value.history
                StoredRead.Missing, is StoredRead.Unreadable -> HistoryState(PhotoRecipe())
            },
            drafts = DraftKeeper(services.drafts, target.source, target.caller.draftOrigin, draft),
            clipboard = AdjustmentClipboard(services.clipboard, services.clipboard.read()),
            saver = services.saver,
            scope = viewModelScope,
            onFinished = { mutablePhase.value = EditorPhase.Finished(it) },
        )
        return EditorPhase.Editing(edit)
    }

    companion object {
        fun factory(target: EditTarget, services: PhotoEditorServices): ViewModelProvider.Factory = viewModelFactory {
            initializer { EditorSession(target, services) }
        }
    }
}
