// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.positions

import android.content.ContentValues
import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.library.MediaChange
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.Resolution
import org.halogenos.apps.folio.store.library.of
import org.halogenos.apps.folio.store.library.toMediaRow

private const val SCHEMA_VERSION = 1
private const val TABLE = "positions"
private const val VIDEO = "video"
private const val POSITION_US = "position_us"
private const val MATCHES_VIDEO = "$VIDEO = ?"

private enum class PositionAccess(val failure: String) {
    READ("A playback position could not be read"),
    WRITE("A playback position could not be written"),
    REMOVE("A playback position could not be removed"),
    LIST("The remembered playback positions could not be listed"),
}

class PlaybackPositions(context: Context, databaseName: String) {
    private val database = PositionDatabase(context, databaseName)
    private val inOrder = Dispatchers.IO.limitedParallelism(1)

    suspend fun get(video: Uri): SourceTime? = stored(PositionAccess.READ) {
        query(TABLE, arrayOf(POSITION_US), MATCHES_VIDEO, video.arguments, null, null, null).use { cursor ->
            cursor.takeIf { it.moveToFirst() }?.getLong(0)?.takeIf { it >= 0 }?.let(::SourceTime)
        }
    }

    suspend fun save(video: Uri, position: SourceTime): Boolean =
        stored(PositionAccess.WRITE) { replaceOrThrow(TABLE, null, video.values(position)) } != null

    suspend fun forget(video: Uri): Boolean =
        stored(PositionAccess.REMOVE) { delete(TABLE, MATCHES_VIDEO, video.arguments) } != null

    suspend fun forgetVideosLeaving(changes: Flow<MediaChange>, resolver: MediaResolver) {
        changes.onStart { emit(MediaChange.Everything) }.collect { change ->
            videos().filter { change.covers(it) && it.leftLibrary(resolver) }.forEach { forget(it) }
        }
    }

    private suspend fun videos(): List<Uri> = stored(PositionAccess.LIST) {
        query(TABLE, arrayOf(VIDEO), null, null, null, null, null).use { cursor ->
            generateSequence { cursor.takeIf { it.moveToNext() }?.getString(0)?.let(Uri::parse) }.toList()
        }
    }.orEmpty()

    private suspend fun <T> stored(kind: PositionAccess, access: SQLiteDatabase.() -> T): T? =
        withContext(inOrder + NonCancellable) {
            try {
                database.writableDatabase.access()
            } catch (failure: SQLException) {
                this@PlaybackPositions.warn(kind.failure, failure)
                null
            }
        }

    private fun Uri.values(position: SourceTime) = ContentValues().apply {
        put(VIDEO, toString())
        put(POSITION_US, position.us)
    }

    private val Uri.arguments: Array<String> get() = arrayOf(toString())
}

private fun MediaChange.covers(video: Uri): Boolean = when (this) {
    MediaChange.Everything -> true
    is MediaChange.Rows -> video.toMediaRow() in rows
}

private suspend fun Uri.leftLibrary(resolver: MediaResolver): Boolean {
    val content = ContentUri.of(this) ?: return true
    return when (resolver.resolve(content)) {
        Resolution.Missing, Resolution.NotMedia -> true
        is Resolution.Found, is Resolution.Denied, Resolution.Unavailable -> false
    }
}

private class PositionDatabase(context: Context, name: String) : SQLiteOpenHelper(context, name, null, SCHEMA_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE $TABLE ($VIDEO TEXT NOT NULL PRIMARY KEY, $POSITION_US INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Schema version $oldVersion has no upgrade to $newVersion")
    }
}
