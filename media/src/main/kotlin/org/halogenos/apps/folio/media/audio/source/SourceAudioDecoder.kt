// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.source

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.net.Uri
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.halogenos.apps.folio.media.audio.framesBefore
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.audio.toDecodedPcmFormat
import org.halogenos.apps.folio.media.codec.CodecEvent
import org.halogenos.apps.folio.media.codec.CodecInbox
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.asRunFailure
import org.halogenos.apps.folio.media.decode.openExtractor
import org.halogenos.apps.folio.media.decode.rejectEncryptedSample
import org.halogenos.apps.folio.media.decode.releasingOnFailure

interface DecodedAudioOutput {
    val finished: Boolean get() = false

    fun open(format: DecodedPcmFormat)

    suspend fun append(buffer: ByteBuffer, window: SourceWindow)

    fun decodedThrough(timeUs: Long) = Unit
}

data class AudioDecodeRange(val start: SourceTime?, val end: SourceTime?)

sealed interface AudioDecodeOutcome {
    data class Decoded(val decoder: DeviceDecoder) : AudioDecodeOutcome

    data object LeaseRevoked : AudioDecodeOutcome
}

class SourceAudioDecoder(
    private val context: Context,
    private val uri: Uri,
    private val track: SourceAudioTrack,
    private val codecs: CodecBudget,
    private val priority: CodecPriority = CodecPriority.BACKGROUND,
    private val range: AudioDecodeRange = AudioDecodeRange(start = null, end = null),
) {
    suspend fun decode(output: DecodedAudioOutput): AudioDecodeOutcome {
        val extractor = withContext(Dispatchers.IO) { openSelectedTrack() }
        try {
            return CodecInbox("audio-decoder").use { inbox ->
                val format = track.decoderFormat
                codecs.openDecoder(priority, format) { codec ->
                    codec.setCallback(inbox.callback, inbox.handler)
                    codec.configure(format, null, null, 0)
                    codec.start()
                }.use { started ->
                    val trackRun = TrackRun(started.codec, extractor, output)
                    started.untilRevoked { trackRun.decode(inbox) }
                        ?.let { AudioDecodeOutcome.Decoded(started.decoder) }
                        ?: AudioDecodeOutcome.LeaseRevoked
                }
            }
        } finally {
            extractor.release()
        }
    }

    private fun openSelectedTrack(): MediaExtractor {
        val extractor = openExtractor(context, uri)
        extractor.releasingOnFailure {
            extractor.selectTrack(track.index)
            range.start?.let { extractor.seekTo(it.us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC) }
        }
        return extractor
    }

    private inner class TrackRun(
        private val codec: MediaCodec,
        private val extractor: MediaExtractor,
        private val output: DecodedAudioOutput,
    ) {
        private var pcm: SourcePcm? = null
        private var inputEnded = false
        private var ended = false

        suspend fun decode(inbox: CodecInbox) {
            while (!ended && !output.finished) {
                when (val event = inbox.events.receive()) {
                    is CodecEvent.Input -> feed(event.index)
                    is CodecEvent.Output -> deliver(event)
                    is CodecEvent.FormatChanged -> Unit
                    is CodecEvent.Failed -> throw event.failure.asRunFailure()
                }
            }
        }

        private fun feed(buffer: Int) {
            if (inputEnded) return
            if (extractor.sampleTrackIndex < 0) {
                codec.queueInputBuffer(buffer, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputEnded = true
                return
            }
            extractor.rejectEncryptedSample()
            val input = checkNotNull(codec.getInputBuffer(buffer)) { "The decoder gave no input buffer" }
            val size = extractor.readSampleData(input, 0)
            val packet = input.duplicate()
            packet.limit(size)
            packet.position(0)
            codec.queueInputBuffer(buffer, 0, size, track.packetTimeUs(extractor.sampleTime, packet), 0)
            extractor.advance()
        }

        private suspend fun deliver(event: CodecEvent.Output) {
            try {
                ended = event.ended
                if (event.payload) append(event)
            } finally {
                codec.releaseOutputBuffer(event.index, false)
            }
        }

        private suspend fun append(event: CodecEvent.Output) {
            val format = codec.getOutputFormat(event.index).toDecodedPcmFormat()
            val source = pcm ?: track.pcmOf(format).also {
                pcm = it
                output.open(format)
            }
            check(format == source.format) { "The audio format changed while decoding" }
            val rate = source.format.pcm.rate
            val decoded = source.window(event.offset, event.size, event.presentationUs)
            val window = decoded.copy(frames = rate.framesBefore(range.end, decoded.timeUs, decoded.frames))
            val decodedFrames = (event.size / source.format.bytesPerFrame).toLong()
            output.decodedThrough(event.presentationUs + rate.framesToUs(decodedFrames))
            val buffer = checkNotNull(codec.getOutputBuffer(event.index)) { "The decoder gave no output buffer" }
            if (window.frames > 0) output.append(buffer, window)
            val windowEnd = window.timeUs + rate.framesToUs(window.frames.toLong())
            if (range.end != null && windowEnd >= range.end.us) ended = true
        }
    }
}
