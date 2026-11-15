// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.thumbnails

import android.content.ContentResolver
import android.graphics.Bitmap
import android.util.Size
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.reads.readMedia
import org.halogenos.apps.folio.store.withCancellationSignal

class ContentThumbnails(private val resolver: ContentResolver) : ThumbnailLoader {
    override suspend fun load(version: ThumbnailVersion): MediaRead<Bitmap> = withCancellationSignal { signal ->
        readMedia { resolver.loadThumbnail(version.file.uri, Size(version.side.pixels, version.side.pixels), signal) }
    }
}
