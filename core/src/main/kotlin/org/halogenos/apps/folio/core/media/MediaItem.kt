// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.media

import java.time.Instant
import kotlin.time.Duration
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class MediaRow(val id: Long) {
    init {
        require(id > 0) { "A media row has a positive id, not $id" }
    }
}

@Serializable
data class MediaKey(val volume: String, val kind: MediaKind, val row: MediaRow) {
    init {
        require(volume.isNotEmpty()) { "A media key names its volume" }
    }
}

data class FileRevision(val modified: Instant?, val bytes: Long?)

sealed interface MediaFile {
    val kind: MediaKind
    val name: String?
    val type: MimeType?
    val bytes: Long?
    val modified: Instant?
    val libraryItem: MediaItem?

    val revision: FileRevision get() = FileRevision(modified, bytes)
}

data class MediaItem(
    val key: MediaKey,
    override val name: String?,
    override val type: MimeType?,
    val album: Album?,
    val relativePath: String?,
    val dates: CaptureDates,
    override val bytes: Long?,
    val pixels: PixelSize?,
    val duration: Duration?,
    val favorite: Boolean,
    val trashed: Boolean,
    val expires: Instant?,
) : MediaFile {
    init {
        require(type == null || type.kind == key.kind) { "A ${key.kind} item cannot have the type ${type?.value}" }
        require(bytes == null || bytes >= 0) { "A file size cannot be negative: $bytes" }
    }

    override val kind: MediaKind get() = key.kind

    override val modified: Instant? get() = dates.modified

    override val libraryItem: MediaItem get() = this

    val captureTime: Instant? get() = dates.captureTime
}

data class OpenedContent(
    val uri: String,
    override val name: String?,
    override val type: MimeType,
    override val bytes: Long?,
) : MediaFile {
    override val kind: MediaKind = requireNotNull(type.kind) { "Opened content is a photo or video, not ${type.value}" }

    override val modified: Instant? get() = null

    override val libraryItem: MediaItem? get() = null
}

@Serializable
data class Album(val id: String, val name: String)
