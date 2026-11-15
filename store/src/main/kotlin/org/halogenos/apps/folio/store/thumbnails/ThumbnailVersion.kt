// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.thumbnails

import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.store.library.FileVersion
import org.halogenos.apps.folio.store.library.version

data class ThumbnailVersion private constructor(val file: FileVersion, val side: ThumbnailSide) {
    companion object {
        fun of(file: MediaFile, side: ThumbnailSide) = ThumbnailVersion(file.version, side)
    }
}
