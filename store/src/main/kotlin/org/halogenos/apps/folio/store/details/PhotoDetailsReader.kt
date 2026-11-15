// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.details

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.withCancellationSignal

class PhotoDetailsReader(private val context: Context) {
    suspend fun read(file: MediaFile): PhotoDetails {
        if (file.kind != MediaKind.IMAGE) return PhotoDetails.NotAPhoto
        val locationGranted = context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val withLocation = file is MediaItem && locationGranted
        val uri = if (withLocation) MediaStore.setRequireOriginal(file.contentUri) else file.contentUri
        return withCancellationSignal { signal ->
            try {
                context.contentResolver.openFileDescriptor(uri, "r", signal)?.use { descriptor ->
                    ExifInterface(descriptor.fileDescriptor).details(withLocation)
                } ?: PhotoDetails.Unavailable
            } catch (exception: IOException) {
                PhotoDetails.Unreadable(exception)
            } catch (exception: SecurityException) {
                PhotoDetails.Denied(exception)
            }
        }
    }

    private fun ExifInterface.details(withLocation: Boolean) = PhotoDetails.Read(
        camera = CameraFacts(
            camera = listOfNotNull(text(ExifInterface.TAG_MAKE), text(ExifInterface.TAG_MODEL)).distinct()
                .joinToString(" ").ifEmpty { null },
            aperture = number(ExifInterface.TAG_F_NUMBER),
            exposure = number(ExifInterface.TAG_EXPOSURE_TIME)?.seconds,
            focalLengthMillimeters = number(ExifInterface.TAG_FOCAL_LENGTH),
            iso = number(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.toInt(),
        ),
        location = latLong?.takeIf { withLocation }?.let { (latitude, longitude) -> GeoPoint(latitude, longitude) },
        description = text(ExifInterface.TAG_IMAGE_DESCRIPTION),
    )

    private fun ExifInterface.text(tag: String): String? = getAttribute(tag)?.trim()?.ifEmpty { null }

    private fun ExifInterface.number(tag: String): Double? =
        getAttributeDouble(tag, Double.NaN).takeIf { it.isFinite() && it > 0 }
}
