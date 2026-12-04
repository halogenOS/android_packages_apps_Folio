// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import java.util.Random
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.media.audio.DelayedCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AacPrimingProbeTest {
    private val rate = SampleRate(48_000)
    private val probePackets = (AacPrimingProbe.FRAMES / AacSampleClock.SAMPLES_PER_PACKET).toInt()

    @Test
    fun `the probe signal fills whole packets`() {
        assertEquals(0L, AacPrimingProbe.FRAMES % AacSampleClock.SAMPLES_PER_PACKET)
        assertEquals(AacPrimingProbe.FRAMES.toInt(), AacPrimingProbe.signal().size)
    }

    @Test
    fun `an unstated priming is recovered from the decoded probe at the exact sample`() {
        for (priming in listOf(0L, 1_024L, 1_600L, 2_048L, 2_112L)) {
            val packets = probePackets + packetsSpanning(priming)
            val encoding = AacProbeEncoding(packets, encoderDelay = null, firstPacketUs = 0)
            assertEquals(null, AacPrimingProbe.stated(rate, encoding))
            val measured = AacPrimingProbe.measured(rate, encoding, decoded(priming, packets, seed = priming))
            assertEquals("priming $priming", ProbedPriming.Known(priming), measured)
        }
    }

    @Test
    fun `a measured priming that the packet count cannot hold is refused`() {
        for (packets in listOf(probePackets + 1, probePackets + 3)) {
            val encoding = AacProbeEncoding(packets, encoderDelay = null, firstPacketUs = 0)
            val measured = AacPrimingProbe.measured(rate, encoding, decoded(1_600, packets, seed = 3))
            assertEquals(ProbedPriming.Unflushed(1_600, packets, probePackets + 2..probePackets + 2), measured)
        }
    }

    @Test
    fun `silent, ambiguous and unrelated decoded probes measure no priming`() {
        val packets = probePackets + 2
        val encoding = AacProbeEncoding(packets, encoderDelay = null, firstPacketUs = 0)
        val length = packets * AacSampleClock.SAMPLES_PER_PACKET.toInt()
        val silent = AacPrimingProbe.measured(rate, encoding, FloatArray(length))
        assertEquals(ProbedPriming.Unclear(DelayedCopy.Absent(best = null)), silent)
        val echoed = decoded(1_024, packets, seed = 5).also { decoded ->
            AacPrimingProbe.signal().forEachIndexed { index, sample -> decoded[index + 1_900] += sample }
        }
        val ambiguous = AacPrimingProbe.measured(rate, encoding, echoed)
        assertTrue("$ambiguous", (ambiguous as ProbedPriming.Unclear).copy is DelayedCopy.Ambiguous)
        val noise = FloatArray(length).also { noise(it, seed = 11, level = 0.5) }
        assertTrue(AacPrimingProbe.measured(rate, encoding, noise) is ProbedPriming.Unclear)
    }

    @Test
    fun `a stated priming is taken without decoding once the packets flush it`() {
        val stated = AacProbeEncoding(probePackets + 3, encoderDelay = 2_112, firstPacketUs = 0)
        assertEquals(ProbedPriming.Known(2_112), AacPrimingProbe.stated(rate, stated))
        val shifted = AacProbeEncoding(probePackets + 2, encoderDelay = null, firstPacketUs = -33_333)
        assertEquals(ProbedPriming.Known(1_600), AacPrimingProbe.stated(rate, shifted))
        val unflushed = AacProbeEncoding(probePackets + 2, encoderDelay = 2_112, firstPacketUs = 0)
        assertEquals(
            ProbedPriming.Unflushed(2_112, probePackets + 2, probePackets + 3..probePackets + 3),
            AacPrimingProbe.stated(rate, unflushed),
        )
    }

    private fun packetsSpanning(samples: Long): Int =
        ((samples + AacSampleClock.SAMPLES_PER_PACKET - 1) / AacSampleClock.SAMPLES_PER_PACKET).toInt()

    private fun decoded(priming: Long, packets: Int, seed: Long): FloatArray {
        val output = FloatArray(packets * AacSampleClock.SAMPLES_PER_PACKET.toInt())
        val signal = AacPrimingProbe.signal()
        (0 until minOf(signal.size, output.size - priming.toInt())).forEach { index ->
            val smoothed = (-1..1).sumOf { signal.getOrElse(index + it) { 0f }.toDouble() } / 3
            output[priming.toInt() + index] = (0.8 * smoothed).toFloat()
        }
        noise(output, seed, level = 0.05)
        return output
    }

    private fun noise(output: FloatArray, seed: Long, level: Double) {
        val random = Random(seed)
        output.indices.forEach { output[it] += (random.nextGaussian() * level).toFloat() }
    }
}
