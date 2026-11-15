// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import java.time.Instant
import org.halogenos.apps.folio.core.media.Album
import org.halogenos.apps.folio.core.media.CaptureDates
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.media.MimeType

fun testItem(
    id: Int,
    type: String = "image/jpeg",
    album: String = "Camera",
    takenSecond: Long = id.toLong(),
    favorite: Boolean = false,
    trashed: Boolean = false,
): MediaItem {
    val mime = MimeType(type)
    val taken = Instant.ofEpochSecond(takenSecond)
    return MediaItem(
        key = MediaKey("external_primary", requireNotNull(mime.kind), MediaRow(id.toLong())),
        name = "item-$id.${mime.subtype}",
        type = mime,
        album = Album(id = "external:$album", name = album),
        relativePath = "DCIM/$album/",
        dates = CaptureDates(taken = taken, added = null, modified = taken),
        bytes = 1_000,
        pixels = null,
        duration = null,
        favorite = favorite,
        trashed = trashed,
        expires = null,
    )
}
