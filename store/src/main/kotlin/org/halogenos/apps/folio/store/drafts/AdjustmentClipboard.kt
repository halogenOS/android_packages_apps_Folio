// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.drafts

import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.edit.photo.PhotoRecipe

sealed interface ClipboardState {
    val pastable: PhotoRecipe?

    data object Empty : ClipboardState {
        override val pastable: PhotoRecipe? get() = null
    }

    data class Holding(override val pastable: PhotoRecipe) : ClipboardState

    data class Unreadable(val reason: StoredFailure) : ClipboardState {
        override val pastable: PhotoRecipe? get() = null
    }

    data class CopyFailed(override val pastable: PhotoRecipe?, val cause: IOException) : ClipboardState
}

class AdjustmentClipboard(private val store: AdjustmentClipboardStore, stored: StoredRead<PhotoRecipe>) {
    private val mutableState = MutableStateFlow(stored.clipboardState)

    val state: StateFlow<ClipboardState> = mutableState.asStateFlow()

    suspend fun copy(adjustments: PhotoRecipe) {
        mutableState.value = try {
            store.copy(adjustments)
            ClipboardState.Holding(adjustments)
        } catch (failure: IOException) {
            ClipboardState.CopyFailed(state.value.pastable, failure)
        }
    }

    suspend fun refresh() {
        mutableState.value = store.read().clipboardState
    }

    private val StoredRead<PhotoRecipe>.clipboardState: ClipboardState
        get() = when (this) {
            StoredRead.Missing -> ClipboardState.Empty
            is StoredRead.Read -> ClipboardState.Holding(value)
            is StoredRead.Unreadable -> ClipboardState.Unreadable(reason)
        }
}
