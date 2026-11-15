// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.extensions.android.graphics

import android.graphics.Bitmap
import org.halogenos.apps.folio.dsp.image.ArgbImage

fun Bitmap.toArgbImage(): ArgbImage {
    val image = ArgbImage(width, height)
    val target = image.pixels.duplicate()
    val row = IntArray(width)
    for (y in 0 until height) {
        getPixels(row, 0, width, 0, y, width, 1)
        target.put(row)
    }
    return image
}
