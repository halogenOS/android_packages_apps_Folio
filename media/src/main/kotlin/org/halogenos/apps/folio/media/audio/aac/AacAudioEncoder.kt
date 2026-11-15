// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.output.AacBitrate
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.audio.toPcm16
import org.halogenos.apps.folio.media.codec.CodecEvent
import org.halogenos.apps.folio.media.codec.CodecInbox
import org.halogenos.apps.folio.media.container.mp4.AudioPacketClock

class AacPacket(val data: ByteBuffer, val timeUs: Long, val flags: Int)

fun interface AacPacketSink {
    suspend fun write(packet: AacPacket)
}

class EncodedAac(val format: MediaFormat, val presentedDuration: MediaDuration, val clock: AudioPacketClock)

class AacEncoderUnavailable(format: PcmFormat) :
    IllegalStateException("No AAC-LC encoder can encode $format"),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = FailureClass.ENCODER
}

class AacEncodingFailed(cause: MediaCodec.CodecException) :
    IllegalStateException(cause),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = FailureClass.ENCODER
}

class AacAudioEncoder private constructor(
    private val format: PcmFormat,
    private val codec: MediaCodec,
    private val inbox: CodecInbox,
    private val packets: AacPacketSink,
) : AutoCloseable {
    private val tail = AacPcmPadding(format.channels)
    private var packetClock: AudioPacketClock? = null
    private val freeInputs = ArrayDeque<Int>()
    private var retainedFrames = 0L
    private var queuedFrames = 0L
    private var packetCount = 0
    private var ended = false

    val encoderName: String get() = codec.canonicalName

    suspend fun append(pcm: ResultPcm) {
        require(pcm.channels == format.channels) { "The audio graph changed the channels of the AAC input" }
        check(pcm.start.value == retainedFrames) { "The AAC input continues at $retainedFrames, not ${pcm.start}" }
        val samples = pcm.samples.toPcm16()
        tail.append(samples)
        queue(samples)
        retainedFrames += pcm.frames
    }

    suspend fun finish(resultDuration: MediaDuration): EncodedAac {
        check(retainedFrames > 0) { "AAC encodes at least one frame of PCM" }
        queue(tail.padding())
        codec.queueInputBuffer(nextInput(), 0, 0, queuedTimeUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        while (!ended) handle(inbox.events.receive())
        val clock = checkNotNull(packetClock) { "The AAC encoder reported its format before it ended" }
        clock.trailingPadding(packetCount, retainedFrames)
        val encoded = codec.outputFormat
        check(encoded.getInteger(MediaFormat.KEY_SAMPLE_RATE) == format.rate.hertz) { "AAC changed the sample rate" }
        check(encoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == format.channels.value) { "AAC changed channels" }
        check(encoded.containsKey(MediaFormat.KEY_PROFILE) && encoded.getInteger(MediaFormat.KEY_PROFILE) == AAC_LC) {
            "The AAC encoder wrote another profile than AAC-LC"
        }
        val retained = MediaDuration(format.rate.framesToUs(retainedFrames))
        return EncodedAac(encoded, minOf(retained, resultDuration), clock)
    }

    override fun close() {
        try {
            codec.release()
        } finally {
            inbox.close()
        }
    }

    private suspend fun queue(samples: ShortArray) {
        val channels = format.channels.value
        var first = 0
        while (first < samples.size) {
            val index = nextInput()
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

    private fun queuedTimeUs(): Long = format.rate.framesToUs(queuedFrames)

    private suspend fun nextInput(): Int {
        while (freeInputs.isEmpty()) handle(inbox.events.receive())
        return freeInputs.removeFirst()
    }

    private suspend fun handle(event: CodecEvent) {
        when (event) {
            is CodecEvent.Input -> freeInputs.addLast(event.index)
            is CodecEvent.Output -> deliver(event)
            is CodecEvent.FormatChanged -> {
                check(event.format.containsKey(MediaFormat.KEY_ENCODER_DELAY)) { "The AAC encoder states its priming" }
                val priming = event.format.getInteger(MediaFormat.KEY_ENCODER_DELAY).toLong()
                packetClock = AacSampleClock.packetClock(format.rate, priming)
            }
            is CodecEvent.Failed -> throw AacEncodingFailed(event.failure)
        }
    }

    private suspend fun deliver(event: CodecEvent.Output) {
        try {
            ended = event.ended
            if (!event.payload) return
            val output = checkNotNull(codec.getOutputBuffer(event.index)) { "The encoder gave no output buffer" }
            val encoded = output.duplicate()
            encoded.limit(event.offset + event.size)
            encoded.position(event.offset)
            val data = ByteBuffer.allocate(event.size).put(encoded)
            data.flip()
            val flags = event.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()
            val clock = checkNotNull(packetClock) { "The AAC encoder reported its format before its first packet" }
            packets.write(AacPacket(data, clock.packetTimeUs(packetCount), flags))
            packetCount++
        } finally {
            codec.releaseOutputBuffer(event.index, false)
        }
    }

    companion object {
        private const val AAC_LC = MediaCodecInfo.CodecProfileLevel.AACObjectLC

        suspend fun open(
            format: PcmFormat,
            source: BitRate?,
            requested: BitRate?,
            packets: AacPacketSink,
        ): AacAudioEncoder = withContext(Dispatchers.IO) {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val unrated = requestedFormat(format)
            val name = codecs.findEncoderForFormat(unrated) ?: throw AacEncoderUnavailable(format)
            val capabilities = codecs.codecInfos.first { it.name == name }
                .getCapabilitiesForType(MediaFormat.MIMETYPE_AUDIO_AAC)
            val range = capabilities.audioCapabilities?.bitrateRange ?: throw AacEncoderUnavailable(format)
            val bitRate = AacBitrate.wanted(source, format.channels, requested)
                .coerceIn(BitRate(range.lower.toLong())..BitRate(range.upper.toLong()))
            val configuration = MediaFormat(unrated).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, Math.toIntExact(bitRate.bitsPerSecond))
            }
            if (!capabilities.isFormatSupported(configuration)) throw AacEncoderUnavailable(format)
            val inbox = CodecInbox("aac-encoder")
            val codec = try {
                MediaCodec.createByCodecName(name).apply {
                    setCallback(inbox.callback, inbox.handler)
                    configure(configuration, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
            } catch (failure: Throwable) {
                inbox.close()
                throw failure
            }
            AacAudioEncoder(format, codec, inbox, packets)
        }

        private fun requestedFormat(format: PcmFormat): MediaFormat =
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, format.rate.hertz, format.channels.value)
                .apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, AAC_LC)
                    setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    format.channelMask?.let { setInteger(MediaFormat.KEY_CHANNEL_MASK, it) }
                }
    }
}
