// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.mp4

import org.halogenos.apps.folio.core.time.durationOfTicks
import org.halogenos.apps.folio.core.video.MediaDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuxerClockTest {
    @Test
    fun theEndOfStreamUsesTheSameShiftedClockAsNegativePrerollSamples() {
        val terminal = MuxerClock.terminalTimeUs(MediaDuration(4_166_666), firstSampleUs = -42_666)

        assertEquals(4_209_332L, terminal)
        assertEquals(4_166_666L, terminal - 42_666)
    }

    @Test
    fun aFirstSampleAtOrAfterZeroLeavesTheEndUnshifted() {
        assertEquals(2_046_439L, MuxerClock.terminalTimeUs(MediaDuration(2_000_000), firstSampleUs = -46_439))
        assertEquals(4_166_666L, MuxerClock.terminalTimeUs(MediaDuration(4_166_666), firstSampleUs = 0))
        assertEquals(4_166_666L, MuxerClock.terminalTimeUs(MediaDuration(4_166_666), firstSampleUs = 100_000))
    }

    @Test
    fun sampleIntervalsUseTheMuxerClockWithoutAccumulatingDrift() {
        val expected = List(22) { index -> durationOfTicks(index.toLong(), 30).inWholeMicroseconds * 2 }

        val muxed = MuxerClock.sampleTimes(expected)

        assertEquals(listOf(0L, 66_666L, 133_332L, 199_998L), muxed.take(4))
        assertEquals(1_399_986L, muxed[21])
        assertEquals(expected.size, muxed.size)
    }

    @Test
    fun alternatingIntervalsDoNotAccumulateRoundingDrift() {
        val expected = List(20) { it * 50_000L } + listOf(1_066_666L, 1_100_000L, 1_166_666L, 1_200_000L)

        assertEquals(expected, MuxerClock.sampleTimes(expected))
    }

    @Test
    fun aMixedRateBoundaryStartsANewCoalescedInterval() {
        val halfSpeed = (0..60).map { index -> durationOfTicks(index.toLong(), 30).inWholeMicroseconds * 2 }

        val muxed = MuxerClock.sampleTimes(halfSpeed + listOf(4_133_332L, 4_266_666L))

        assertEquals(3_999_960L, muxed[60])
        assertEquals(4_133_293L, muxed[61])
        assertEquals(4_266_626L, muxed[62])
    }

    @Test
    fun aStoredTimeNearEitherTheModelledOrTheNominalTimeIsTheContainersVersionOfIt() {
        assertTrue(MuxerClock.stores(storedUs = 1_000_040, nominalUs = 1_033_333, modelledUs = 1_000_000))
        assertTrue(MuxerClock.stores(storedUs = 1_033_300, nominalUs = 1_033_333, modelledUs = 1_000_000))
        assertFalse(MuxerClock.stores(storedUs = 1_016_000, nominalUs = 1_033_333, modelledUs = 1_000_000))
    }

    @Test
    fun theContainerToleranceIncludesItsBoundOnBothSides() {
        val tolerance = MuxerClock.CONTAINER_TOLERANCE_US

        assertTrue(MuxerClock.stores(1_000_000 + tolerance, nominalUs = 2_000_000, modelledUs = 1_000_000))
        assertTrue(MuxerClock.stores(1_000_000 - tolerance, nominalUs = 2_000_000, modelledUs = 1_000_000))
        assertFalse(MuxerClock.stores(1_000_000 + tolerance + 1, nominalUs = 2_000_000, modelledUs = 1_000_000))
        assertFalse(MuxerClock.stores(1_000_000 - tolerance - 1, nominalUs = 2_000_000, modelledUs = 1_000_000))
    }
}
