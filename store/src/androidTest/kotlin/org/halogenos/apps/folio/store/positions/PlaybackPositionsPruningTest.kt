// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.positions

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.library.LibraryFailure
import org.halogenos.apps.folio.core.library.LibraryReadException
import org.halogenos.apps.folio.core.library.MediaChange
import org.halogenos.apps.folio.core.library.MediaSource
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.store.library.MediaResolver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackPositionsPruningTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "playback-positions-${UUID.randomUUID()}.db"
    private val positions = PlaybackPositions(context, name)
    private val library = UnavailableLibrary()
    private val resolver = MediaResolver(context.contentResolver, library)
    private val libraryRow = MediaRow(1)
    private val libraryVideo =
        ContentUris.withAppendedId(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), libraryRow.id)
    private val removedDocument = Uri.parse("content://org.halogenos.apps.folio.removed/video/1")
    private val plainFile = Uri.parse("file:///storage/emulated/0/Movies/clip.mp4")
    private val position = SourceTime(1_500_000)

    @After
    fun deleteDatabase() {
        context.deleteDatabase(name)
    }

    @Test
    fun aVideoGoneFromTheLibraryLosesItsPositionAndAVideoOfAnUnavailableLibraryKeepsIt() = runBlocking {
        listOf(libraryVideo, removedDocument, plainFile).forEach { positions.save(it, position) }

        positions.forgetVideosLeaving(emptyFlow(), resolver)

        assertEquals(position, positions.get(libraryVideo))
        assertNull(positions.get(removedDocument))
        assertNull(positions.get(plainFile))
    }

    @Test
    fun aLibraryChangeChecksOnlyTheVideosOfItsRows() = runBlocking {
        positions.save(libraryVideo, position)
        val changes = flowOf(MediaChange.Rows(setOf(MediaRow(2))), MediaChange.Rows(setOf(libraryRow)))

        positions.forgetVideosLeaving(changes, resolver)

        assertEquals(listOf(setOf(libraryRow), setOf(libraryRow)), library.reads)
    }

    private class UnavailableLibrary : MediaSource {
        val reads = mutableListOf<Set<MediaRow>>()

        override fun readAll(): Flow<List<MediaItem>> = emptyFlow()

        override suspend fun read(rows: Set<MediaRow>): List<MediaItem> {
            reads += rows
            throw LibraryReadException(LibraryFailure.UNAVAILABLE)
        }

        override fun changes(): Flow<MediaChange> = emptyFlow()
    }
}
