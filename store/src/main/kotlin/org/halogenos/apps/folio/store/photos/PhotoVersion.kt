// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.photos

import kotlin.math.sqrt
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.store.library.FileVersion
import org.halogenos.apps.folio.store.memory.MemoryBudget

private const val ARGB_8888_BYTES_PER_PIXEL = 4

data class PhotoBounds(val budget: MemoryBudget, val largest: PixelSize?) {
    fun fit(source: PixelSize): PixelSize {
        val affordable = sqrt(budget.bytes.toDouble() / ARGB_8888_BYTES_PER_PIXEL / source.pixels)
        val drawable = largest?.let { minOf(it.width.toDouble() / source.width, it.height.toDouble() / source.height) }
        val scale = listOfNotNull(affordable, drawable).min()
        return source.scaledToFit((source.longSide * scale).toInt().coerceAtLeast(1))
    }
}

data class PhotoVersion(val file: FileVersion, val bounds: PhotoBounds)
