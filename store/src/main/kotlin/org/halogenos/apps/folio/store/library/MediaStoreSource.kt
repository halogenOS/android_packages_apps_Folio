// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.library

import android.content.ContentResolver
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.provider.MediaStore.MediaColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.library.LibraryFailure
import org.halogenos.apps.folio.core.library.LibraryReadException
import org.halogenos.apps.folio.core.library.MediaChange
import org.halogenos.apps.folio.core.library.MediaSource
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.store.withCancellationSignal

private const val SQLITE_MAX_VARIABLE_NUMBER = 32_766

private class Selection(val clause: String, val arguments: List<String>) {
    infix fun and(other: Selection) = Selection("($clause) AND (${other.clause})", arguments + other.arguments)

    companion object {
        fun anyOf(column: String, values: List<Long>) =
            Selection("$column IN (${values.joinToString(",") { "?" }})", values.map(Long::toString))
    }
}

private val visualMedia = Selection.anyOf(
    FileColumns.MEDIA_TYPE,
    listOf(FileColumns.MEDIA_TYPE_IMAGE, FileColumns.MEDIA_TYPE_VIDEO).map(Int::toLong),
)

private val rowsPerQuery = SQLITE_MAX_VARIABLE_NUMBER - visualMedia.arguments.size

class MediaStoreSource(private val resolver: ContentResolver) : MediaSource {
    private val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

    override fun readAll(): Flow<List<MediaItem>> = flow {
        query(visualMedia).use { cursor -> MediaRowReader(cursor).windows().forEach { emit(it) } }
    }.flowOn(Dispatchers.IO)

    override suspend fun read(rows: Set<MediaRow>): List<MediaItem> = withContext(Dispatchers.IO) {
        rows.map(MediaRow::id).chunked(rowsPerQuery).flatMap { ids ->
            query(visualMedia and Selection.anyOf(MediaColumns._ID, ids)).use { cursor ->
                MediaRowReader(cursor).windows().flatten().toList()
            }
        }
    }

    override fun changes(): Flow<MediaChange> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean, uris: Collection<Uri>, flags: Int) {
                val rows = uris.map(Uri::toMediaRow)
                val change =
                    if (null in rows) MediaChange.Everything else MediaChange.Rows(rows.filterNotNull().toSet())
                trySend(change)
            }
        }
        resolver.registerContentObserver(MediaStore.AUTHORITY_URI, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.buffer(Channel.UNLIMITED)

    private suspend fun query(selection: Selection): Cursor {
        val arguments = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection.clause)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selection.arguments.toTypedArray())
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaColumns._ID))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        }
        return withCancellationSignal { signal ->
            try {
                resolver.query(files, MediaRowReader.projection, arguments, signal)
            } catch (exception: SecurityException) {
                throw LibraryReadException(LibraryFailure.ACCESS_DENIED, exception)
            }
        } ?: throw LibraryReadException(LibraryFailure.UNAVAILABLE)
    }
}
