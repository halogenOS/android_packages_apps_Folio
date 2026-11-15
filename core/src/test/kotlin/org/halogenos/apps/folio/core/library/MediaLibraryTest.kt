// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaRow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLibraryTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val source = FakeSource((1..3).map(::testItem))

    @After
    fun stop() = scope.cancel()

    @Test
    fun `a change event rereads only the changed rows`() = runBlocking {
        val library = MediaLibrary(source, flowOf(MediaAccess.FULL), scope)
        library.state.first { it.status == LibraryStatus.Current }
        source.rows[MediaRow(2)] = testItem(2, favorite = true)
        source.rows.remove(MediaRow(3))
        source.rows[MediaRow(4)] = testItem(4)
        source.changes.send(MediaChange.Rows(setOf(MediaRow(2), MediaRow(3), MediaRow(4))))
        val updated = library.state.first { testItem(4).key in it.media }
        assertEquals(listOf(4, 2, 1).map { testItem(it).key }, updated.media.items.map(MediaItem::key))
        assertEquals(true, updated.media[testItem(2).key]?.favorite)
        assertEquals(1, source.fullReads)
        assertEquals(listOf(setOf(MediaRow(2), MediaRow(3), MediaRow(4))), source.rowReads)
    }

    @Test
    fun `a change of media access rereads everything`() = runBlocking {
        val access = MutableStateFlow(MediaAccess.PARTIAL)
        val library = MediaLibrary(source, access, scope)
        library.state.first { it.status == LibraryStatus.Current }
        source.rows[MediaRow(4)] = testItem(4)
        access.value = MediaAccess.FULL
        library.state.first { testItem(4).key in it.media }
        assertEquals(2, source.fullReads)
    }

    @Test
    fun `an unavailable provider is retried while the previous items stay`() = runBlocking {
        val access = MutableStateFlow(MediaAccess.PARTIAL)
        val library = MediaLibrary(source, access, scope)
        val loaded = library.state.first { it.status == LibraryStatus.Current }
        source.failure = LibraryFailure.UNAVAILABLE
        access.value = MediaAccess.FULL
        val retrying = library.state.first { it.status is LibraryStatus.Retrying }
        assertEquals(loaded.media.items, retrying.media.items)
        source.failure = null
        library.state.first { it.status == LibraryStatus.Current }
        assertEquals(2, source.fullReads)
    }

    @Test
    fun `a reread waits until the rows are in the library`() = runBlocking {
        val library = MediaLibrary(source, flowOf(MediaAccess.FULL), scope)
        library.state.first { it.status == LibraryStatus.Current }
        source.rows[MediaRow(1)] = testItem(1, trashed = true)
        library.reread(listOf(testItem(1).key))
        assertEquals(true, library.state.value.media[testItem(1).key]?.trashed)
    }

    private class FakeSource(items: List<MediaItem>) : MediaSource {
        val rows = items.associateBy { it.key.row }.toMutableMap()
        val changes = Channel<MediaChange>(Channel.UNLIMITED)
        val rowReads = mutableListOf<Set<MediaRow>>()
        var fullReads = 0
        @Volatile var failure: LibraryFailure? = null

        override fun readAll(): Flow<List<MediaItem>> = flow {
            failure?.let { throw LibraryReadException(it) }
            fullReads++
            emit(rows.values.toList())
        }

        override suspend fun read(rows: Set<MediaRow>): List<MediaItem> {
            rowReads += rows
            return rows.mapNotNull(this.rows::get)
        }

        override fun changes(): Flow<MediaChange> = changes.receiveAsFlow()
    }
}
