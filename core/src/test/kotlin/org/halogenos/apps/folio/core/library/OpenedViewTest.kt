// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenedViewTest {
    private val first = testItem(1)
    private val trashed = testItem(2, trashed = true)
    private val favorite = testItem(3, favorite = true)
    private val last = testItem(4)
    private val media = MediaSnapshot.of(listOf(first, trashed, favorite, last))

    private fun opened(id: Int, view: LibraryView = LibraryView()) = OpenedView(view, testItem(id).key)

    private fun current(status: LibraryStatus = LibraryStatus.Current) = LibraryState(media, status)

    @Test
    fun `the pages are the files the view shows, in library order`() {
        val content = opened(1).contentIn(current())
        assertEquals(ViewerContent.Pages(listOf(last, favorite, first), current = 2), content)
    }

    @Test
    fun `the pages follow the collection of the view`() {
        val trash = LibraryView(collection = LibraryCollection.Trash)
        assertEquals(ViewerContent.Pages(listOf(trashed), current = 0), opened(2, trash).contentIn(current()))
        val favorites = LibraryView(collection = LibraryCollection.Favorites)
        assertEquals(ViewerContent.Gone, opened(1, favorites).contentIn(current()))
    }

    @Test
    fun `a file the library does not show is loading while the library reads and gone afterwards`() {
        assertEquals(ViewerContent.Loading, opened(9).contentIn(current(LibraryStatus.Reading)))
        assertEquals(ViewerContent.Gone, opened(9).contentIn(current()))
    }

    @Test
    fun `a viewed library file is shown as the library has it`() {
        val stale = favorite.copy(favorite = false)
        assertEquals(ViewerContent.Pages(listOf(favorite), current = 0), stale.contentIn(current()))
        assertEquals(ViewerContent.Gone, testItem(9).contentIn(current()))
    }
}
