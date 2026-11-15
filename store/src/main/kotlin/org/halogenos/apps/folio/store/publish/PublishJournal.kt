// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.publish

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri

private const val DATABASE_NAME = "publishing.db"
private const val SCHEMA_VERSION = 1
private const val TABLE = "publishing"
private const val ID = "id"
private const val COLLECTION = "collection"
private const val DISPLAY_NAME = "display_name"
private const val RELATIVE_PATH = "relative_path"
private const val ROW = "row"
private const val WRITTEN = "written"
private const val MATCHES_ID = "$ID = ?"

internal data class PublishEntry(
    val id: Long,
    val collection: Uri,
    val displayName: String,
    val relativePath: String,
    val row: Uri?,
    val written: Boolean,
)

class PublishJournal(context: Context) {
    private val database = PublishDatabase(context)

    internal fun begin(collection: Uri, displayName: String, relativePath: String): PublishEntry {
        val values = ContentValues().apply {
            put(COLLECTION, collection.toString())
            put(DISPLAY_NAME, displayName)
            put(RELATIVE_PATH, relativePath)
            put(WRITTEN, false)
        }
        val id = database.writableDatabase.insertOrThrow(TABLE, null, values)
        return PublishEntry(id, collection, displayName, relativePath, row = null, written = false)
    }

    internal fun inserted(id: Long, row: Uri) = update(id, ContentValues().apply { put(ROW, row.toString()) })

    internal fun written(id: Long) = update(id, ContentValues().apply { put(WRITTEN, true) })

    internal fun finish(id: Long) {
        database.writableDatabase.delete(TABLE, MATCHES_ID, arrayOf(id.toString()))
    }

    internal fun entries(): List<PublishEntry> {
        val columns = arrayOf(ID, COLLECTION, DISPLAY_NAME, RELATIVE_PATH, ROW, WRITTEN)
        return database.readableDatabase.query(TABLE, columns, null, null, null, null, ID).use { cursor ->
            generateSequence { cursor.takeIf(Cursor::moveToNext)?.toEntry() }.toList()
        }
    }

    private fun update(id: Long, values: ContentValues) {
        check(database.writableDatabase.update(TABLE, values, MATCHES_ID, arrayOf(id.toString())) == 1) {
            "Publishing entry $id is missing from the journal"
        }
    }

    private fun Cursor.toEntry() = PublishEntry(
        id = getLong(0),
        collection = Uri.parse(getString(1)),
        displayName = getString(2),
        relativePath = getString(3),
        row = if (isNull(4)) null else Uri.parse(getString(4)),
        written = getInt(5) != 0,
    )
}

private class PublishDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, SCHEMA_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLE ($ID INTEGER PRIMARY KEY AUTOINCREMENT, $COLLECTION TEXT NOT NULL, " +
                "$DISPLAY_NAME TEXT NOT NULL, $RELATIVE_PATH TEXT NOT NULL, $ROW TEXT, $WRITTEN INTEGER NOT NULL)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Schema version $oldVersion has no upgrade to $newVersion")
    }
}
