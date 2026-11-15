// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.halogenos.apps.folio.core.library.MediaAccess
import org.halogenos.apps.folio.core.library.MediaChange
import org.halogenos.apps.folio.core.library.MediaLibrary
import org.halogenos.apps.folio.core.library.MediaSource
import org.halogenos.apps.folio.core.media.Album
import org.halogenos.apps.folio.core.media.CaptureDates
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.library.screen.LibraryServices
import org.halogenos.apps.folio.store.actions.MediaActions
import org.halogenos.apps.folio.store.descriptions.DescriptionStore
import org.halogenos.apps.folio.store.details.PhotoDetailsReader
import org.halogenos.apps.folio.store.memory.BitmapCache
import org.halogenos.apps.folio.store.memory.MemoryBudget
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.settings.SettingsStore
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache

private val firstDay = Instant.parse("2026-09-24T12:00:00Z")

fun testName(index: Int) = "photo-${index.toString().padStart(4, '0')}.jpg"

fun testItems(count: Int, perDay: Int = count): List<MediaItem> = (0 until count).map { index ->
    val taken = firstDay.minus((index / perDay).toLong(), ChronoUnit.DAYS).minusSeconds(index.toLong())
    MediaItem(
        key = MediaKey("external_primary", MediaKind.IMAGE, MediaRow(index + 1L)),
        name = testName(index),
        type = MimeType("image/jpeg"),
        album = Album("external:camera", "Camera"),
        relativePath = "DCIM/Camera/",
        dates = CaptureDates(taken = taken, added = null, modified = taken),
        bytes = 1,
        pixels = null,
        duration = null,
        favorite = false,
        trashed = false,
        expires = null,
    )
}

private class FixedSource(private val items: List<MediaItem>) : MediaSource {
    override fun readAll(): Flow<List<MediaItem>> = flowOf(items)

    override suspend fun read(rows: Set<MediaRow>): List<MediaItem> = items.filter { it.key.row in rows }

    override fun changes(): Flow<MediaChange> = emptyFlow()
}

class TestLibrary(items: List<MediaItem>) : AutoCloseable {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val library = MediaLibrary(FixedSource(items), flowOf(MediaAccess.FULL), scope)
    private val preferences = context.getSharedPreferences("library-test", Context.MODE_PRIVATE).also {
        it.edit().clear().commit()
    }

    val thumbnails = ThumbnailCache({ version ->
        val side = version.side.pixels
        MediaRead.Read(Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) })
    }, BitmapCache(MemoryBudget(Int.MAX_VALUE)), scope)

    val services = LibraryServices(
        library = library,
        thumbnails = thumbnails,
        settings = SettingsStore(preferences),
        descriptions = DescriptionStore(context),
        photoDetails = PhotoDetailsReader(context),
        actions = MediaActions(context.contentResolver, library, scope, restored = null),
        licenseTexts = { listOf("License text") },
        presentation = Dispatchers.Main,
    )

    override fun close() {
        scope.cancel()
    }
}
