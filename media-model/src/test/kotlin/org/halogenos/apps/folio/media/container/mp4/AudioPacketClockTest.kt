// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPacketClockTest {
    private val rate = SampleRate(48_000)
    private val aac = AudioPacketClock(rate, samplesPerPacket = 1_024, primingSamples = 2_048)
    private val fdk = aac.copy(primingSamples = 1_600)

    @Test
    fun `priming packets lie before the first presented sample`() {
        assertEquals(-42_666L, aac.packetTimeUs(0))
        assertEquals(-21_333L, aac.packetTimeUs(1))
        assertEquals(0L, aac.packetTimeUs(2))
        assertEquals(4_160_000L, aac.packetTimeUs(197))
        assertEquals(-33_333L, fdk.packetTimeUs(0))
        assertEquals(9_333L, fdk.packetTimeUs(2))
    }

    @Test
    fun `queued input ends where flushing the priming completes a packet`() {
        assertEquals(200_704L, aac.queuedSamples(200_000))
        assertEquals(200_128L, fdk.queuedSamples(200_000))
        assertEquals(200_128L, fdk.queuedSamples(200_128))
        assertEquals(201_152L, fdk.queuedSamples(200_129))
        assertEquals(1_472L, fdk.queuedSamples(1_000))
        assertEquals(1_024L, aac.queuedSamples(1))
        for (presented in listOf(1L, 447L, 448L, 449L, 1_023L, 1_024L, 200_000L)) {
            val queued = fdk.queuedSamples(presented)
            assertEquals(0L, (queued + fdk.primingSamples) % fdk.samplesPerPacket)
            assertTrue(queued - presented in 0 until fdk.samplesPerPacket)
        }
    }

    @Test
    fun `an exact delay flush and a whole packet delay flush bound the packets`() {
        assertEquals(198..198, aac.flushedPackets(aac.queuedSamples(200_000)))
        assertEquals(197..198, fdk.flushedPackets(fdk.queuedSamples(200_000)))
        assertEquals(10..10, fdk.flushedPackets(8_192))
        assertEquals(3..4, fdk.flushedPackets(1_472))
        val queued = fdk.queuedSamples(200_000)
        fdk.checkFlushed(197, queued)
        fdk.checkFlushed(198, queued)
        for (packets in listOf(196, 199)) {
            assertThrows("$packets", IllegalStateException::class.java) { fdk.checkFlushed(packets, queued) }
        }
    }

    @Test
    fun `packets cover the presented end only as the flush of the queued input`() {
        val presented = MediaDuration(4_166_666)
        aac.checkCovers(198, presented)
        for (packets in listOf(197, 199)) {
            assertThrows("$packets", IllegalStateException::class.java) { aac.checkCovers(packets, presented) }
        }
        fdk.checkCovers(197, presented)
        fdk.checkCovers(198, presented)
        for (packets in listOf(196, 199)) {
            assertThrows("$packets", IllegalStateException::class.java) { fdk.checkCovers(packets, presented) }
        }
    }
}
