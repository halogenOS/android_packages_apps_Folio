// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.library

import android.content.ContentResolver
import android.database.ContentObserver
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Size
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.library.LibraryFailure
import org.halogenos.apps.folio.core.library.LibraryReadException
import org.halogenos.apps.folio.core.library.MediaSource
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.OpenedContent
import org.halogenos.apps.folio.store.reads.orNull
import org.halogenos.apps.folio.store.reads.readMedia
import org.halogenos.apps.folio.store.withCancellationSignal

private val SAVED_COPY_COLUMNS = arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DURATION)

data class SavedCopyFacts(val poster: Bitmap?, val size: ByteSize?, val duration: Duration?)

sealed interface Resolution {
    sealed interface Settled : Resolution

    data class Found(val file: MediaFile) : Settled

    sealed interface Failed : Resolution

    data object Missing : Failed, Settled

    data object NotMedia : Failed, Settled

    data class Denied(val cause: Exception) : Failed, Settled

    data object Unavailable : Failed
}

class MediaResolver(private val resolver: ContentResolver, private val library: MediaSource) {
    suspend fun resolve(content: ContentUri): Resolution =
        content.toUri().let { uri -> uri.toMediaRow()?.let { readStored(uri, it) } ?: readOpenable(uri) }

    suspend fun resolveWhenAvailable(content: ContentUri): Resolution.Settled =
        nowAndOnEveryLibraryChange().map { resolve(content) }.filterIsInstance<Resolution.Settled>().first()

    suspend fun savedCopyFacts(uri: Uri, poster: Size): SavedCopyFacts = withCancellationSignal { signal ->
        resolver.query(uri, SAVED_COPY_COLUMNS, null, signal).use { cursor ->
            val found = cursor?.takeIf(Cursor::moveToFirst)
            SavedCopyFacts(
                poster = readMedia { resolver.loadThumbnail(uri, poster, signal) }.orNull(),
                size = found?.size()?.let(::ByteSize),
                duration = found?.long(MediaStore.MediaColumns.DURATION)?.milliseconds,
            )
        }
    }

    private fun nowAndOnEveryLibraryChange(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(MediaStore.AUTHORITY_URI, true, observer)
        send(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    private suspend fun readStored(uri: Uri, row: MediaRow): Resolution =
        try {
            library.read(setOf(row)).singleOrNull()?.let(Resolution::Found) ?: readOpenable(uri)
        } catch (exception: LibraryReadException) {
            when (exception.failure) {
                LibraryFailure.ACCESS_DENIED -> readOpenable(uri)
                LibraryFailure.UNAVAILABLE -> Resolution.Unavailable
            }
        }

    private suspend fun readOpenable(uri: Uri): Resolution = withCancellationSignal { signal ->
        try {
            val type = resolver.getType(uri) ?: return@withCancellationSignal Resolution.Missing
            val media = MimeType.parse(type)?.takeIf { it.kind != null }
                ?: return@withCancellationSignal Resolution.NotMedia
            val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            resolver.query(uri, columns, null, signal).use { cursor ->
                val found = cursor?.takeIf(Cursor::moveToFirst)
                val name = found?.text(OpenableColumns.DISPLAY_NAME)
                Resolution.Found(OpenedContent(uri.toString(), name, media, found?.size()))
            }
        } catch (exception: SecurityException) {
            Resolution.Denied(exception)
        }
    }

    private fun Cursor.text(column: String): String? =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(this::getString)?.takeIf(String::isNotEmpty)

    private fun Cursor.long(column: String): Long? =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(this::getLong)

    private fun Cursor.size(): Long? = long(OpenableColumns.SIZE)?.takeIf { it >= 0 }
}
