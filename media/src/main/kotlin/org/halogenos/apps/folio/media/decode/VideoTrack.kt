// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples

private const val QUARTER_TURN_DEGREES = 90
private const val HALF_TURN_DEGREES = 180

class IndexedVideo internal constructor(
    val frames: FrameIndex,
    val size: PixelSize?,
    val end: SourceTime,
    private val decoder: DeviceDecoder?,
    private val mime: String?,
) {
    fun requireDecoder(): DeviceDecoder = decoder ?: throw DecodeFailure.Missing(mime)
}

class VideoTrack private constructor(
    internal val extractor: MediaExtractor,
    internal val format: MediaFormat,
) : AutoCloseable {
    internal val mime: String? get() = format.getString(MediaFormat.KEY_MIME)

    val duration: MediaDuration?
        get() = format.longOrNull(MediaFormat.KEY_DURATION)?.takeIf { it > 0 }?.let(::MediaDuration)

    val displaySize: PixelSize?
        get() {
            val width = format.intOrNull(MediaFormat.KEY_WIDTH)?.takeIf { it > 0 } ?: return null
            val height = format.intOrNull(MediaFormat.KEY_HEIGHT)?.takeIf { it > 0 } ?: return null
            val coded = PixelSize(width, height)
            val turns = format.intOrNull(MediaFormat.KEY_ROTATION) ?: 0
            return if (turns % HALF_TURN_DEGREES == QUARTER_TURN_DEGREES) coded.transposed else coded
        }

    suspend fun index(codecs: FrameCodecs): IndexedVideo {
        val frames = readFrames()
        val end = duration?.let { SourceTime.START + it } ?: frames.last.time
        return IndexedVideo(frames, displaySize, end, codecs.decoderFor(format), mime)
    }

    private suspend fun readFrames(): FrameIndex {
        val samples = TrackSamples.Builder()
        while (extractor.sampleTrackIndex >= 0) {
            currentCoroutineContext().ensureActive()
            samples.add(
                extractor.sampleTime,
                Math.toIntExact(extractor.sampleSize),
                sync = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0,
            )
            extractor.advance()
        }
        val read = samples.build()
        return FrameIndex.of(
            read.times.toLongArray(),
            presentationEnd = duration?.let { SourceTime.START + it },
            syncTimes = read.syncTimes.toLongArray(),
        )
    }

    override fun close() = extractor.release()

    companion object {
        fun open(context: Context, source: Uri): VideoTrack = open(context, source) { firstVideoTrack() }

        internal fun open(context: Context, source: Uri, choose: MediaExtractor.() -> Int): VideoTrack {
            val extractor = openExtractor(context, source)
            return extractor.releasingOnFailure {
                val track = extractor.choose()
                extractor.selectTrack(track)
                VideoTrack(extractor, extractor.getTrackFormat(track))
            }
        }
    }
}
