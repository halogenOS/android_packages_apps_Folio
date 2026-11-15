// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.graphics.Bitmap
import androidx.core.graphics.scale
import java.util.concurrent.ConcurrentHashMap
import org.halogenos.apps.folio.photoeditor.extensions.android.graphics.pixelSize

class PreviewCopies(private val photo: Bitmap) {
    private val copies = ConcurrentHashMap<Int, Bitmap>()

    fun fitting(longSide: Int): Bitmap = copies.getOrPut(longSide) {
        val size = photo.pixelSize.scaledToFit(longSide)
        if (size == photo.pixelSize) photo else photo.scale(size.width, size.height)
    }

    fun trim() = copies.clear()
}
