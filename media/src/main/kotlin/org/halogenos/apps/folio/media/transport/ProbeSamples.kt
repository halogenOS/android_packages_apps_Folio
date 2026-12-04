// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.gl.copyFrom
import org.halogenos.apps.folio.media.codec.CodecEvent
import org.halogenos.apps.folio.media.codec.CodecInbox
import org.halogenos.apps.folio.media.codec.openWithOperatingRate
import org.halogenos.apps.folio.media.codec.rejectsConfiguration
import org.halogenos.apps.folio.media.codec.withOperatingRate
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.asStartFailure
import org.halogenos.apps.folio.media.decode.decoderTrial
import org.halogenos.apps.folio.media.encode.EncodedSample
import org.halogenos.apps.folio.media.encode.EncodedSampleSink

private class ProbeSample(val bytes: ByteArray, val time: ResultTime, val partial: Boolean)

class ProbeSamples : EncodedSampleSink {
    private val samples = mutableListOf<ProbeSample>()
    private var format: MediaFormat? = null

    override fun started(format: MediaFormat) {
        this.format = format
    }

    override fun write(sample: EncodedSample) {
        val bytes = ByteArray(sample.data.remaining()).also { sample.data.duplicate().get(it) }
        samples += ProbeSample(bytes, sample.time, sample.partial)
    }

    suspend fun decode(size: PixelSize, operatingRateRetried: () -> Unit): List<YuvPlanes> =
        withContext(Dispatchers.IO) {
            val written = checkNotNull(format) { "The probe encode wrote no format" }
            val input = MediaFormat(written).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, samples.maxOf { it.bytes.size })
            }
            decoderTrial(input).firstUsable { decoder -> decodeOn(decoder, input, size, operatingRateRetried) }
        }

    private suspend fun decodeOn(
        decoder: DeviceDecoder,
        input: MediaFormat,
        size: PixelSize,
        operatingRateRetried: () -> Unit,
    ): List<YuvPlanes> =
        CodecInbox("probe-decoder").use { inbox ->
            val codec = try {
                openWithOperatingRate(
                    create = { DeviceFrameCodecs.create(decoder) },
                    configure = { operatingRate ->
                        setCallback(inbox.callback, inbox.handler)
                        configure(input.withOperatingRate(operatingRate), null, null, 0)
                        start()
                    },
                    release = MediaCodec::release,
                    retried = operatingRateRetried,
                    rejectsConfiguration = RuntimeException::rejectsConfiguration,
                )
            } catch (failure: RuntimeException) {
                throw if (failure.rejectsConfiguration) failure.asStartFailure() else failure
            }
            try {
                decodeWith(codec, decoder, inbox, size)
            } finally {
                codec.release()
            }
        }

    private suspend fun decodeWith(
        codec: MediaCodec,
        decoder: DeviceDecoder,
        inbox: CodecInbox,
        size: PixelSize,
    ): List<YuvPlanes> {
        val pending = ArrayDeque(samples)
        var inputEnded = false
        val decoded = mutableListOf<YuvPlanes>()
        var ended = false
        while (!ended) {
            when (val event = inbox.events.receive()) {
                is CodecEvent.Input -> if (!inputEnded) {
                    val sample = pending.removeFirstOrNull()
                    if (sample == null) {
                        codec.queueInputBuffer(event.index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        val buffer = checkNotNull(codec.getInputBuffer(event.index)) { "The decoder gave no input" }
                        buffer.put(sample.bytes)
                        val flags = if (sample.partial) MediaCodec.BUFFER_FLAG_PARTIAL_FRAME else 0
                        codec.queueInputBuffer(event.index, 0, sample.bytes.size, sample.time.us, flags)
                    }
                }
                is CodecEvent.Output -> {
                    try {
                        if (event.payload) {
                            val image = codec.getOutputImage(event.index) ?: throw DecodeFailure.WithoutImage(decoder)
                            decoded += image.use { YuvPlanes(size).apply { copyFrom(it) } }
                        }
                    } finally {
                        codec.releaseOutputBuffer(event.index, false)
                    }
                    ended = event.ended
                }
                is CodecEvent.FormatChanged -> Unit
                is CodecEvent.Failed -> throw event.failure
            }
        }
        return decoded
    }
}
