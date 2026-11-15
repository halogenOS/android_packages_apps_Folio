// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.thumbnails

import android.graphics.Bitmap
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import org.halogenos.apps.folio.store.SharedLoads
import org.halogenos.apps.folio.store.memory.BitmapCache
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.reads.map

fun interface ThumbnailLoader {
    suspend fun load(version: ThumbnailVersion): MediaRead<Bitmap>
}

class ThumbnailCache(
    private val loader: ThumbnailLoader,
    private val bitmaps: BitmapCache<ThumbnailVersion>,
    scope: CoroutineScope,
) {
    private val loads = SharedLoads(scope, ::decode)

    fun cached(version: ThumbnailVersion): Bitmap? = bitmaps[version]

    suspend fun load(version: ThumbnailVersion): MediaRead<Bitmap> =
        cached(version)?.let { MediaRead.Read(it) } ?: loads.load(version)

    private suspend fun decode(version: ThumbnailVersion): MediaRead<Bitmap> = loader.load(version).map { loaded ->
        val side = version.side.pixels
        val longSide = maxOf(loaded.width, loaded.height)
        val bitmap = if (longSide <= side) loaded else {
            val scale = side.toFloat() / longSide
            val width = (loaded.width * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(loaded, width, (loaded.height * scale).roundToInt().coerceAtLeast(1), true)
        }
        bitmaps.keep(version, bitmap)
        bitmap
    }
}
