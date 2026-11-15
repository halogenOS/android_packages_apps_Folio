// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.library

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.media.OpenedContent

fun ContentUri.Companion.of(uri: Uri): ContentUri? =
    uri.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }?.let { ContentUri(it.toString()) }

fun ContentUri.toUri(): Uri = Uri.parse(text)

val MediaKey.contentUri: Uri
    get() = ContentUris.withAppendedId(
        when (kind) {
            MediaKind.IMAGE -> MediaStore.Images.Media.getContentUri(volume)
            MediaKind.VIDEO -> MediaStore.Video.Media.getContentUri(volume)
        },
        row.id,
    )

val MediaFile.contentUri: Uri
    get() = when (this) {
        is MediaItem -> key.contentUri
        is OpenedContent -> Uri.parse(uri)
    }

internal fun Uri.toMediaRow(): MediaRow? {
    val volume = pathSegments.firstOrNull()?.takeIf { authority == MediaStore.AUTHORITY } ?: return null
    val id = lastPathSegment?.toLongOrNull()?.takeIf { it > 0 } ?: return null
    return MediaRow(id).takeIf { itemCollections(volume).any { ContentUris.withAppendedId(it, id) == this } }
}

private fun itemCollections(volume: String) = listOf(
    MediaStore.Images.Media.getContentUri(volume),
    MediaStore.Video.Media.getContentUri(volume),
    MediaStore.Files.getContentUri(volume),
)
