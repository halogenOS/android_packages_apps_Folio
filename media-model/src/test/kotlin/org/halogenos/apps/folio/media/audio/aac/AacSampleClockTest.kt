// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AacSampleClockTest {
    private val rate = SampleRate(48_000)

    @Test
    fun `an encoder delay stated in the output format is the priming`() {
        assertEquals(2_112L, AacSampleClock.statedPriming(rate, encoderDelay = 2_112, firstPacketUs = 0))
        assertEquals(2_048L, AacSampleClock.statedPriming(rate, encoderDelay = 2_048, firstPacketUs = -42_666))
        assertEquals(0L, AacSampleClock.statedPriming(rate, encoderDelay = 0, firstPacketUs = 0))
    }

    @Test
    fun `without a stated delay only a first packet before the first input states the priming`() {
        assertEquals(2_048L, AacSampleClock.statedPriming(rate, encoderDelay = null, firstPacketUs = -42_666))
        assertEquals(null, AacSampleClock.statedPriming(rate, encoderDelay = null, firstPacketUs = 0))
    }

    @Test
    fun `a first packet time that contradicts the stated delay is refused`() {
        for ((delay, firstPacketUs) in listOf(0L to -42_667L, 2_112L to -42_666L, 1_600L to -12_000L)) {
            assertThrows("$delay at $firstPacketUs us", IllegalStateException::class.java) {
                AacSampleClock.statedPriming(rate, encoderDelay = delay, firstPacketUs = firstPacketUs)
            }
        }
    }

    @Test
    fun `a first packet placed after the first input is refused`() {
        for (delay in listOf(null, 0L, 2_112L)) {
            assertThrows("$delay", IllegalStateException::class.java) {
                AacSampleClock.statedPriming(rate, encoderDelay = delay, firstPacketUs = 21_333)
            }
        }
    }
}
