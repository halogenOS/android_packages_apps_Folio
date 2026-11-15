// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.Album
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKind

enum class MediaFilter(private val kind: MediaKind?) {
    ALL(kind = null),
    PHOTOS(MediaKind.IMAGE),
    VIDEOS(MediaKind.VIDEO),
    ;

    fun accepts(item: MediaItem): Boolean = kind == null || item.kind == kind
}

@Serializable
sealed interface LibraryCollection {
    fun contains(item: MediaItem): Boolean

    @Serializable
    @SerialName("everything")
    data object Everything : LibraryCollection {
        override fun contains(item: MediaItem) = !item.trashed
    }

    @Serializable
    @SerialName("favorites")
    data object Favorites : LibraryCollection {
        override fun contains(item: MediaItem) = item.favorite && !item.trashed
    }

    @Serializable
    @SerialName("trash")
    data object Trash : LibraryCollection {
        override fun contains(item: MediaItem) = item.trashed
    }

    @Serializable
    @SerialName("album")
    data class InAlbum(val album: Album) : LibraryCollection {
        override fun contains(item: MediaItem) = item.album?.id == album.id && !item.trashed
    }
}

@Serializable
@JvmInline
value class SearchQuery private constructor(val text: String) {
    init {
        require(text.isNotEmpty() && text == text.trim()) { "A search query is trimmed text, not \"$text\"" }
    }

    fun matches(item: MediaItem): Boolean =
        listOfNotNull(item.name, item.album?.name).any { it.contains(text, ignoreCase = true) }

    companion object {
        fun of(text: String): SearchQuery? = text.trim().takeIf(String::isNotEmpty)?.let(::SearchQuery)
    }
}

@Serializable
data class LibraryView(
    val filter: MediaFilter = MediaFilter.ALL,
    val collection: LibraryCollection = LibraryCollection.Everything,
    val search: SearchQuery? = null,
    val accepted: List<MimePattern> = listOf(MimePattern.ANY),
) {
    fun accepts(item: MediaItem): Boolean = accepted.any { it.matches(item) }

    fun shows(item: MediaItem): Boolean =
        accepts(item) && filter.accepts(item) && collection.contains(item) && search?.matches(item) != false

    fun visibleIn(media: MediaSnapshot): List<MediaItem> = media.items.filter(::shows)
}

data class AlbumSummary(val album: Album, val cover: MediaItem, val count: Int)

fun albumsOf(items: List<MediaItem>): List<AlbumSummary> =
    items.filterNot(MediaItem::trashed)
        .mapNotNull { item -> item.album?.let { it to item } }
        .groupBy({ it.first }, { it.second })
        .map { (album, members) -> AlbumSummary(album, cover = members.first(), count = members.size) }
        .sortedWith(compareBy<AlbumSummary> { it.album.name.lowercase() }.thenBy { it.album.id })
