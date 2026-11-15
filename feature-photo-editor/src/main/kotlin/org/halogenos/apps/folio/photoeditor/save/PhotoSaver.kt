// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.save

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.PorterDuff
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.PhotoPipeline
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.photoeditor.extensions.android.graphics.pixelSize
import org.halogenos.apps.folio.photoeditor.render.edited
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.memory.unusedHeapBytes
import org.halogenos.apps.folio.store.photos.LocationTags
import org.halogenos.apps.folio.store.photos.copyPhotoMetadata
import org.halogenos.apps.folio.store.publish.MediaStorePublisher

private const val STAGED_PREFIX = "edited-"

class PhotoSaver(
    private val resolver: ContentResolver,
    private val publisher: MediaStorePublisher,
    private val staging: File,
) {
    suspend fun save(
        source: MediaFile,
        recipe: PhotoRecipe,
        destination: SaveDestination,
        location: LocationTags,
    ): SaveResult = withContext(Dispatchers.IO) {
        try {
            val saved = open(source, destination).use { write(source, recipe, it, location) }
            SaveResult.Saved(saved)
        } catch (failure: SaveException) {
            SaveResult.Failed(failure.failure, failure.cause)
        }
    }

    private fun open(source: MediaFile, destination: SaveDestination): SaveTarget =
        when (destination) {
            SaveDestination.LibraryCopy -> LibraryCopy(publisher, source)
            is SaveDestination.Requested ->
                RequestedOutput.open(resolver, source.contentUri, source.type, destination.output)
        }

    private suspend fun write(
        source: MediaFile,
        recipe: PhotoRecipe,
        target: SaveTarget,
        location: LocationTags,
    ): SavedPhoto {
        val edited = decodeWithinHeap(source, recipe).edited(recipe)
        if (!target.encoding.alpha) Canvas(edited).drawColor(Color.WHITE, PorterDuff.Mode.DST_OVER)
        val staged = failingAs(SaveFailure.NOT_WRITTEN) { File.createTempFile(STAGED_PREFIX, null, staging) }
        try {
            failingAs(SaveFailure.NOT_WRITTEN) {
                staged.outputStream().use { stream ->
                    if (!edited.compress(target.encoding.format, target.encoding.quality, stream)) {
                        throw SaveException(SaveFailure.NOT_WRITTEN)
                    }
                }
            }
            val original = providerCall(SaveFailure.UNREADABLE_SOURCE) {
                resolver.openInputStream(source.contentUri)?.use(::ExifInterface)
            } ?: throw SaveException(SaveFailure.UNREADABLE_SOURCE)
            failingAs(SaveFailure.NOT_WRITTEN) {
                copyPhotoMetadata(original, ExifInterface(staged), edited.pixelSize, location)
            }
            return withContext(NonCancellable) { target.commit(staged, edited.pixelSize) }
        } finally {
            staged.delete()
        }
    }

    private fun decodeWithinHeap(source: MediaFile, recipe: PhotoRecipe): Bitmap =
        providerCall(SaveFailure.UNREADABLE_SOURCE) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source.contentUri)) { decoder, info, _ ->
                val size = PixelSize(info.size.width, info.size.height)
                if (PhotoPipeline.heapBytes(recipe, size) > unusedHeapBytes()) {
                    throw SaveException(SaveFailure.TOO_LARGE)
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        }
}
