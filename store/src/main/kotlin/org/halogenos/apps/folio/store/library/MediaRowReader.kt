// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.library

import android.database.CrossProcessCursor
import android.database.Cursor
import android.database.CursorWindow
import android.provider.MediaStore.Files.FileColumns
import android.provider.MediaStore.Images.ImageColumns
import android.provider.MediaStore.MediaColumns
import android.provider.MediaStore.Video.VideoColumns
import java.time.DateTimeException
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import org.halogenos.apps.folio.core.media.Album
import org.halogenos.apps.folio.core.media.CaptureDates
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.MediaRow
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize

internal class MediaRowReader(private val cursor: Cursor) {
    private fun column(name: String) = cursor.getColumnIndexOrThrow(name)

    private val id = column(MediaColumns._ID)
    private val mediaType = column(FileColumns.MEDIA_TYPE)
    private val volume = column(MediaColumns.VOLUME_NAME)
    private val name = column(MediaColumns.DISPLAY_NAME)
    private val mime = column(MediaColumns.MIME_TYPE)
    private val path = column(MediaColumns.RELATIVE_PATH)
    private val bucket = column(ImageColumns.BUCKET_ID)
    private val bucketName = column(ImageColumns.BUCKET_DISPLAY_NAME)
    private val taken = column(ImageColumns.DATE_TAKEN)
    private val added = column(MediaColumns.DATE_ADDED)
    private val modified = column(MediaColumns.DATE_MODIFIED)
    private val expires = column(MediaColumns.DATE_EXPIRES)
    private val bytes = column(MediaColumns.SIZE)
    private val width = column(MediaColumns.WIDTH)
    private val height = column(MediaColumns.HEIGHT)
    private val duration = column(VideoColumns.DURATION)
    private val favorite = column(MediaColumns.IS_FAVORITE)
    private val trashed = column(MediaColumns.IS_TRASHED)

    fun windows(): Sequence<List<MediaItem>> = sequence {
        var window: CursorWindow? = null
        var items = mutableListOf<MediaItem>()
        while (cursor.moveToNext()) {
            val current = (cursor as? CrossProcessCursor)?.window
            if (current !== window && items.isNotEmpty()) {
                yield(items)
                items = mutableListOf()
            }
            window = current
            read()?.let(items::add)
        }
        if (items.isNotEmpty()) yield(items)
    }

    private fun read(): MediaItem? {
        val kind = when (cursor.getInt(mediaType)) {
            FileColumns.MEDIA_TYPE_IMAGE -> MediaKind.IMAGE
            FileColumns.MEDIA_TYPE_VIDEO -> MediaKind.VIDEO
            else -> return null
        }
        val volumeName = text(volume)?.takeIf(String::isNotEmpty) ?: return null
        val row = long(id)?.takeIf { it > 0 }?.let(::MediaRow) ?: return null
        val relativePath = text(path)?.takeIf(String::isNotEmpty)
        return MediaItem(
            key = MediaKey(volumeName, kind, row),
            name = text(name)?.takeIf(String::isNotEmpty),
            type = text(mime)?.let(MimeType::parse)?.takeIf { it.kind == kind },
            album = album(volumeName, relativePath),
            relativePath = relativePath,
            dates = CaptureDates(
                taken = long(taken)?.let(::millisecondsOrNull),
                added = long(added)?.let(::secondsOrNull),
                modified = long(modified)?.let(::secondsOrNull),
            ),
            bytes = long(bytes)?.takeIf { it >= 0 },
            pixels = pixels(),
            duration = long(duration)?.takeIf { it > 0 }?.milliseconds,
            favorite = long(favorite) == 1L,
            trashed = long(trashed) == 1L,
            expires = long(expires)?.let(::secondsOrNull),
        )
    }

    private fun album(volumeName: String, relativePath: String?): Album? {
        val bucketId = text(bucket) ?: relativePath ?: return null
        val albumName = text(bucketName) ?: relativePath?.trimEnd('/')?.substringAfterLast('/')
        return albumName?.takeIf(String::isNotEmpty)?.let { Album(id = "$volumeName:$bucketId", name = it) }
    }

    private fun pixels(): PixelSize? {
        val width = long(width)?.takeIf { it in 1..Int.MAX_VALUE } ?: return null
        val height = long(height)?.takeIf { it in 1..Int.MAX_VALUE } ?: return null
        return PixelSize(width.toInt(), height.toInt())
    }

    private fun text(index: Int): String? = if (cursor.isNull(index)) null else cursor.getString(index)

    private fun long(index: Int): Long? = if (cursor.isNull(index)) null else cursor.getLong(index)

    companion object {
        val projection = arrayOf(
            MediaColumns._ID,
            FileColumns.MEDIA_TYPE,
            MediaColumns.VOLUME_NAME,
            MediaColumns.DISPLAY_NAME,
            MediaColumns.MIME_TYPE,
            MediaColumns.RELATIVE_PATH,
            ImageColumns.BUCKET_ID,
            ImageColumns.BUCKET_DISPLAY_NAME,
            ImageColumns.DATE_TAKEN,
            MediaColumns.DATE_ADDED,
            MediaColumns.DATE_MODIFIED,
            MediaColumns.DATE_EXPIRES,
            MediaColumns.SIZE,
            MediaColumns.WIDTH,
            MediaColumns.HEIGHT,
            VideoColumns.DURATION,
            MediaColumns.IS_FAVORITE,
            MediaColumns.IS_TRASHED,
        )
    }
}

private fun secondsOrNull(seconds: Long): Instant? =
    try {
        seconds.takeIf { it > 0 }?.let(Instant::ofEpochSecond)
    } catch (_: DateTimeException) {
        null
    }

private fun millisecondsOrNull(milliseconds: Long): Instant? =
    milliseconds.takeIf { it > 0 }?.let(Instant::ofEpochMilli)
