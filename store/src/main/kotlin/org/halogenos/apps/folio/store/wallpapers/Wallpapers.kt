// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.wallpapers

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.library.version
import org.halogenos.apps.folio.store.memory.MemoryBudget
import org.halogenos.apps.folio.store.photos.PhotoBounds
import org.halogenos.apps.folio.store.photos.PhotoLoader
import org.halogenos.apps.folio.store.photos.PhotoVersion
import org.halogenos.apps.folio.store.reads.MediaRead

enum class WallpaperScreens(internal val flags: Int) {
    HOME(WallpaperManager.FLAG_SYSTEM),
    LOCK(WallpaperManager.FLAG_LOCK),
    BOTH(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
}

sealed interface WallpaperResult {
    data object Applied : WallpaperResult

    data object Refused : WallpaperResult

    data class Unreadable(val failure: MediaRead.Failure) : WallpaperResult

    data class Failed(val cause: IOException) : WallpaperResult
}

class Wallpapers(private val manager: WallpaperManager, private val photos: PhotoLoader, budget: MemoryBudget) {
    private val bounds = PhotoBounds(budget, largest = null)

    suspend fun apply(file: MediaFile, screens: WallpaperScreens): WallpaperResult =
        when (val photo = photos.load(PhotoVersion(file.version, bounds))) {
            is MediaRead.Read -> withContext(Dispatchers.IO) { set(photo.value, screens) }
            is MediaRead.Failure -> WallpaperResult.Unreadable(photo)
        }

    fun cropIntent(file: MediaFile): Intent? = try {
        manager.getCropAndSetWallpaperIntent(file.contentUri)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun set(photo: Bitmap, screens: WallpaperScreens): WallpaperResult = try {
        val id = manager.setBitmap(photo, null, false, screens.flags)
        if (id == 0) WallpaperResult.Refused else WallpaperResult.Applied
    } catch (cause: IOException) {
        WallpaperResult.Failed(cause)
    }
}
