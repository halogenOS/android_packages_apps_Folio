// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.motion

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.HexFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.viewer.MotionPhotoLayout
import org.halogenos.apps.folio.core.viewer.MotionPhotoOffsets
import org.halogenos.apps.folio.store.library.FileVersion
import org.halogenos.apps.folio.store.library.version
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.store.reads.UnsupportedContent
import org.halogenos.apps.folio.store.reads.readMedia

private const val CLIP_EXTENSION = "mp4"

class MotionClips(
    private val open: (Uri) -> ParcelFileDescriptor?,
    private val folder: File,
    private val cacheQuotaBytes: () -> Long,
) {
    suspend fun layoutOf(file: MediaFile): MediaRead<MotionPhotoLayout> = readPhoto(file) { descriptor ->
        descriptor.use(::layoutIn)
    }

    suspend fun clipOf(file: MediaFile): MediaRead<File> {
        val version = file.version
        return readPhoto(file) { descriptor -> extract(version, descriptor) }
    }

    private suspend fun <T : Any> readPhoto(file: MediaFile, read: (ParcelFileDescriptor) -> T?): MediaRead<T> {
        if (file.kind != MediaKind.IMAGE) return MediaRead.Missing
        val uri = file.version.uri
        return runInterruptible(Dispatchers.IO) { readMedia { open(uri)?.let(read) } }
    }

    private fun layoutIn(descriptor: ParcelFileDescriptor): MotionPhotoLayout? =
        ExifInterface(descriptor.fileDescriptor).getAttributeBytes(ExifInterface.TAG_XMP)?.let(::readMotionPhotoLayout)

    private fun extract(version: FileVersion, descriptor: ParcelFileDescriptor): File? {
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { photo ->
            val source = photo.channel
            val size = source.size()
            val clip = File(folder, "${cacheName(version, size)}.$CLIP_EXTENSION")
            if (clip.exists()) {
                clip.setLastModified(System.currentTimeMillis())
                return clip
            }
            val length = layoutIn(descriptor)?.clipOffsetFromEnd(size) ?: return null
            val start = size - length
            val header = ByteBuffer.allocate(Math.toIntExact(MotionPhotoOffsets.MIN_CLIP_BYTES))
            source.read(header, start)
            if (!MotionPhotoOffsets.isMp4Header(header.array().copyOf(header.position()), length)) {
                throw UnsupportedContent("The motion clip does not start with an MP4 header")
            }
            folder.mkdirs()
            val partial = File.createTempFile("clip", ".part", folder)
            try {
                partial.outputStream().channel.use { copy(source, start, length, it) }
                partial.requirePlayable()
                if (!partial.renameTo(clip)) throw IOException("The motion clip could not be moved into the cache")
            } finally {
                partial.delete()
            }
            trimTo(clip)
            return clip
        }
    }

    private fun copy(source: FileChannel, start: Long, length: Long, target: FileChannel) {
        var copied = 0L
        while (copied < length) {
            val moved = source.transferTo(start + copied, length - copied, target)
            if (moved <= 0) throw IOException("The motion clip ends before its declared length")
            copied += moved
        }
    }

    private fun trimTo(kept: File) {
        val quota = cacheQuotaBytes()
        val clips = folder.listFiles { file -> file.extension == CLIP_EXTENSION }.orEmpty()
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
        var total = 0L
        clips.forEach { clip ->
            total += clip.length()
            if (total > quota && clip != kept) clip.delete()
        }
    }

    private fun cacheName(version: FileVersion, size: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        DataOutputStream(DigestOutputStream(OutputStream.nullOutputStream(), digest)).use { fields ->
            fields.writeUTF(version.uri.toString())
            val modified = version.revision.modified
            fields.writeBoolean(modified != null)
            modified?.let { fields.writeLong(it.toEpochMilli()) }
            fields.writeLong(size)
        }
        return HexFormat.of().formatHex(digest.digest())
    }
}

private val playableFacts = listOf(
    MediaMetadataRetriever.METADATA_KEY_DURATION,
    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
)

private fun File.requirePlayable() {
    MediaMetadataRetriever().use { retriever ->
        try {
            retriever.setDataSource(path)
        } catch (exception: RuntimeException) {
            throw UnsupportedContent("The motion clip cannot be opened for playback", exception)
        }
        if (playableFacts.any { fact -> (retriever.extractMetadata(fact)?.toLongOrNull() ?: 0) <= 0 }) {
            throw UnsupportedContent("The motion clip has no playable video")
        }
    }
}
