// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.ContentResolver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.library.ActionProgress
import org.halogenos.apps.folio.core.library.MediaLibrary
import org.halogenos.apps.folio.store.actions.MediaActions
import org.halogenos.apps.folio.store.saved.restore
import org.halogenos.apps.folio.store.saved.save

private const val PROGRESS = "progress"

class ActionsModel(handle: SavedStateHandle, resolver: ContentResolver, library: MediaLibrary) : ViewModel() {
    private val savedProgress = ActionProgress.serializer()
    private val restored = handle.get<String>(PROGRESS)?.let(savedProgress::restore)
    val actions = MediaActions(resolver, library, viewModelScope, restored)

    init {
        viewModelScope.launch { actions.progress.collect { handle[PROGRESS] = it?.let(savedProgress::save) } }
    }

    companion object {
        fun factory(resolver: ContentResolver, library: MediaLibrary): ViewModelProvider.Factory = viewModelFactory {
            initializer { ActionsModel(createSavedStateHandle(), resolver, library) }
        }
    }
}
