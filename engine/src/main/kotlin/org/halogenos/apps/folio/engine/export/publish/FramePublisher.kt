// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.publish

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.store.publish.MediaStorePublisher
import org.halogenos.apps.folio.store.publish.PublishRequest
import org.halogenos.apps.folio.store.publish.PublishResult
import org.halogenos.apps.folio.store.publish.publishStem

private const val STAGED_PREFIX = "frame-"
private const val JPEG_QUALITY = 95
private const val JPEG_EXTENSION = "jpg"
private val JPEG = MimeType("image/jpeg")

class FramePublisher(private val publisher: MediaStorePublisher, private val staging: File) {
    suspend fun publish(source: MediaFile, frame: Bitmap, time: SourceTime): SavedMedia =
        withContext(Dispatchers.IO) {
            val taken = frameTaken(source.libraryItem?.dates?.taken, time)
            val staged = File.createTempFile(STAGED_PREFIX, ".$JPEG_EXTENSION", staging)
            try {
                staged.writeJpeg(frame, taken?.toExifDate())
                val request = PublishRequest.Image(
                    stem = source.publishStem(frameSuffix(time)),
                    originalFolder = source.libraryItem?.relativePath,
                    type = JPEG,
                    extension = JPEG_EXTENSION,
                    size = PixelSize(frame.width, frame.height),
                    taken = taken,
                )
                val published = publisher.publish(request) { output -> staged.inputStream().use { it.copyTo(output) } }
                when (published) {
                    is PublishResult.Published -> SavedMedia(published.uri.toString(), request.type)
                    is PublishResult.Failed -> throw published.cause
                }
            } finally {
                staged.delete()
            }
        }
}

private fun File.writeJpeg(frame: Bitmap, date: ExifDate?) {
    outputStream().use { output ->
        if (!frame.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
            throw IOException("The frame was not encoded as JPEG")
        }
    }
    ExifInterface(this).apply {
        setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        date?.let {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, it.dateTime)
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, it.offset)
            setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, it.subsecond)
        }
        saveAttributes()
    }
}
