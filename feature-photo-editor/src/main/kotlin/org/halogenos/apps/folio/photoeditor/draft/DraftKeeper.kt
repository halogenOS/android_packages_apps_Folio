// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.draft

import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.draft.DraftOrigin
import org.halogenos.apps.folio.edit.draft.PhotoDraft
import org.halogenos.apps.folio.edit.history.HistoryStep
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.store.drafts.PhotoDraftStore
import org.halogenos.apps.folio.store.drafts.StoredFailure
import org.halogenos.apps.folio.store.drafts.StoredRead

sealed interface DraftState {
    data object Keeping : DraftState

    data class NotKept(val cause: IOException) : DraftState

    data class Unreadable(val reason: StoredFailure) : DraftState
}

internal class DraftKeeper(
    private val store: PhotoDraftStore,
    private val source: ContentUri,
    private val origin: DraftOrigin,
    opened: StoredRead<PhotoDraft>,
) {
    private var journalMatchesHistory = opened is StoredRead.Read
    private val mutableState = MutableStateFlow(
        when (opened) {
            is StoredRead.Unreadable -> DraftState.Unreadable(opened.reason)
            is StoredRead.Read, StoredRead.Missing -> DraftState.Keeping
        },
    )

    val state: StateFlow<DraftState> = mutableState.asStateFlow()

    suspend fun keep(steps: Flow<HistoryStep<PhotoRecipe>>) = steps.collect { write(it) }

    suspend fun discard() = store.delete(source)

    private suspend fun write(step: HistoryStep<PhotoRecipe>) {
        mutableState.value = try {
            if (journalMatchesHistory) store.append(source, step) else store.start(source, origin, step.after)
            journalMatchesHistory = true
            DraftState.Keeping
        } catch (failure: IOException) {
            journalMatchesHistory = false
            DraftState.NotKept(failure)
        }
    }
}
