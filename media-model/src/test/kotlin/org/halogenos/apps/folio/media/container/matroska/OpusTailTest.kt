// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class OpusTailTest {
    @Test
    fun paddingConvertsDeclaredSamplesWithoutRoundingArbitraryDurations() {
        assertEquals(648, MatroskaOpusEnd.paddingFrames(13_500_000, 960))
        assertEquals(0, MatroskaOpusEnd.paddingFrames(0, 960))
        assertEquals(960, MatroskaOpusEnd.paddingFrames(20_000_000, 960))
        assertEquals(1, MatroskaOpusEnd.paddingFrames(20_833, 960))
        assertEquals(1, MatroskaOpusEnd.paddingFrames(20_834, 960))
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.paddingFrames(20_835, 960) }
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.paddingFrames(10_000, 960) }
    }

    @Test
    fun paddingRejectsNegativeAndExcessPaddingUpToTheLargestValue() {
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.paddingFrames(-1, 960) }
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.paddingFrames(20_020_833, 960) }
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.paddingFrames(0, 0) }
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.paddingFrames(0, 5761) }
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.paddingFrames(Long.MAX_VALUE, 960) }
    }

    @Test
    fun theDeclaredEndUsesThePacketClockTheCodecDelayAndOnlyKeptSamples() {
        assertEquals(
            MatroskaOpusEnd(3_001_000, 960, 648, 6_500_000, 3_001_000),
            MatroskaOpusEnd.of(
                timeUs = 3_001_000,
                packetFrames = 960,
                paddingNs = 13_500_000,
                codecDelayNs = 6_500_000,
            ),
        )
        assertEquals(3_251_000L, MatroskaOpusEnd.of(3_251_000, 960, 13_500_000, 6_500_000).presentationEndUs)
        assertEquals(-6_500L, MatroskaOpusEnd.of(0, 960, 20_000_000, 6_500_000).presentationEndUs)
    }

    @Test
    fun theDeclaredEndQuantizesTheDelayToWholeMicroseconds() {
        assertEquals(15L, MatroskaOpusEnd.of(0, 1, 0, 5_999).presentationEndUs)
        assertEquals(Long.MAX_VALUE, MatroskaOpusEnd.of(Long.MAX_VALUE - 20_000, 960, 0, 0).presentationEndUs)
        assertThrows(ArithmeticException::class.java) { MatroskaOpusEnd.of(Long.MAX_VALUE, 960, 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { MatroskaOpusEnd.of(0, 960, 0, -1) }
    }

    @Test
    fun aBoundKeepsAnEarlierEndAndNeedsTheSameCodecDelay() {
        val end = MatroskaOpusEnd.of(3_001_000, 960, 13_500_000, 6_500_000)

        assertEquals(3_001_000L, end.bound(null, 6_500_000))
        assertEquals(3_001_000L, end.bound(3_008_000, 6_500_000))
        assertEquals(2_500_000L, end.bound(2_500_000, 6_500_000))
        assertThrows(IllegalArgumentException::class.java) { end.bound(3_008_000, 0) }
    }

    @Test
    fun unpaddedPacketsAndOneFinalPaddingHaveADeclaredEnd() {
        val tail = OpusTail()
        tail.append(0, 960, paddingNs = 0)
        tail.append(21_000, 960, paddingNs = 0)
        tail.append(41_000, 960, paddingNs = 13_500_000)
        assertEquals(40_000L, tail.end(6_500_000).presentationEndUs)

        val unpadded = OpusTail()
        unpadded.append(250_000, 960, paddingNs = 0)
        assertEquals(263_500L, unpadded.end(6_500_000).presentationEndUs)
    }

    @Test
    fun paddingThatTheTailCannotPlaceFailsTheEnd() {
        val cases = mapOf(
            OpusTailProblem.LEADING_PADDING to listOf(0L to -20_833L, 21_000L to 0L),
            OpusTailProblem.INTERMEDIATE_PADDING to listOf(0L to 13_500_000L, 21_000L to 0L),
        )
        for ((problem, packets) in cases) {
            val tail = OpusTail()
            packets.forEach { (time, padding) -> tail.append(time, 960, padding) }
            assertEquals(problem, assertThrows(OpusTailFailure::class.java) { tail.end(0) }.problem)
        }
    }

    @Test
    fun aRejectedTrackFailsOnlyWhenItsEndIsAskedFor() {
        val tail = OpusTail()
        tail.reject(OpusTailProblem.DUPLICATE_PADDING)
        tail.append(0, 960, paddingNs = 0)

        val failure = assertThrows(OpusTailFailure::class.java) { tail.end(0) }
        assertEquals(OpusTailProblem.DUPLICATE_PADDING, failure.problem)
    }

    @Test
    fun ambiguousPacketTimesAndAnEmptyTrackFail() {
        for (nextTime in listOf(0L, -1L)) {
            val tail = OpusTail()
            tail.append(0, 960, paddingNs = 0)
            tail.append(nextTime, 960, paddingNs = 0)
            assertEquals(OpusTailProblem.UNCLOCKED, assertThrows(OpusTailFailure::class.java) { tail.end(0) }.problem)
        }
        assertThrows(IllegalStateException::class.java) { OpusTail().end(0) }
    }

    @Test
    fun tailPaddingCannotTruncateTheSamplesOfAnEarlierPacket() {
        val tail = OpusTail()
        tail.append(0, 960, paddingNs = 0)
        tail.append(10_000, 960, paddingNs = 20_000_000)

        assertThrows(IllegalStateException::class.java) { tail.end(0) }
    }

    @Test
    fun theIdentityCoversOrderTimeSizeAndEveryPayloadByte() {
        fun digest(vararg packets: Pair<Long, ByteArray>): ByteArray = PacketIdentity().apply {
            packets.forEach { (time, bytes) -> append(time, bytes) }
            assertEquals(packets.size.toLong(), count)
        }.finish()
        val first = 0L to byteArrayOf(1, 2)
        val second = 20_000L to byteArrayOf(3)
        val original = digest(first, second)

        assertArrayEquals(original, digest(first, second))
        assertFalse(original.contentEquals(digest(second, first)))
        assertFalse(original.contentEquals(digest(1L to first.second, second)))
        assertFalse(original.contentEquals(digest(first, 20_000L to byteArrayOf(4))))
        assertFalse(original.contentEquals(digest(0L to byteArrayOf(1), 20_000L to byteArrayOf(2, 3))))
        assertThrows(IllegalArgumentException::class.java) { PacketIdentity().append(0, byteArrayOf()) }
    }
}
