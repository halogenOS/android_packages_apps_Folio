// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.photos

import androidx.exifinterface.media.ExifInterface
import org.halogenos.apps.folio.core.media.PixelSize

private val keptTags = listOf(
    ExifInterface.TAG_MAKE,
    ExifInterface.TAG_MODEL,
    ExifInterface.TAG_DATETIME_ORIGINAL,
    ExifInterface.TAG_DATETIME_DIGITIZED,
    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
    ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
    ExifInterface.TAG_F_NUMBER,
    ExifInterface.TAG_EXPOSURE_TIME,
    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
    ExifInterface.TAG_FOCAL_LENGTH,
    ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
    ExifInterface.TAG_IMAGE_DESCRIPTION,
    ExifInterface.TAG_COPYRIGHT,
    ExifInterface.TAG_ARTIST,
)

private val locationTagNames = listOf(
    ExifInterface.TAG_GPS_LATITUDE,
    ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_TIMESTAMP,
    ExifInterface.TAG_GPS_DATESTAMP,
)

enum class LocationTags(internal val tags: List<String>) {
    KEEP(locationTagNames),
    DROP(emptyList()),
}

fun copyPhotoMetadata(original: ExifInterface, edited: ExifInterface, size: PixelSize, location: LocationTags) {
    (keptTags + location.tags).forEach { tag -> original.getAttribute(tag)?.let { edited.setAttribute(tag, it) } }
    edited.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
    listOf(ExifInterface.TAG_IMAGE_WIDTH, ExifInterface.TAG_PIXEL_X_DIMENSION).forEach {
        edited.setAttribute(it, size.width.toString())
    }
    listOf(ExifInterface.TAG_IMAGE_LENGTH, ExifInterface.TAG_PIXEL_Y_DIMENSION).forEach {
        edited.setAttribute(it, size.height.toString())
    }
    edited.saveAttributes()
}
