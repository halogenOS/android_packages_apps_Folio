// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlinx.coroutines.flow.Flow
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaRow

sealed interface MediaChange {
    operator fun plus(other: MediaChange): MediaChange

    data object Everything : MediaChange {
        override fun plus(other: MediaChange) = this
    }

    data class Rows(val rows: Set<MediaRow>) : MediaChange {
        override fun plus(other: MediaChange) = when (other) {
            Everything -> other
            is Rows -> Rows(rows + other.rows)
        }
    }
}

enum class LibraryFailure {
    ACCESS_DENIED,
    UNAVAILABLE,
}

class LibraryReadException(val failure: LibraryFailure, cause: Throwable? = null) : Exception(failure.name, cause)

interface MediaSource {
    fun readAll(): Flow<List<MediaItem>>

    suspend fun read(rows: Set<MediaRow>): List<MediaItem>

    fun changes(): Flow<MediaChange>
}
