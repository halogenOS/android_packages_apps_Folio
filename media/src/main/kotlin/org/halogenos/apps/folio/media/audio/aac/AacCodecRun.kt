// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import android.media.MediaCodec
import android.media.MediaFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.codec.CodecEvent
import org.halogenos.apps.folio.media.codec.CodecInbox

internal class AacCodecRun private constructor(
    private val setup: AacEncoderSetup,
    private val codec: MediaCodec,
    private val inbox: CodecInbox,
) : AutoCloseable {
    private val freeInputs = ArrayDeque<Int>()
    private var ended = false

    var outputFormat: MediaFormat? = null
        private set

    var queuedFrames = 0L
        private set

    val encoderName: String get() = codec.canonicalName

    val encodedFormat: MediaFormat get() = codec.outputFormat

    suspend fun queue(samples: ShortArray, output: AacPacketSink) {
        val channels = setup.pcm.channels.value
        var first = 0
        while (first < samples.size) {
            val index = nextInput(output)
            val input = checkNotNull(codec.getInputBuffer(index)) { "The encoder gave no input buffer" }
                .order(ByteOrder.nativeOrder())
            input.clear()
            val frames = minOf((samples.size - first) / channels, input.remaining() / (channels * Short.SIZE_BYTES))
            check(frames > 0) { "The encoder input buffer holds no frame" }
            val count = frames * channels
            input.asShortBuffer().put(samples, first, count)
            codec.queueInputBuffer(index, 0, count * Short.SIZE_BYTES, queuedTimeUs(), 0)
            queuedFrames += frames
            first += count
        }
    }

    suspend fun end(output: AacPacketSink) {
        codec.queueInputBuffer(nextInput(output), 0, 0, queuedTimeUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        while (!ended) handle(inbox.events.receive(), output)
    }

    override fun close() {
        try {
            codec.release()
        } finally {
            inbox.close()
        }
    }

    private fun queuedTimeUs(): Long = setup.pcm.rate.framesToUs(queuedFrames)

    private suspend fun nextInput(output: AacPacketSink): Int {
        while (freeInputs.isEmpty()) handle(inbox.events.receive(), output)
        return freeInputs.removeFirst()
    }

    private suspend fun handle(event: CodecEvent, output: AacPacketSink) {
        when (event) {
            is CodecEvent.Input -> freeInputs.addLast(event.index)
            is CodecEvent.Output -> deliver(event, output)
            is CodecEvent.FormatChanged -> outputFormat = event.format
            is CodecEvent.Failed -> throw AacEncodingFailed(event.failure)
        }
    }

    private suspend fun deliver(event: CodecEvent.Output, output: AacPacketSink) {
        try {
            ended = event.ended
            if (!event.payload) return
            val buffer = checkNotNull(codec.getOutputBuffer(event.index)) { "The encoder gave no output buffer" }
            val encoded = buffer.duplicate()
            encoded.limit(event.offset + event.size)
            encoded.position(event.offset)
            val data = ByteBuffer.allocate(event.size).put(encoded)
            data.flip()
            val flags = event.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()
            output.write(AacPacket(data, event.presentationUs, flags))
        } finally {
            codec.releaseOutputBuffer(event.index, false)
        }
    }

    companion object {
        suspend fun start(setup: AacEncoderSetup): AacCodecRun {
            var inbox: CodecInbox? = null
            var started: MediaCodec? = null
            try {
                withContext(Dispatchers.IO + NonCancellable) {
                    val opened = CodecInbox("aac-encoder").also { inbox = it }
                    val codec = MediaCodec.createByCodecName(setup.encoderName).also { started = it }
                    codec.setCallback(opened.callback, opened.handler)
                    codec.configure(setup.configuration, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    codec.start()
                }
                currentCoroutineContext().ensureActive()
                return AacCodecRun(setup, checkNotNull(started), checkNotNull(inbox))
            } catch (failure: Throwable) {
                try {
                    started?.release()
                } finally {
                    inbox?.close()
                }
                throw failure
            }
        }
    }
}
