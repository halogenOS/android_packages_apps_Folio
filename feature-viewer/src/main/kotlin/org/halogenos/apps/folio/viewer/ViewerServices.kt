// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.content.Intent
import android.graphics.Bitmap
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.store.positions.PlaybackPositions
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.settings.ViewerSettings
import org.halogenos.apps.folio.store.wallpapers.WallpaperResult
import org.halogenos.apps.folio.store.wallpapers.WallpaperScreens
import org.halogenos.apps.folio.ui.actions.MediaCommand

data class StillBounds(val viewport: PixelSize, val largestBitmap: PixelSize)

fun interface StillSource {
    suspend fun load(file: MediaFile, bounds: StillBounds): MediaRead<Bitmap>

    fun cached(file: MediaFile, bounds: StillBounds): Bitmap? = null
}

interface MotionClipSource {
    suspend fun hasClip(file: MediaFile): Boolean

    suspend fun clipOf(file: MediaFile): MediaRead<File>
}

interface WallpaperSetter {
    suspend fun apply(file: MediaFile, screens: WallpaperScreens): WallpaperResult

    fun cropIntent(file: MediaFile): Intent?
}

class ViewerServices(
    val photos: StillSource,
    val posters: StillSource,
    val motion: MotionClipSource,
    val settings: StateFlow<ViewerSettings>,
    val wallpapers: WallpaperSetter,
    val playbackPositions: PlaybackPositions,
)

class ViewerRequests(
    val onClose: () -> Unit,
    val onShown: (MediaFile) -> Unit,
    val onEdit: (MediaFile) -> Unit,
    val onCommand: (MediaCommand) -> Unit,
    val onInformation: (MediaFile) -> Unit,
    val access: AccessRequest,
    val onRequestAccess: () -> Unit,
)
