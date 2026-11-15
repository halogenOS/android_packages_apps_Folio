// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.annotation.StringRes
import java.time.ZoneId
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import org.halogenos.apps.folio.core.library.AlbumSummary
import org.halogenos.apps.folio.core.library.LibraryCollection
import org.halogenos.apps.folio.core.library.LibraryState
import org.halogenos.apps.folio.core.library.LibraryStatus
import org.halogenos.apps.folio.core.library.LibraryView
import org.halogenos.apps.folio.core.library.MediaFilter
import org.halogenos.apps.folio.core.library.MediaLibrary
import org.halogenos.apps.folio.core.library.MediaSnapshot
import org.halogenos.apps.folio.core.library.MimePattern
import org.halogenos.apps.folio.core.library.TimelineDay
import org.halogenos.apps.folio.core.library.albumsOf
import org.halogenos.apps.folio.core.library.timelineSections
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.library.R

internal enum class EmptyReason(@param:StringRes val title: Int, val resetsFilter: Boolean = false) {
    NOTHING_ACCEPTED(R.string.empty_picker_title),
    NO_RESULTS(R.string.no_results),
    FILTERED(R.string.empty_filter_title, resetsFilter = true),
    NO_FAVORITES(R.string.empty_favorites_title),
    TRASH_EMPTY(R.string.empty_trash_title),
    NO_MEDIA(R.string.empty_title),
}

internal enum class StatusNotice {
    ACCESS_DENIED,
    RETRYING,
}

internal sealed interface LibraryBody {
    data object Loading : LibraryBody

    data object AccessDenied : LibraryBody

    data class Collections(val albums: List<AlbumSummary>, val favorites: Int, val trashed: Int) : LibraryBody

    data class Empty(val reason: EmptyReason) : LibraryBody

    data class Grid(val days: List<TimelineDay>) : LibraryBody
}

internal data class LibraryQuery(
    val page: LibraryPage,
    val filter: MediaFilter,
    val accepted: List<MimePattern>,
    val zone: ZoneId,
) {
    val view: LibraryView get() = page.view(filter, accepted)
}

internal data class LibraryContent(
    val body: LibraryBody,
    val notice: StatusNotice?,
    val visible: List<MediaItem>,
    val media: MediaSnapshot,
) {
    companion object {
        val INITIAL = LibraryContent(LibraryBody.Loading, notice = null, visible = emptyList(), MediaSnapshot.EMPTY)
    }
}

internal class LibraryPresenter(private val library: MediaLibrary, private val presentation: CoroutineContext) {
    fun content(queries: Flow<LibraryQuery>): Flow<LibraryContent> =
        combine(library.state, queries, ::present).flowOn(presentation)
}

private fun present(library: LibraryState, query: LibraryQuery): LibraryContent {
    val view = query.view
    val items = library.media.items
    val accepted = items.filter(view::accepts)
    val visible = view.visibleIn(library.media)
    val body = when {
        library.status.reading && visible.isEmpty() -> LibraryBody.Loading
        library.status == LibraryStatus.AccessDenied && accepted.isEmpty() -> LibraryBody.AccessDenied
        query.page == LibraryPage.Collections -> collectionsOf(accepted.filter(query.filter::accepts))
        visible.isEmpty() -> LibraryBody.Empty(emptyReason(items, accepted, view))
        else -> LibraryBody.Grid(timelineSections(visible, query.zone))
    }
    val notice = when (library.status) {
        LibraryStatus.AccessDenied -> StatusNotice.ACCESS_DENIED
        is LibraryStatus.Retrying -> StatusNotice.RETRYING
        LibraryStatus.Reading, LibraryStatus.Current -> null
    }
    return LibraryContent(body, notice.takeIf { accepted.isNotEmpty() }, visible, library.media)
}

private fun collectionsOf(items: List<MediaItem>) = LibraryBody.Collections(
    albums = albumsOf(items),
    favorites = items.count(LibraryCollection.Favorites::contains),
    trashed = items.count(LibraryCollection.Trash::contains),
)

private fun emptyReason(items: List<MediaItem>, accepted: List<MediaItem>, view: LibraryView): EmptyReason = when {
    items.isNotEmpty() && accepted.isEmpty() -> EmptyReason.NOTHING_ACCEPTED
    view.search != null -> EmptyReason.NO_RESULTS
    view.filter != MediaFilter.ALL -> EmptyReason.FILTERED
    view.collection == LibraryCollection.Favorites -> EmptyReason.NO_FAVORITES
    view.collection == LibraryCollection.Trash -> EmptyReason.TRASH_EMPTY
    else -> EmptyReason.NO_MEDIA
}
