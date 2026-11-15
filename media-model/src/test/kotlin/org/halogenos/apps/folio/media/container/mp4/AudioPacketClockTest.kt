// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioPacketClockTest {
    private val aac = AudioPacketClock(SampleRate(48_000), samplesPerPacket = 1_024, primingSamples = 2_048)

    @Test
    fun `priming and the padded tail cover every presented sample`() {
        assertEquals(704L, aac.trailingPadding(packets = 198, presentedSamples = 200_000))
        assertEquals(-42_666L, aac.packetTimeUs(0))
        assertEquals(-21_333L, aac.packetTimeUs(1))
        assertEquals(0L, aac.packetTimeUs(2))
        assertEquals(4_160_000L, aac.packetTimeUs(197))
    }

    @Test
    fun `truncated and over-padded encoder output is refused`() {
        assertThrows(IllegalStateException::class.java) { aac.trailingPadding(195, 200_000) }
        assertThrows(IllegalStateException::class.java) { aac.trailingPadding(199, 200_000) }
        assertEquals(0L, aac.trailingPadding(3, 1_024))
    }
}
