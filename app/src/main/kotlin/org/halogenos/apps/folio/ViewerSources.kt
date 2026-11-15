// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.store.library.version
import org.halogenos.apps.folio.store.memory.MemoryBudget
import org.halogenos.apps.folio.store.motion.MotionClips
import org.halogenos.apps.folio.store.photos.PhotoBounds
import org.halogenos.apps.folio.store.photos.PhotoCache
import org.halogenos.apps.folio.store.photos.PhotoVersion
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache
import org.halogenos.apps.folio.store.thumbnails.ThumbnailSide
import org.halogenos.apps.folio.store.thumbnails.ThumbnailVersion
import org.halogenos.apps.folio.store.wallpapers.WallpaperScreens
import org.halogenos.apps.folio.store.wallpapers.Wallpapers
import org.halogenos.apps.folio.viewer.MotionClipSource
import org.halogenos.apps.folio.viewer.StillBounds
import org.halogenos.apps.folio.viewer.StillSource
import org.halogenos.apps.folio.viewer.WallpaperSetter

internal class PhotoStills(private val photos: PhotoCache, private val budget: MemoryBudget) : StillSource {
    override fun cached(file: MediaFile, bounds: StillBounds) = photos.cached(versionOf(file, bounds))

    override suspend fun load(file: MediaFile, bounds: StillBounds) = photos.load(versionOf(file, bounds))

    private fun versionOf(file: MediaFile, bounds: StillBounds) =
        PhotoVersion(file.version, PhotoBounds(budget, largest = bounds.largestBitmap))
}

internal class PosterStills(private val thumbnails: ThumbnailCache) : StillSource {
    override fun cached(file: MediaFile, bounds: StillBounds) = thumbnails.cached(versionOf(file, bounds))

    override suspend fun load(file: MediaFile, bounds: StillBounds) = thumbnails.load(versionOf(file, bounds))

    private fun versionOf(file: MediaFile, bounds: StillBounds) =
        ThumbnailVersion.of(file, ThumbnailSide(bounds.viewport.longSide))
}

internal class MotionPhotoClips(private val clips: MotionClips) : MotionClipSource {
    override suspend fun hasClip(file: MediaFile) = clips.layoutOf(file) is MediaRead.Read

    override suspend fun clipOf(file: MediaFile) = clips.clipOf(file)
}

internal class SystemWallpapers(private val wallpapers: Wallpapers) : WallpaperSetter {
    override suspend fun apply(file: MediaFile, screens: WallpaperScreens) = wallpapers.apply(file, screens)

    override fun cropIntent(file: MediaFile) = wallpapers.cropIntent(file)
}
