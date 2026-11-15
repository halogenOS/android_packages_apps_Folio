// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.Image
import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Bundle
import android.view.Surface
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.media.codec.CodecEvent
import org.halogenos.apps.folio.media.codec.CodecInbox
import org.halogenos.apps.folio.media.codec.isPermanentCodecFailure
import org.halogenos.apps.folio.media.codec.openWithOperatingRate
import org.halogenos.apps.folio.media.codec.rejectsConfiguration
import org.halogenos.apps.folio.media.codec.withOperatingRate
import org.halogenos.apps.folio.media.decode.closingOnFailure

class EncoderInputImage internal constructor(
    private val session: EncoderSession,
    private val index: Int,
    val image: Image,
) : AutoCloseable {
    private var open = true

    fun queue(size: Int, time: ResultTime) {
        close()
        session.queue(index, size, time)
    }

    override fun close() {
        if (!open) return
        open = false
        image.close()
    }
}

class EncoderSession private constructor(
    val candidate: EncoderCandidate,
    private val codec: MediaCodec,
    private val inbox: CodecInbox,
    val surface: Surface?,
    private val sink: EncodedSampleSink,
    private val written: (samples: Int) -> Unit,
) : AutoCloseable {
    val name: String = codec.canonicalName

    private val freeInputs = ArrayDeque<Int>()
    private val times = mutableListOf<ResultTime>()
    private var format: MediaFormat? = null
    private var queued = 0
    private var outputSeen = false
    private var ended = false

    suspend fun nextInputImage(): EncoderInputImage {
        val index = nextInputIndex()
        val image = codec.getInputImage(index) ?: throw if (queued == 0) {
            EncoderCandidateFailure.NoInputImage(name)
        } else {
            IllegalStateException("$name stopped exposing input images")
        }
        return EncoderInputImage(this, index, image)
    }

    fun forwardHdr10Plus(metadata: ByteArray) =
        codec.setParameters(Bundle().apply { putByteArray(MediaCodec.PARAMETER_KEY_HDR10_PLUS_INFO, metadata) })

    suspend fun endInput(end: ResultTime) {
        if (surface != null) {
            codec.signalEndOfInputStream()
        } else {
            codec.queueInputBuffer(nextInputIndex(), 0, 0, end.us, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
    }

    suspend fun drainToEnd(): EncodedVideo {
        while (!ended) take(inbox.events.receive())
        return EncodedVideo(checkNotNull(format) { "$name ended without an output format" }, times.toList())
    }

    internal fun queue(index: Int, size: Int, time: ResultTime) {
        codec.queueInputBuffer(index, 0, size, time.us, 0)
        queued++
    }

    fun stop() = codec.stop()

    override fun close() {
        try {
            surface?.release()
        } finally {
            try {
                codec.release()
            } finally {
                inbox.close()
            }
        }
    }

    private suspend fun nextInputIndex(): Int {
        while (freeInputs.isEmpty()) {
            check(!ended) { "$name ended before its input" }
            take(inbox.events.receive())
        }
        return freeInputs.removeFirst()
    }

    private fun take(event: CodecEvent) {
        when (event) {
            is CodecEvent.Input -> freeInputs += event.index
            is CodecEvent.Output -> output(event)
            is CodecEvent.FormatChanged -> {
                check(format == null) { "$name changed its output format twice" }
                format = event.format
                sink.started(event.format)
            }
            is CodecEvent.Failed -> throw if (outputSeen) {
                event.failure
            } else {
                val failure = event.failure
                EncoderCandidateFailure.FirstOutput(name, failure, unusable = failure.isPermanentCodecFailure)
            }
        }
    }

    private fun output(event: CodecEvent.Output) {
        outputSeen = true
        try {
            if (event.payload) {
                val data = checkNotNull(codec.getOutputBuffer(event.index)) { "$name gave no output buffer" }
                    .duplicate()
                    .apply {
                        limit(event.offset + event.size)
                        position(event.offset)
                    }
                val time = ResultTime(event.presentationUs)
                sink.write(
                    EncodedSample(
                        data,
                        time,
                        keyframe = event.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0,
                        partial = event.flags and MediaCodec.BUFFER_FLAG_PARTIAL_FRAME != 0,
                    ),
                )
                times += time
                written(times.size)
            }
            ended = event.ended
        } finally {
            codec.releaseOutputBuffer(event.index, false)
        }
    }

    companion object {
        suspend fun start(
            candidate: EncoderCandidate,
            sink: EncodedSampleSink,
            operatingRateRetried: () -> Unit,
            written: (samples: Int) -> Unit = {},
        ): EncoderSession = withContext(Dispatchers.IO) {
            val inbox = CodecInbox("video-encoder")
            inbox.closingOnFailure {
                var surface: Surface? = null
                val codec = try {
                    openWithOperatingRate(
                        create = { MediaCodec.createByCodecName(candidate.encoder.name) },
                        configure = { operatingRate ->
                            setCallback(inbox.callback, inbox.handler)
                            configure(
                                candidate.format.withOperatingRate(operatingRate),
                                null,
                                null,
                                MediaCodec.CONFIGURE_FLAG_ENCODE,
                            )
                            surface = startWithInput(candidate.input)
                        },
                        release = MediaCodec::release,
                        retried = operatingRateRetried,
                        rejectsConfiguration = RuntimeException::rejectsConfiguration,
                    )
                } catch (failure: IOException) {
                    throw candidate.notStarted(failure)
                } catch (failure: RuntimeException) {
                    throw candidate.notStarted(failure)
                }
                EncoderSession(candidate, codec, inbox, surface, sink, written)
            }
        }

        private fun MediaCodec.startWithInput(input: EncoderInput): Surface? {
            val surface = if (input == EncoderInput.SURFACE) createInputSurface() else null
            try {
                start()
            } catch (failure: Throwable) {
                surface?.release()
                throw failure
            }
            return surface
        }

        private fun EncoderCandidate.notStarted(failure: Exception) =
            EncoderCandidateFailure.NotStarted(encoder.name, failure, unusable = failure.isPermanentCodecFailure)
    }
}
