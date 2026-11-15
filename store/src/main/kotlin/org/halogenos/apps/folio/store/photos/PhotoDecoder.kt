// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.photos

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.reads.map
import org.halogenos.apps.folio.store.reads.readMedia

fun interface PhotoLoader {
    suspend fun load(version: PhotoVersion): MediaRead<Bitmap>
}

data class DecodedPhoto(val bitmap: Bitmap, val fileSize: PixelSize)

class PhotoDecoder(private val resolver: ContentResolver) : PhotoLoader {
    override suspend fun load(version: PhotoVersion): MediaRead<Bitmap> = decode(version).map(DecodedPhoto::bitmap)

    suspend fun decode(version: PhotoVersion): MediaRead<DecodedPhoto> = withContext(Dispatchers.IO) {
        readMedia {
            var fileSize: PixelSize? = null
            val source = ImageDecoder.createSource(resolver, version.file.uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                val size = PixelSize(info.size.width, info.size.height).also { fileSize = it }
                val target = version.bounds.fit(size)
                decoder.setTargetSize(target.width, target.height)
            }
            DecodedPhoto(bitmap, checkNotNull(fileSize) { "ImageDecoder reads the header before the pixels" })
        }
    }
}
