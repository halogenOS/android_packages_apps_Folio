// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.save

import java.io.Closeable
import java.io.File
import org.halogenos.apps.folio.core.media.PixelSize

internal interface SaveTarget : Closeable {
    val encoding: PhotoEncoding

    suspend fun commit(staged: File, size: PixelSize): SavedPhoto
}
