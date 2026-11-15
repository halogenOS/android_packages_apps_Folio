// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.extensions.android.graphics

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.image.ArgbImage

val Bitmap.pixelSize: PixelSize get() = PixelSize(width, height)

fun ArgbImage.toBitmap(): Bitmap {
    val bitmap = createBitmap(width, height)
    val source = pixels.duplicate()
    val row = IntArray(width)
    for (y in 0 until height) {
        source.get(row)
        bitmap.setPixels(row, 0, width, 0, y, width, 1)
    }
    return bitmap
}
