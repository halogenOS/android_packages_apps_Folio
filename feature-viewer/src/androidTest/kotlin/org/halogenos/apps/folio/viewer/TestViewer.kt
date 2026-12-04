// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewConfiguration
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.media.CaptureDates
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.positions.PlaybackPositions
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.settings.ViewerSettings
import org.halogenos.apps.folio.store.wallpapers.WallpaperResult
import org.halogenos.apps.folio.store.wallpapers.WallpaperScreens
import org.junit.rules.ExternalResource

val targetContext: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

val MediaItem.fileName: String get() = requireNotNull(name)

internal val noSteps = FileSteps(AccessRequest.ASK, onRequestAccess = {}, onOpenWith = {})

internal val zoomOnlyTaps = PageTaps(edgeStep = { null }, onStep = {}, onToggle = {})

fun testPhoto(index: Int, name: String, size: PixelSize? = null): MediaItem {
    val taken = Instant.ofEpochSecond(index.toLong())
    return MediaItem(
        key = MediaKey("external_primary", MediaKind.IMAGE, MediaRow(index + 1L)),
        name = name,
        type = MimeType("image/png"),
        album = null,
        relativePath = "Pictures/",
        dates = CaptureDates(taken = taken, added = null, modified = taken),
        bytes = 1,
        pixels = size,
        duration = null,
        favorite = false,
        trashed = false,
        expires = null,
    )
}

fun testVideo(index: Int, name: String, duration: Duration): MediaItem {
    val taken = Instant.ofEpochSecond(index.toLong())
    return MediaItem(
        key = MediaKey("external_primary", MediaKind.VIDEO, MediaRow(index + 1L)),
        name = name,
        type = MimeType("video/mp4"),
        album = null,
        relativePath = "Movies/",
        dates = CaptureDates(taken = taken, added = null, modified = taken),
        bytes = 1,
        pixels = null,
        duration = duration,
        favorite = false,
        trashed = false,
        expires = null,
    )
}

fun solid(width: Int, height: Int, color: Int): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

fun viewerServices(
    photos: Map<Uri, Bitmap>,
    positions: PlaybackPositions,
    settings: ViewerSettings = ViewerSettings(),
) = ViewerServices(
    photos = StillSource { file, _ -> photos[file.contentUri]?.let { MediaRead.Read(it) } ?: MediaRead.Missing },
    posters = StillSource { _, _ -> MediaRead.Missing },
    motion = NoMotionClips,
    settings = MutableStateFlow(settings),
    wallpapers = NoWallpapers,
    playbackPositions = positions,
)

class TestPositions : ExternalResource() {
    private val name = "playback-positions-${UUID.randomUUID()}.db"

    val store = reopen()

    fun reopen() = PlaybackPositions(targetContext, name)

    override fun after() {
        targetContext.deleteDatabase(name)
    }
}

object NoMotionClips : MotionClipSource {
    override suspend fun hasClip(file: MediaFile) = false

    override suspend fun clipOf(file: MediaFile): MediaRead<File> = MediaRead.Missing
}

object NoWallpapers : WallpaperSetter {
    override suspend fun apply(file: MediaFile, screens: WallpaperScreens): WallpaperResult =
        WallpaperResult.Unreadable(MediaRead.Missing)

    override fun cropIntent(file: MediaFile): Intent? = null
}

fun SemanticsNodeInteraction.centerPixel(): Int {
    val pixels = captureToImage().toPixelMap()
    return pixels[pixels.width / 2, pixels.height / 2].toArgb()
}

val longPressMillis: Long get() = ViewConfiguration.getLongPressTimeout().toLong()

fun fixtureClip(name: String): File =
    File.createTempFile("clip", name, targetContext.cacheDir).also { file ->
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { clip ->
            file.outputStream().use { clip.copyTo(it) }
        }
    }
