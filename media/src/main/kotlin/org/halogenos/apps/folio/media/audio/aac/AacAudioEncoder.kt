// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import android.media.MediaCodec
import android.media.MediaFormat
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.encoderDelayFrames
import org.halogenos.apps.folio.media.audio.framesToUs
import org.halogenos.apps.folio.media.audio.toPcm16
import org.halogenos.apps.folio.media.container.mp4.AudioPacketClock
import org.halogenos.apps.folio.media.decode.CodecBudget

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
    private val run: AacCodecRun,
    private val clock: AudioPacketClock,
    private val packets: AacPacketSink,
) : AutoCloseable {
    private val tail = AacPcmPadding(format.channels)
    private val clocked = AacPacketSink { writeClocked(it) }
    private var retainedFrames = 0L
    private var packetCount = 0

    val encoderName: String get() = run.encoderName

    suspend fun append(pcm: ResultPcm) {
        require(pcm.channels == format.channels) { "The audio graph changed the channels of the AAC input" }
        check(pcm.start.value == retainedFrames) { "The AAC input continues at $retainedFrames, not ${pcm.start}" }
        val samples = pcm.samples.toPcm16()
        tail.append(samples)
        retainedFrames += pcm.frames
        run.queue(samples, clocked)
    }

    suspend fun finish(): EncodedAac {
        check(retainedFrames > 0) { "AAC encodes at least one frame of PCM" }
        run.queue(tail.padding(clock.queuedSamples(retainedFrames)), clocked)
        run.end(clocked)
        clock.checkFlushed(packetCount, run.queuedFrames)
        val encoded = run.encodedFormat
        check(encoded.getInteger(MediaFormat.KEY_SAMPLE_RATE) == format.rate.hertz) { "AAC changed the sample rate" }
        check(encoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == format.channels.value) { "AAC changed channels" }
        check(encoded.containsKey(MediaFormat.KEY_PROFILE) && encoded.getInteger(MediaFormat.KEY_PROFILE) == AAC_LC) {
            "The AAC encoder wrote another profile than AAC-LC"
        }
        return EncodedAac(encoded, MediaDuration(format.rate.framesToUs(retainedFrames)), clock)
    }

    override fun close() = run.close()

    private suspend fun writeClocked(packet: AacPacket) {
        if (packetCount == 0) checkStatedPriming(packet.timeUs)
        packets.write(AacPacket(packet.data, clock.packetTimeUs(packetCount), packet.flags))
        packetCount++
    }

    private fun checkStatedPriming(firstPacketUs: Long) {
        val stated = checkNotNull(run.outputFormat) { "The AAC encoder reported its format before its first packet" }
        val priming = AacSampleClock.statedPriming(format.rate, stated.encoderDelayFrames, firstPacketUs)
        check(priming == null || priming == clock.primingSamples) {
            "The AAC encoder states a priming of $priming samples, its probe showed ${clock.primingSamples}"
        }
    }

    companion object {
        suspend fun open(
            format: PcmFormat,
            source: BitRate?,
            requested: BitRate?,
            codecs: CodecBudget,
            packets: AacPacketSink,
        ): AacAudioEncoder {
            val setup = withContext(Dispatchers.IO) { AacEncoderSetup.select(format, source, requested) }
            val clock = AacSampleClock.packetClock(format.rate, AacPrimings.of(setup, codecs))
            return AacAudioEncoder(format, AacCodecRun.start(setup), clock, packets)
        }
    }
}
