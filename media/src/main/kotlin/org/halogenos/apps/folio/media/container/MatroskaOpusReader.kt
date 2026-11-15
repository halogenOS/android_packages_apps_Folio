// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.media.codec.OPUS_CODEC_DELAY_KEY
import org.halogenos.apps.folio.media.codec.OPUS_HEADER_KEY
import org.halogenos.apps.folio.media.container.matroska.MatroskaOpusEnd
import org.halogenos.apps.folio.media.container.matroska.MatroskaOpusScan
import org.halogenos.apps.folio.media.container.matroska.OpusTrackIdentity
import org.halogenos.apps.folio.media.container.matroska.PacketIdentity
import org.halogenos.apps.folio.media.decode.readingSource
import org.halogenos.apps.folio.media.decode.withExtractor

private const val SOURCE_READ_MODE = "r"
private const val UNREADABLE_SAMPLE_FLAGS =
    MediaExtractor.SAMPLE_FLAG_ENCRYPTED or MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME

object MatroskaOpusReader {
    suspend fun read(context: Context, source: Uri, track: Int): MatroskaOpusEnd = withContext(Dispatchers.IO) {
        val expected = platformIdentity(context, source, track)
        val asset = readingSource { context.contentResolver.openAssetFileDescriptor(source, SOURCE_READ_MODE) }
        checkNotNull(asset) { "The provider gave no file for the source" }.use { opened ->
            readingSource { opened.createInputStream() }.use { stream ->
                readingSource { MatroskaOpusScan.scan(stream) }.endOf(expected)
            }
        }
    }

    fun codecDelayNs(format: MediaFormat): Long {
        val delay = checkNotNull(format.getByteBuffer(OPUS_CODEC_DELAY_KEY)) { "An Opus track declares its delay" }
        require(delay.remaining() == Long.SIZE_BYTES) { "An Opus codec delay is one 64-bit count" }
        return delay.duplicate().order(ByteOrder.nativeOrder()).long.also {
            require(it >= 0) { "An Opus codec delay is never negative" }
        }
    }

    private suspend fun platformIdentity(context: Context, source: Uri, track: Int): OpusTrackIdentity =
        withExtractor(context, source) { extractor ->
            val format = extractor.getTrackFormat(track)
            require(format.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_OPUS) { "No Opus track" }
            val header = checkNotNull(format.getByteBuffer(OPUS_HEADER_KEY)) { "An Opus track carries its header" }
            val identity = PacketIdentity()
            extractor.selectTrack(track)
            while (extractor.sampleTrackIndex >= 0) {
                currentCoroutineContext().ensureActive()
                require(extractor.sampleFlags and UNREADABLE_SAMPLE_FLAGS == 0) { "Encrypted or partial Opus packet" }
                val size = extractor.sampleSize
                require(size in 1..Int.MAX_VALUE.toLong()) { "An Opus packet of $size bytes" }
                val packet = ByteArray(size.toInt())
                val read = readingSource { extractor.readSampleData(ByteBuffer.wrap(packet), 0) }
                require(read == packet.size) { "An Opus packet was read in part" }
                identity.append(extractor.sampleTime, packet)
                extractor.advance()
            }
            require(identity.count > 0) { "The Opus track holds no packet" }
            OpusTrackIdentity(header.toByteArray(), codecDelayNs(format), identity.count, identity.finish())
        }
}

private fun ByteBuffer.toByteArray(): ByteArray {
    val copy = duplicate()
    return ByteArray(copy.remaining()).also { copy.get(it) }
}
