// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.library.LibraryCollection
import org.halogenos.apps.folio.core.library.LibraryView
import org.halogenos.apps.folio.core.library.MediaFilter
import org.halogenos.apps.folio.core.library.MimePattern
import org.halogenos.apps.folio.core.library.SearchQuery
import org.halogenos.apps.folio.core.media.MediaKey

@Serializable
internal sealed interface LibraryRoute {
    @Serializable
    @SerialName("settings")
    data class Settings(val returnTo: LibraryPage) : LibraryRoute
}

@Serializable
internal sealed interface LibraryPage : LibraryRoute {
    val destination: Destination
    val collection: LibraryCollection get() = LibraryCollection.Everything
    val search: SearchQuery? get() = null
    val back: LibraryPage? get() = null

    fun view(filter: MediaFilter, accepted: List<MimePattern>) = LibraryView(filter, collection, search, accepted)

    @Serializable
    @SerialName("timeline")
    data object Timeline : LibraryPage {
        override val destination get() = Destination.TIMELINE
    }

    @Serializable
    @SerialName("search")
    data class Search(val text: String) : LibraryPage {
        override val destination get() = Destination.SEARCH
        override val search get() = SearchQuery.of(text)
        override val back get() = EMPTY.takeIf { text.isNotEmpty() }

        companion object {
            val EMPTY = Search("")
        }
    }

    @Serializable
    @SerialName("collections")
    data object Collections : LibraryPage {
        override val destination get() = Destination.COLLECTIONS
    }

    @Serializable
    @SerialName("collection")
    data class InCollection(override val collection: LibraryCollection) : LibraryPage {
        override val destination get() = Destination.COLLECTIONS
        override val back get() = Collections
    }
}

@Serializable
internal sealed interface Selection {
    val keys: Set<MediaKey>

    @Serializable
    @SerialName("none")
    data object None : Selection {
        override val keys get() = emptySet<MediaKey>()
    }

    @Serializable
    @SerialName("active")
    data class Active(override val keys: Set<MediaKey>) : Selection
}

@Serializable
internal data class SavedLibraryScreen(
    val route: LibraryRoute = LibraryPage.Timeline,
    val filter: MediaFilter = MediaFilter.ALL,
    val selection: Selection = Selection.None,
)
