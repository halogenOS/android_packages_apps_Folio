// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.view.Surface
import kotlin.time.Duration.Companion.microseconds
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.media.codec.CodecEvent
import org.halogenos.apps.folio.media.codec.CodecInbox

class DecodedFrame internal constructor(internal val buffer: Int, internal val presentationUs: Long) {
    val time: SourceTime get() = SourceTime(presentationUs)
}

sealed interface DecoderOutput {
    val surface: Surface?

    fun configure(format: MediaFormat) = Unit

    class Rendered(override val surface: Surface) : DecoderOutput

    sealed interface Unrendered : DecoderOutput {
        override val surface: Surface? get() = null
    }

    data object Images : Unrendered {
        override fun configure(format: MediaFormat) {
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatYUV420Flexible)
            format.setInteger(MediaFormat.KEY_ROTATION, 0)
        }
    }

    data object Buffers : Unrendered
}

class OutputFrameDecoder private constructor(
    private val track: VideoTrack,
    private val inbox: CodecInbox,
    private val started: StartedCodec,
    private val inputEnd: SourceTime?,
) : AutoCloseable {
    private val codec = started.codec
    private var fed = false
    private var decoded = false
    private var inputEnded = false

    val video: TrackFormat.Video = track.video

    val decoder: DeviceDecoder get() = started.decoder

    var ended = false
        private set

    var position: SourceTime? = null
        private set

    val canSeek: Boolean get() = !fed || decoded

    fun decodesOnTo(time: SourceTime, keyframe: SourceTime?): Boolean {
        val reached = position?.takeUnless { ended } ?: return false
        return reached < time && keyframe != null && keyframe <= reached
    }

    suspend fun seek(time: SourceTime) = seek(time.us)

    private suspend fun seek(timeUs: Long) {
        withContext(inbox.dispatcher) {
            check(canSeek) { "A decoder cannot seek before its first output" }
            reportingCodecFailures {
                if (fed) {
                    codec.flush()
                    inbox.restart()
                    codec.start()
                }
                track.extractor.seekTo(timeUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            inputEnded = false
            ended = false
            position = null
        }
    }

    internal suspend fun seekToSync(timeUs: Long): Boolean {
        seek(timeUs)
        return withContext(inbox.dispatcher) {
            val extractor = track.extractor
            extractor.sampleTrackIndex >= 0 && extractor.sampleTime == timeUs &&
                extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
        }
    }

    suspend fun next(valid: () -> Boolean): DecodedFrame? = withContext(inbox.dispatcher) {
        reportingCodecFailures {
            var frame: DecodedFrame? = null
            while (frame == null && !ended && valid()) {
                when (val event = inbox.events.receive()) {
                    is CodecEvent.Input -> feed(event.index)
                    is CodecEvent.Output -> frame = output(event)
                    is CodecEvent.FormatChanged -> Unit
                    is CodecEvent.Failed -> throw event.failure.asRunFailure()
                }
            }
            frame
        }
    }

    suspend fun render(frame: DecodedFrame, atUs: Long = frame.presentationUs) = withContext(inbox.dispatcher) {
        reportingCodecFailures { queueRendered(frame, atUs) }
    }

    internal suspend fun renderLast(frame: DecodedFrame) = withContext(inbox.dispatcher) {
        reportingCodecFailures {
            queueRendered(frame, frame.presentationUs)
            flushPastRenderedFrame()
        }
        ended = true
    }

    suspend fun <R> readImage(frame: DecodedFrame, read: (Image) -> R): R = withContext(inbox.dispatcher) {
        reportingCodecFailures {
            try {
                (codec.getOutputImage(frame.buffer) ?: throw DecodeFailure.WithoutImage(decoder)).use(read)
            } finally {
                codec.releaseOutputBuffer(frame.buffer, false)
            }
        }
    }

    internal suspend fun outputFormat(frame: DecodedFrame): MediaFormat = withContext(inbox.dispatcher) {
        reportingCodecFailures { codec.getOutputFormat(frame.buffer) }
    }

    suspend fun drop(frame: DecodedFrame) = withContext(inbox.dispatcher) {
        reportingCodecFailures { codec.releaseOutputBuffer(frame.buffer, false) }
    }

    suspend fun <R> untilRevoked(block: suspend () -> R): R? = started.untilRevoked(block)

    fun relet(priority: CodecPriority) = started.relet(priority)

    override fun close() {
        try {
            started.close()
        } finally {
            try {
                track.close()
            } finally {
                inbox.close()
            }
        }
    }

    private fun queueRendered(frame: DecodedFrame, atUs: Long) =
        codec.releaseOutputBuffer(frame.buffer, atUs.microseconds.inWholeNanoseconds)

    private fun flushPastRenderedFrame() =
        try {
            codec.flush()
        } catch (failure: MediaCodec.CodecException) {
            throw failure
        } catch (stopped: IllegalStateException) {
            throw DecodeFailure.WithoutImage(decoder, stopped)
        }

    private fun output(event: CodecEvent.Output): DecodedFrame? {
        decoded = true
        ended = event.ended
        if (!event.payload) {
            codec.releaseOutputBuffer(event.index, false)
            return null
        }
        if (event.presentationUs >= 0) position = SourceTime(event.presentationUs)
        return DecodedFrame(event.index, event.presentationUs)
    }

    private fun feed(buffer: Int) {
        val extractor = track.extractor
        if (inputEnded) return
        if (extractor.sampleTrackIndex < 0 || inputEnd != null && extractor.sampleTime >= inputEnd.us) {
            codec.queueInputBuffer(buffer, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputEnded = true
        } else {
            extractor.rejectEncryptedSample()
            val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(buffer)), 0)
            val partial = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0
            codec.queueInputBuffer(buffer, 0, size, extractor.sampleTime, if (partial) PARTIAL else 0)
            extractor.advance()
        }
        fed = true
    }

    companion object {
        private const val PARTIAL = MediaCodec.BUFFER_FLAG_PARTIAL_FRAME

        suspend fun open(
            context: Context,
            source: Uri,
            budget: CodecBudget,
            priority: CodecPriority,
            output: DecoderOutput,
        ): OutputFrameDecoder {
            val track = openOnIo { VideoTrack.open(context, source) }
            return open(track, budget, priority, output)
        }

        internal suspend fun open(
            track: VideoTrack,
            budget: CodecBudget,
            priority: CodecPriority,
            output: DecoderOutput,
            configuration: MediaFormat = track.format,
            candidate: DeviceDecoder? = null,
            inputEnd: SourceTime? = null,
        ): OutputFrameDecoder = track.closingOnIoAfterFailure {
            val inbox = CodecInbox("output-frame-decoder")
            inbox.closingOnIoAfterFailure {
                val configured = MediaFormat(configuration).apply {
                    setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 0)
                    output.configure(this)
                }
                val started = budget.openDecoder(priority, track.format, candidate) { codec ->
                    codec.setCallback(inbox.callback, inbox.handler)
                    codec.configure(configured, output.surface, null, 0)
                    codec.start()
                }
                OutputFrameDecoder(track, inbox, started, inputEnd)
            }
        }
    }
}
