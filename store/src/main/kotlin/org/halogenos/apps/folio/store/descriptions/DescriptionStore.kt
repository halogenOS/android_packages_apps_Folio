// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.descriptions

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.MediaKey

private const val DATABASE_NAME = "descriptions.db"
private const val SCHEMA_VERSION = 1
private const val TABLE = "descriptions"
private const val VOLUME = "volume"
private const val ROW = "row"
private const val TEXT = "text"
private const val MATCHES_KEY = "$VOLUME = ? AND $ROW = ?"

class DescriptionStore(context: Context) {
    private val database = DescriptionDatabase(context)

    suspend fun get(key: MediaKey): String? = withContext(Dispatchers.IO) {
        database.readableDatabase.query(TABLE, arrayOf(TEXT), MATCHES_KEY, key.arguments, null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    suspend fun save(key: MediaKey, text: String?) {
        withContext(Dispatchers.IO) {
            when (text) {
                null -> database.writableDatabase.delete(TABLE, MATCHES_KEY, key.arguments)
                else -> check(database.writableDatabase.replace(TABLE, null, key.values(text)) != -1L) {
                    "The description could not be written"
                }
            }
        }
    }

    private fun MediaKey.values(text: String) = ContentValues().apply {
        put(VOLUME, volume)
        put(ROW, row.id)
        put(TEXT, text)
    }

    private val MediaKey.arguments: Array<String> get() = arrayOf(volume, row.id.toString())
}

private class DescriptionDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, SCHEMA_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLE ($VOLUME TEXT NOT NULL, $ROW INTEGER NOT NULL, $TEXT TEXT NOT NULL, " +
                "PRIMARY KEY ($VOLUME, $ROW))",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Schema version $oldVersion has no upgrade to $newVersion")
    }
}
