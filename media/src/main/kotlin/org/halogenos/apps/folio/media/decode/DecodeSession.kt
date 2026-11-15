// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.util.concurrent.Executor
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.video.SourceTime

data class DecodeTarget(
    val time: SourceTime,
    val keyframe: SourceTime?,
    val presentation: Presentation = Presentation.EXACT,
)

enum class Rendered {
    NOTHING,
    KEYFRAME,
    TARGET,
}

internal class DecodeSession private constructor(
    val surface: Surface,
    private val track: VideoTrack,
    private val codec: MediaCodec,
) : AutoCloseable {
    private sealed interface CodecEvent {
        class Input(val buffer: Int) : CodecEvent

        class Output(val buffer: Int, val presentationUs: Long, val flags: Int, val size: Int) : CodecEvent

        class Failed(val failure: MediaCodec.CodecException) : CodecEvent
    }

    private class DecodedFrame(val buffer: Int, val presentationUs: Long)

    private val thread = HandlerThread("frame-decoder").apply { start() }
    private val handler = Handler(thread.looper)
    private val codecThread = Executor { check(handler.post(it)) { "The decoder thread has quit" } }
        .asCoroutineDispatcher()
    private var events = Channel<CodecEvent>(Channel.UNLIMITED)
    private var accepting = true
    private var fed = false
    private var decoded = false
    private var inputEnded = false
    private var ended = false

    var positionUs: Long? = null
        private set

    val awaitsFirstOutput: Boolean get() = fed && !decoded

    private val callback = object : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = deliver(CodecEvent.Input(index))

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) =
            deliver(CodecEvent.Output(index, info.presentationTimeUs, info.flags, info.size))

        override fun onError(codec: MediaCodec, failure: MediaCodec.CodecException) =
            events.trySend(CodecEvent.Failed(failure)).getOrThrow()

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) = Unit
    }

    fun decodesOnTo(target: DecodeTarget): Boolean {
        val reached = positionUs?.takeUnless { ended } ?: return false
        return reached < target.time.us && target.keyframe != null && target.keyframe.us <= reached
    }

    suspend fun render(
        target: DecodeTarget,
        timestampNs: Long,
        valid: () -> Boolean,
        showTarget: Boolean = true,
    ): Rendered {
        check(!awaitsFirstOutput) { "A decoder cannot seek before its first output" }
        return withContext(codecThread) {
            reportingCodecFailures {
                val continuing = decodesOnTo(target)
                if (!continuing) seek(target.keyframe ?: target.time)
                val keyframe = target.keyframe
                    .takeIf { !continuing && target.presentation == Presentation.KEYFRAME_FIRST }
                decodeUntil(target, keyframe, timestampNs, valid, showTarget)
            }
        }
    }

    override fun close() {
        try {
            codec.release()
        } finally {
            try {
                track.close()
            } finally {
                check(thread.quitSafely()) { "The decoder thread has quit already" }
            }
        }
    }

    private suspend fun decodeUntil(
        target: DecodeTarget,
        keyframe: SourceTime?,
        timestampNs: Long,
        valid: () -> Boolean,
        showTarget: Boolean,
    ): Rendered {
        while (valid()) {
            if (ended) throw DecodeFailure.EndedBeforeFrame()
            val frame = take(events.receive()) ?: continue
            val rendered = when (frame.presentationUs) {
                target.time.us -> if (valid()) Rendered.TARGET else Rendered.NOTHING
                keyframe?.us -> Rendered.KEYFRAME.takeIf { valid() }
                else -> null
            }
            val shows = rendered == Rendered.KEYFRAME || rendered == Rendered.TARGET && showTarget
            if (shows) {
                codec.releaseOutputBuffer(frame.buffer, timestampNs)
            } else {
                codec.releaseOutputBuffer(frame.buffer, false)
            }
            if (rendered != null) return rendered
        }
        return Rendered.NOTHING
    }

    private fun take(event: CodecEvent): DecodedFrame? = when (event) {
        is CodecEvent.Input -> {
            feed(event.buffer)
            null
        }
        is CodecEvent.Output -> output(event)
        is CodecEvent.Failed -> throw event.failure.asRunFailure()
    }

    private fun output(event: CodecEvent.Output): DecodedFrame? {
        decoded = true
        if (event.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
            codec.releaseOutputBuffer(event.buffer, false)
            return null
        }
        ended = event.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        if (ended && event.size == 0) {
            codec.releaseOutputBuffer(event.buffer, false)
            return null
        }
        positionUs = event.presentationUs
        return DecodedFrame(event.buffer, event.presentationUs)
    }

    private fun feed(buffer: Int) {
        val extractor = track.extractor
        if (inputEnded) return
        if (extractor.sampleTrackIndex < 0) {
            codec.queueInputBuffer(buffer, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputEnded = true
        } else {
            if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) throw DecodeFailure.Protected()
            val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(buffer)), 0)
            val partial = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0
            val flags = if (partial) MediaCodec.BUFFER_FLAG_PARTIAL_FRAME else 0
            codec.queueInputBuffer(buffer, 0, size, extractor.sampleTime, flags)
            extractor.advance()
        }
        fed = true
    }

    private fun seek(time: SourceTime) {
        if (fed) flush()
        track.extractor.seekTo(time.us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        inputEnded = false
        ended = false
        positionUs = null
    }

    private fun flush() {
        codec.flush()
        events = Channel(Channel.UNLIMITED)
        accepting = false
        check(handler.post { accepting = true }) { "The decoder thread has quit" }
        codec.start()
    }

    private fun deliver(event: CodecEvent) {
        if (accepting) events.trySend(event).getOrThrow()
    }

    private fun start() {
        try {
            codec.setCallback(callback, handler)
            codec.configure(track.format, surface, null, 0)
            codec.start()
        } catch (failure: IllegalArgumentException) {
            throw failure.asStartFailure()
        } catch (failure: MediaCodec.CodecException) {
            throw failure.asStartFailure()
        }
    }

    companion object {
        suspend fun open(context: Context, source: Uri, surface: Surface, codecs: FrameCodecs): DecodeSession {
            val track = VideoTrack.open(context, source)
            val codec = track.closingOnFailure {
                codecs.create(codecs.decoderFor(track.format) ?: throw DecodeFailure.Missing(track.mime))
            }
            val session = DecodeSession(surface, track, codec)
            return session.closingOnFailure { session.apply { start() } }
        }
    }
}

internal inline fun <R> AutoCloseable.closingOnFailure(block: () -> R): R {
    var succeeded = false
    try {
        return block().also { succeeded = true }
    } finally {
        if (!succeeded) close()
    }
}
