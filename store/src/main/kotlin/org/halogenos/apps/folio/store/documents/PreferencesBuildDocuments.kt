// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.documents

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.halogenos.apps.folio.logging.warn

class PreferencesBuildDocuments(private val preferences: SharedPreferences, private val build: String) :
    BuildDocuments {
    private val scoping = Mutex()
    private var scoped = false

    override suspend fun <T : Any> read(document: BuildDocument<T>): T? = ofThisBuild {
        val text = preferences.getString(document.key, null) ?: return@ofThisBuild null
        try {
            Json.decodeFromString(document.serializer, text)
        } catch (unreadable: IllegalArgumentException) {
            this@PreferencesBuildDocuments.warn(
                "The stored ${document.name} is unreadable and reads as none",
                unreadable,
            )
            null
        }
    }

    override suspend fun <T : Any> write(document: BuildDocument<T>, value: T) = ofThisBuild {
        stored(preferences.edit().putString(document.key, Json.encodeToString(document.serializer, value)))
    }

    override suspend fun delete(document: BuildDocument<*>) = ofThisBuild {
        stored(preferences.edit().remove(document.key))
    }

    private suspend fun <R> ofThisBuild(block: () -> R): R = withContext(Dispatchers.IO) {
        scoping.withLock {
            if (!scoped) {
                if (preferences.getString(BUILD_KEY, null) != build) {
                    stored(preferences.edit().clear().putString(BUILD_KEY, build))
                }
                scoped = true
            }
            block()
        }
    }

    private val BuildDocument<*>.key: String get() = DOCUMENT_PREFIX + name

    private fun stored(edit: SharedPreferences.Editor) = check(edit.commit()) { "The build documents were not stored" }

    private companion object {
        const val BUILD_KEY = "build"
        const val DOCUMENT_PREFIX = "document:"
    }
}
