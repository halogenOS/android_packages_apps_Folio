// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.thumbnails

@JvmInline
value class ThumbnailSide(val pixels: Int) {
    init {
        require(pixels > 0) { "A thumbnail covers at least one pixel" }
    }
}
