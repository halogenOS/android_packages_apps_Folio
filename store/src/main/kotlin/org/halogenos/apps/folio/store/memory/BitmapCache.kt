// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.memory

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.util.LruCache

class BitmapCache<K : Any>(budget: MemoryBudget) {
    private val bitmaps = object : LruCache<K, Bitmap>(budget.bytes) {
        override fun sizeOf(key: K, value: Bitmap) = value.allocationByteCount
    }

    operator fun get(key: K): Bitmap? = bitmaps[key]

    internal fun keep(key: K, bitmap: Bitmap) {
        bitmap.prepareToDraw()
        bitmaps.put(key, bitmap)
    }

    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> bitmaps.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> bitmaps.trimToSize(bitmaps.maxSize() / 2)
        }
    }
}
