// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.details

import java.io.IOException
import kotlin.time.Duration

data class GeoPoint(val latitude: Double, val longitude: Double)

data class CameraFacts(
    val camera: String?,
    val aperture: Double?,
    val exposure: Duration?,
    val focalLengthMillimeters: Double?,
    val iso: Int?,
) {
    val isEmpty: Boolean get() = listOf(camera, aperture, exposure, focalLengthMillimeters, iso).all { it == null }
}

sealed interface PhotoDetails {
    data object NotAPhoto : PhotoDetails

    data class Unreadable(val cause: IOException) : PhotoDetails

    data class Denied(val cause: SecurityException) : PhotoDetails

    data object Unavailable : PhotoDetails

    data class Read(val camera: CameraFacts, val location: GeoPoint?, val description: String?) : PhotoDetails
}
