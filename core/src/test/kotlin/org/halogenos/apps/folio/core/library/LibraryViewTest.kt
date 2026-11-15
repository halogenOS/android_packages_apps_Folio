// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import java.time.LocalDate
import java.time.ZoneOffset
import org.halogenos.apps.folio.core.media.CaptureDates
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryViewTest {
    private val photo = testItem(1, album = "Camera")
    private val video = testItem(2, type = "video/mp4", album = "Screen recordings")
    private val favorite = testItem(3, album = "Camera", favorite = true)
    private val trashedFavorite = testItem(4, album = "Camera", favorite = true, trashed = true)
    private val items = listOf(photo, video, favorite, trashedFavorite)

    private fun LibraryView.keys() = items.filter(::shows).map { it.key }

    @Test
    fun `collections keep trashed items apart from every other view`() {
        assertEquals(listOf(photo.key, video.key, favorite.key), LibraryView().keys())
        assertEquals(listOf(favorite.key), LibraryView(collection = LibraryCollection.Favorites).keys())
        assertEquals(listOf(trashedFavorite.key), LibraryView(collection = LibraryCollection.Trash).keys())
        val camera = LibraryView(collection = LibraryCollection.InAlbum(requireNotNull(photo.album)))
        assertEquals(listOf(photo.key, favorite.key), camera.keys())
    }

    @Test
    fun `the media filter applies inside the collection`() {
        assertEquals(listOf(video.key), LibraryView(filter = MediaFilter.VIDEOS).keys())
        val trashedPhotos = LibraryView(MediaFilter.PHOTOS, LibraryCollection.Trash)
        assertEquals(listOf(trashedFavorite.key), trashedPhotos.keys())
        assertEquals(emptyList<Any>(), LibraryView(MediaFilter.VIDEOS, LibraryCollection.Favorites).keys())
    }

    @Test
    fun `a search matches the name or the album without regard to case, and blank text is no search`() {
        assertEquals(listOf(video.key), LibraryView(search = SearchQuery.of("  screen ")).keys())
        assertEquals(listOf(video.key), LibraryView(search = SearchQuery.of("ITEM-2")).keys())
        assertEquals(null, SearchQuery.of(" "))
    }

    @Test
    fun `albums are sorted by name, counted without trash and covered by their first item`() {
        val albums = albumsOf(items)
        assertEquals(listOf("Camera", "Screen recordings"), albums.map { it.album.name })
        assertEquals(photo, albums.first().cover)
        assertEquals(listOf(2, 1), albums.map(AlbumSummary::count))
    }

    @Test
    fun `items outside any album are left out of the albums`() {
        assertEquals(emptyList<AlbumSummary>(), albumsOf(listOf(photo.copy(album = null))))
    }

    @Test
    fun `only accepted types are shown`() {
        val videos = LibraryView(accepted = listOfNotNull(MimePattern.parse("video/*")))
        assertEquals(listOf(video.key), videos.keys())
    }

    @Test
    fun `timeline days run from the newest date down, with unknown dates last`() {
        val day = 86_400L
        val today = testItem(5, takenSecond = 2 * day + 10)
        val earlierToday = testItem(6, takenSecond = 2 * day)
        val yesterday = testItem(7, takenSecond = day)
        val undated = today.copy(dates = CaptureDates(taken = null, added = null, modified = null))
        val days = timelineSections(listOf(yesterday, undated, today, earlierToday), ZoneOffset.UTC)
        assertEquals(listOf(LocalDate.ofEpochDay(2), LocalDate.ofEpochDay(1), null), days.map(TimelineDay::date))
        assertEquals(listOf(today, earlierToday), days.first().items)
    }
}
