// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import org.halogenos.apps.folio.core.library.LibraryCollection
import org.halogenos.apps.folio.core.library.MediaFilter
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.store.saved.restore
import org.halogenos.apps.folio.store.saved.save
import org.halogenos.apps.folio.ui.AppIcon

internal enum class Destination(@param:StringRes val label: Int, val icon: AppIcon, val page: LibraryPage) {
    TIMELINE(R.string.timeline, AppIcon.TIMELINE, LibraryPage.Timeline),
    SEARCH(R.string.search, AppIcon.SEARCH, LibraryPage.Search.EMPTY),
    COLLECTIONS(R.string.collections, AppIcon.COLLECTIONS, LibraryPage.Collections),
}

@Stable
internal class LibraryScreenState(saved: SavedLibraryScreen = SavedLibraryScreen()) {
    var route by mutableStateOf(saved.route)
        private set
    var filter by mutableStateOf(saved.filter)
        private set
    var selection by mutableStateOf(saved.selection)
        private set

    val page: LibraryPage
        get() = when (val current = route) {
            is LibraryPage -> current
            is LibraryRoute.Settings -> current.returnTo
        }

    val canGoBack: Boolean
        get() = route is LibraryRoute.Settings || selection is Selection.Active || page.back != null

    fun navigate(to: Destination) {
        route = to.page
    }

    fun open(collection: LibraryCollection) {
        route = LibraryPage.InCollection(collection)
    }

    fun search(text: String) {
        route = LibraryPage.Search(text)
    }

    fun openSettings() {
        route = LibraryRoute.Settings(page)
    }

    fun filterBy(filter: MediaFilter) {
        this.filter = filter
    }

    fun toggle(key: MediaKey) {
        val keys = selection.keys
        selection = Selection.Active(if (key in keys) keys - key else keys + key)
    }

    fun startSelection() {
        selection = Selection.Active(selection.keys)
    }

    fun select(keys: Set<MediaKey>) {
        selection = Selection.Active(keys)
    }

    fun deselect(keys: Collection<MediaKey>) {
        val current = selection
        if (current is Selection.Active) selection = Selection.Active(current.keys - keys.toSet())
    }

    fun endSelection() {
        selection = Selection.None
    }

    fun goBack() {
        when (val current = route) {
            is LibraryRoute.Settings -> route = current.returnTo
            is LibraryPage -> when (selection) {
                is Selection.Active -> endSelection()
                Selection.None -> route = checkNotNull(current.back) { "The page $current has nothing to go back to" }
            }
        }
    }

    companion object {
        private val savedForm = SavedLibraryScreen.serializer()

        val Saver = Saver<LibraryScreenState, String>(
            save = { savedForm.save(SavedLibraryScreen(it.route, it.filter, it.selection)) },
            restore = { savedForm.restore(it)?.let(::LibraryScreenState) },
        )
    }
}
