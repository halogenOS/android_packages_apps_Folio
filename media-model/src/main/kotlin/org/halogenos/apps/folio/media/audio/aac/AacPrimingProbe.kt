// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.audio.DelayedCopy
import org.halogenos.apps.folio.media.audio.findDelayedCopy

private const val PROBE_PACKETS = 8L
private const val CHIRP_LEVEL = 0.5
private const val CHIRP_END_SHARE_OF_SAMPLE_RATE = 0.25

class AacProbeEncoding(val packets: Int, val encoderDelay: Long?, val firstPacketUs: Long)

sealed interface ProbedPriming {
    data class Known(val samples: Long) : ProbedPriming

    data class Unclear(val copy: DelayedCopy) : ProbedPriming

    data class Unflushed(val samples: Long, val packets: Int, val flushed: IntRange) : ProbedPriming
}

object AacPrimingProbe {
    const val FRAMES = PROBE_PACKETS * AacSampleClock.SAMPLES_PER_PACKET

    fun signal(): FloatArray {
        val sweep = CHIRP_END_SHARE_OF_SAMPLE_RATE / (2.0 * FRAMES)
        return FloatArray(FRAMES.toInt()) { frame ->
            val envelope = sin(PI * frame / FRAMES).pow(2)
            (CHIRP_LEVEL * envelope * sin(2 * PI * sweep * frame * frame)).toFloat()
        }
    }

    fun stated(rate: SampleRate, encoding: AacProbeEncoding): ProbedPriming? =
        AacSampleClock.statedPriming(rate, encoding.encoderDelay, encoding.firstPacketUs)
            ?.let { judged(rate, encoding, it) }

    fun measured(rate: SampleRate, encoding: AacProbeEncoding, decoded: FloatArray): ProbedPriming =
        when (val copy = findDelayedCopy(signal(), decoded)) {
            is DelayedCopy.Found -> judged(rate, encoding, copy.copy.lag)
            is DelayedCopy.Ambiguous, is DelayedCopy.Absent -> ProbedPriming.Unclear(copy)
        }

    private fun judged(rate: SampleRate, encoding: AacProbeEncoding, samples: Long): ProbedPriming {
        val flushed = AacSampleClock.packetClock(rate, samples).flushedPackets(FRAMES)
        return if (encoding.packets in flushed) {
            ProbedPriming.Known(samples)
        } else {
            ProbedPriming.Unflushed(samples, encoding.packets, flushed)
        }
    }
}
