// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import android.media.MediaCodec
import android.media.MediaFormat
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.audio.encoderDelayFrames
import org.halogenos.apps.folio.media.audio.joined
import org.halogenos.apps.folio.media.audio.readMono
import org.halogenos.apps.folio.media.audio.toDecodedPcmFormat
import org.halogenos.apps.folio.media.audio.toPcm16
import org.halogenos.apps.folio.media.codec.CodecEvent
import org.halogenos.apps.folio.media.codec.CodecInbox
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.asRunFailure
import org.halogenos.apps.folio.media.decode.intOrNull

sealed class AacPrimingUnknown(message: String, cause: Exception?) :
    IllegalStateException(message, cause),
    ClassifiedFailure {
    class Unusable(encoderName: String, val probed: ProbedPriming) :
        AacPrimingUnknown("The probe of the AAC encoder $encoderName shows no usable priming: $probed", cause = null) {
        override val failureClass: FailureClass get() = FailureClass.ENCODER
    }

    class DecodedAtAnotherRate(encoderName: String, val encoded: SampleRate, val decodedHertz: Int?) :
        AacPrimingUnknown(
            "The probe of the AAC encoder $encoderName encodes at ${encoded.hertz} Hz but decodes " +
                (decodedHertz?.let { "at $it Hz" } ?: "at no stated rate"),
            cause = null,
        ) {
        override val failureClass: FailureClass get() = FailureClass.ENCODER
    }

    class ProbeFailed(encoderName: String, cause: Exception) :
        AacPrimingUnknown("The priming probe of the AAC encoder $encoderName failed", cause) {
        override val failureClass: FailureClass = (cause as? ClassifiedFailure)?.failureClass ?: FailureClass.ENCODER
    }
}

internal object AacPrimings {
    private val known = ConcurrentHashMap<AacEncoderSetup, Long>()
    private val probing = ConcurrentHashMap<AacEncoderSetup, Mutex>()

    suspend fun of(setup: AacEncoderSetup, codecs: CodecBudget): Long = known[setup]
        ?: probing.computeIfAbsent(setup) { Mutex() }.withLock {
            known[setup] ?: probe(setup, codecs).also { known[setup] = it }
        }

    private suspend fun probe(setup: AacEncoderSetup, codecs: CodecBudget): Long {
        val probed = try {
            probedPriming(setup, codecs)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (unknown: AacPrimingUnknown) {
            throw unknown
        } catch (failure: Exception) {
            throw AacPrimingUnknown.ProbeFailed(setup.encoderName, failure)
        }
        return when (probed) {
            is ProbedPriming.Known -> probed.samples
            is ProbedPriming.Unclear, is ProbedPriming.Unflushed -> throw AacPrimingUnknown.Unusable(
                setup.encoderName,
                probed,
            )
        }
    }

    private suspend fun probedPriming(setup: AacEncoderSetup, codecs: CodecBudget): ProbedPriming {
        val rate = setup.pcm.rate
        val encoded = encodeProbe(setup)
        return AacPrimingProbe.stated(rate, encoded.encoding) ?: run {
            val decoded = decodeProbe(setup, encoded, codecs)
            withContext(Dispatchers.Default) { AacPrimingProbe.measured(rate, encoded.encoding, decoded) }
        }
    }

    private suspend fun encodeProbe(setup: AacEncoderSetup): EncodedProbe = AacCodecRun.start(setup).use { encoder ->
        val packets = mutableListOf<AacPacket>()
        val collected = AacPacketSink { packets += it }
        val channels = setup.pcm.channels.value
        val mono = AacPrimingProbe.signal().toPcm16()
        encoder.queue(ShortArray(Math.multiplyExact(mono.size, channels)) { mono[it / channels] }, collected)
        encoder.end(collected)
        check(packets.isNotEmpty()) { "The AAC encoder wrote no packet for its probe" }
        EncodedProbe(packets, checkNotNull(encoder.outputFormat) { "The AAC encoder reported the format of its probe" })
    }

    private suspend fun decodeProbe(setup: AacEncoderSetup, encoded: EncodedProbe, codecs: CodecBudget): FloatArray {
        val format = MediaFormat(encoded.format).apply {
            removeKey(MediaFormat.KEY_ENCODER_DELAY)
            removeKey(MediaFormat.KEY_ENCODER_PADDING)
        }
        return CodecInbox("aac-probe-decoder").use { inbox ->
            codecs.openDecoder(CodecPriority.EXPORT_PROBE, format) { codec ->
                codec.setCallback(inbox.callback, inbox.handler)
                codec.configure(format, null, null, 0)
                codec.start()
            }.use { started ->
                started.untilRevoked { ProbeDecoding(setup, started.codec, encoded.packets).decode(inbox) }
                    ?: throw DecodeFailure.Exhausted(started.decoder)
            }
        }
    }

    private class EncodedProbe(val packets: List<AacPacket>, val format: MediaFormat) {
        val encoding: AacProbeEncoding
            get() = AacProbeEncoding(packets.size, format.encoderDelayFrames, firstPacketUs = packets.first().timeUs)
    }

    private class ProbeDecoding(
        private val setup: AacEncoderSetup,
        private val codec: MediaCodec,
        private val packets: List<AacPacket>,
    ) {
        private val decoded = mutableListOf<FloatArray>()
        private var fed = 0
        private var inputEnded = false
        private var ended = false

        suspend fun decode(inbox: CodecInbox): FloatArray {
            while (!ended) {
                when (val event = inbox.events.receive()) {
                    is CodecEvent.Input -> feed(event.index)
                    is CodecEvent.Output -> deliver(event)
                    is CodecEvent.FormatChanged -> Unit
                    is CodecEvent.Failed -> throw event.failure.asRunFailure()
                }
            }
            return decoded.joined()
        }

        private fun feed(index: Int) {
            if (inputEnded) return
            val packet = packets.getOrNull(fed)
            if (packet == null) {
                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputEnded = true
                return
            }
            val input = checkNotNull(codec.getInputBuffer(index)) { "The decoder gave no input buffer" }
            input.clear()
            input.put(packet.data.duplicate())
            codec.queueInputBuffer(index, 0, packet.data.remaining(), packet.timeUs, 0)
            fed++
        }

        private fun deliver(event: CodecEvent.Output) {
            try {
                ended = event.ended
                if (event.payload) decoded += decodedMono(event)
            } finally {
                codec.releaseOutputBuffer(event.index, false)
            }
        }

        private fun decodedMono(event: CodecEvent.Output): FloatArray {
            val output = codec.getOutputFormat(event.index)
            val rate = setup.pcm.rate
            val decodedHertz = output.intOrNull(MediaFormat.KEY_SAMPLE_RATE)
            if (decodedHertz != rate.hertz) {
                throw AacPrimingUnknown.DecodedAtAnotherRate(setup.encoderName, rate, decodedHertz)
            }
            val format = output.toDecodedPcmFormat()
            check(event.size % format.bytesPerFrame == 0) { "Decoded audio ends inside a frame" }
            val buffer = checkNotNull(codec.getOutputBuffer(event.index)) { "The decoder gave no output buffer" }
            return format.readMono(buffer, event.offset, event.size / format.bytesPerFrame)
        }
    }
}
