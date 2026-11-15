// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class MatroskaOpusClockTest {
    @Test
    fun aPositiveOriginAndGapsBeyondTheTimestampResolutionArePreserved() {
        val clock = MatroskaOpusClock(1_000_000)

        assertEquals(100_000L, clock.packet(100_000, 960))
        assertEquals(120_000L, clock.packet(121_000, 960))
        assertEquals(165_000L, clock.packet(165_000, 960))
        assertEquals(185_000L, clock.packet(186_000, 960))
    }

    @Test
    fun aNegativeOriginIsNotRebased() {
        val clock = MatroskaOpusClock(1_000_000)

        assertEquals(-10_000L, clock.packet(-10_000, 960))
        assertEquals(10_000L, clock.packet(11_000, 960))
    }

    @Test
    fun packetDurationsCanChangeFromPacketToPacket() {
        val clock = MatroskaOpusClock(1_000_000)
        val frames = listOf(120, 960, 5760, 120, 960)
        val raw = listOf(100_000L, 103_000L, 123_000L, 243_000L, 245_000L)

        assertEquals(
            listOf(100_000L, 102_500L, 122_500L, 242_500L, 245_000L),
            raw.zip(frames) { time, count -> clock.packet(time, count) },
        )
    }

    @Test
    fun roundingIsComparedToSampleContinuityWithoutAccumulatingRawDeltas() {
        val clock = MatroskaOpusClock(1_000_000)
        assertEquals(0L, clock.packet(0, 120))
        repeat(20_000) { index ->
            val expected = (index + 1) * 2_500L
            val deviation = listOf(-1_000L, 0L, 1_000L)[index % 3]
            assertEquals(expected, clock.packet(expected + deviation, 120))
        }
    }

    @Test
    fun aDeviationBeyondTheResolutionStartsANewRunAtTheRawTimestamp() {
        val clock = MatroskaOpusClock(1_000_000)

        assertEquals(0L, clock.packet(0, 960))
        assertEquals(20_000L, clock.packet(21_000, 960))
        assertEquals(41_001L, clock.packet(41_001, 960))
        assertEquals(61_001L, clock.packet(62_001, 960))
    }

    @Test
    fun aFractionalMicrosecondResolutionIsNeverRoundedUpToHideALargerGap() {
        val clock = MatroskaOpusClock(1_000_999)
        assertEquals(0L, clock.packet(0, 960))
        assertEquals(20_000L, clock.packet(21_000, 960))
        assertEquals(41_001L, clock.packet(41_001, 960))

        val finer = MatroskaOpusClock(999)
        assertEquals(0L, finer.packet(0, 960))
        assertEquals(20_001L, finer.packet(20_001, 960))
    }

    @Test
    fun aCustomTimestampScaleChangesOnlyItsOwnResolution() {
        val clock = MatroskaOpusClock(250_500)

        assertEquals(100_000L, clock.packet(100_000, 960))
        assertEquals(120_000L, clock.packet(120_250, 960))
        assertEquals(140_251L, clock.packet(140_251, 960))
        assertEquals(160_251L, clock.packet(160_001, 960))
    }

    @Test
    fun invalidScalesAndPacketDurationsFail() {
        for (scale in listOf(0L, -1L, Long.MIN_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { MatroskaOpusClock(scale) }
        }
        for (frames in listOf(-120, 0, 1, 119, 121, 5761, 5880)) {
            assertThrows(IllegalArgumentException::class.java) { MatroskaOpusClock(1_000_000).packet(0, frames) }
        }
    }

    @Test
    fun backwardsAndDuplicateRawTimesFailEvenWhenTheResolutionCouldHideThem() {
        for (raw in listOf(100_000L, 99_999L)) {
            val clock = MatroskaOpusClock(30_000_000)
            clock.packet(100_000, 120)
            assertThrows(IllegalArgumentException::class.java) { clock.packet(raw, 960) }
        }
    }

    @Test
    fun anOverlapBeyondTheResolutionCannotDiscardDecodedSamples() {
        val clock = MatroskaOpusClock(1_000_000)
        clock.packet(0, 960)

        assertThrows(IllegalArgumentException::class.java) { clock.packet(18_999, 960) }
    }

    @Test
    fun timestampArithmeticFailsInsteadOfWrapping() {
        val clock = MatroskaOpusClock(1_000_001)
        val origin = Long.MAX_VALUE - 40_000L
        assertEquals(origin, clock.packet(origin, 960))
        assertEquals(origin + 20_000L, clock.packet(origin + 21_000L, 960))
        assertThrows(ArithmeticException::class.java) { clock.packet(Long.MAX_VALUE, 960) }

        val distant = MatroskaOpusClock(1_000_000)
        distant.packet(Long.MIN_VALUE, 960)
        assertThrows(ArithmeticException::class.java) { distant.packet(Long.MAX_VALUE, 960) }
        assertEquals(0L, MatroskaOpusClock(Long.MAX_VALUE).packet(0, 960))
    }

    @Test
    fun theTailAndTheDecoderClockAgreeOnAThreeSecondTrack() {
        for (origin in listOf(0L, 100_000L)) {
            val tail = OpusTail()
            val decoder = MatroskaOpusClock(1_000_000)
            var lastDecodedUs = 0L
            repeat(151) { index ->
                val rawUs = origin + index * 20_000L + if (index == 0) 0 else 1_000
                tail.append(rawUs, 960, paddingNs = if (index == 150) 13_500_000L else 0L)
                lastDecodedUs = decoder.packet(rawUs, 960)
            }
            val end = tail.end(codecDelayNs = 6_500_000)

            assertEquals(origin + 3_000_000L, end.presentationEndUs)
            assertEquals(lastDecodedUs, end.lastPacketTimeUs)
            assertEquals(648, end.discardFrames)
            assertEquals(1_000_000L, end.timestampScaleNs)
        }
    }

    @Test
    fun theDeclaredScaleReachesTheDecoderAlongsideTheCorrectedEnd() {
        val tail = OpusTail(timestampScaleNs = 250_500)
        tail.append(100_000, 960, paddingNs = 0)
        tail.append(120_250, 960, paddingNs = 13_500_000)
        val end = tail.end(codecDelayNs = 6_500_000)

        assertEquals(120_000L, end.presentationEndUs)
        assertEquals(250_500L, end.timestampScaleNs)
        val decoder = MatroskaOpusClock(end.timestampScaleNs)
        decoder.packet(100_000, 960)
        assertEquals(end.lastPacketTimeUs, decoder.packet(120_250, 960))
        assertThrows(IllegalArgumentException::class.java) { end.bound(null, 0) }
    }

    @Test
    fun theDeclaredEndKeepsTheSourceOriginAndAGenuineInteriorGap() {
        val tail = OpusTail()
        tail.append(100_000, 960, paddingNs = 0)
        tail.append(121_000, 960, paddingNs = 0)
        tail.append(165_000, 960, paddingNs = 13_500_000)
        val end = tail.end(codecDelayNs = 6_500_000)

        assertEquals(165_000L, end.lastPacketTimeUs)
        assertEquals(165_000L, end.presentationEndUs)
        assertEquals(150_000L, end.bound(150_000, 6_500_000))
    }

    @Test
    fun theIdentityKeepsRawTimestampsEvenWhenCorrectedClocksAgree() {
        val raw = PacketIdentity()
        val repeated = PacketIdentity()
        val corrected = PacketIdentity()
        val clock = MatroskaOpusClock(1_000_000)
        for (time in listOf(0L, 21_000L, 41_000L)) {
            val packet = byteArrayOf(0x78, 1, 2)
            raw.append(time, packet)
            repeated.append(time, packet)
            corrected.append(clock.packet(time, 960), packet)
        }
        val digest = raw.finish()

        assertArrayEquals(digest, repeated.finish())
        assertFalse(digest.contentEquals(corrected.finish()))
    }

    @Test
    fun invalidTimingStaysWithItsTailUntilTheEndIsAskedFor() {
        val invalid = OpusTail()
        invalid.append(100_000, 960, paddingNs = 0)
        invalid.append(99_999, 960, paddingNs = 0)
        assertThrows(IllegalStateException::class.java) { invalid.end(0) }

        val valid = OpusTail()
        valid.append(100_000, 960, paddingNs = 0)
        assertEquals(120_000L, valid.end(0).presentationEndUs)
    }
}
