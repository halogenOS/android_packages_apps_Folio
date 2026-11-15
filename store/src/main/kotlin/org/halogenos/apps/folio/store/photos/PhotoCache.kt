// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.photos

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import org.halogenos.apps.folio.store.SharedLoads
import org.halogenos.apps.folio.store.memory.BitmapCache
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.reads.map

class PhotoCache(
    private val loader: PhotoLoader,
    private val bitmaps: BitmapCache<PhotoVersion>,
    scope: CoroutineScope,
) {
    private val loads = SharedLoads(scope, ::decode)

    fun cached(version: PhotoVersion): Bitmap? = bitmaps[version]

    suspend fun load(version: PhotoVersion): MediaRead<Bitmap> = cached(version)?.let { MediaRead.Read(it) }
        ?: loads.load(version)

    private suspend fun decode(version: PhotoVersion): MediaRead<Bitmap> =
        loader.load(version).map { photo -> photo.also { bitmaps.keep(version, it) } }
}
