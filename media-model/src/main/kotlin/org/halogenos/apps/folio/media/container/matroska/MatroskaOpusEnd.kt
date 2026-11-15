// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.time.TickRounding
import org.halogenos.apps.folio.core.time.ticksAt

data class MatroskaOpusEnd(
    val lastPacketTimeUs: Long,
    val lastPacketFrames: Int,
    val discardFrames: Int,
    val codecDelayNs: Long,
    val presentationEndUs: Long,
    val timestampScaleNs: Long = MatroskaOpusClock.DEFAULT_TIMESTAMP_SCALE_NS,
) {
    fun bound(existingEndUs: Long?, expectedCodecDelayNs: Long): Long {
        require(codecDelayNs == expectedCodecDelayNs) { "The Opus codec delay changed" }
        return existingEndUs?.let { minOf(it, presentationEndUs) } ?: presentationEndUs
    }

    companion object {
        fun paddingFrames(paddingNs: Long, packetFrames: Int): Int {
            require(paddingNs >= 0) { "Leading DiscardPadding is not supported" }
            require(packetFrames in 1..OpusPacket.MAX_FRAMES) { "An Opus packet cannot last $packetFrames samples" }
            val padding = paddingNs.nanoseconds
            val frames = padding.ticksAt(OpusPacket.SAMPLE_RATE, TickRounding.NEAREST)
            require(frames <= packetFrames) { "DiscardPadding exceeds its Opus packet" }
            val earliest = (padding - 1.nanoseconds).coerceAtLeast(Duration.ZERO)
            val framesWithinOneNanosecond = earliest.ticksAt(OpusPacket.SAMPLE_RATE, TickRounding.UP)..
                (padding + 1.nanoseconds).ticksAt(OpusPacket.SAMPLE_RATE, TickRounding.DOWN)
            require(frames in framesWithinOneNanosecond) {
                "DiscardPadding of $paddingNs ns is no sample boundary"
            }
            return frames.toInt()
        }

        fun of(
            timeUs: Long,
            packetFrames: Int,
            paddingNs: Long,
            codecDelayNs: Long,
            timestampScaleNs: Long = MatroskaOpusClock.DEFAULT_TIMESTAMP_SCALE_NS,
        ): MatroskaOpusEnd {
            require(codecDelayNs >= 0) { "An Opus codec delay is never negative" }
            require(timestampScaleNs > 0) { "A Matroska TimestampScale is positive" }
            val discarded = paddingFrames(paddingNs, packetFrames)
            val startUs = Math.subtractExact(timeUs, codecDelayNs.nanoseconds.inWholeMicroseconds)
            val keptUs = OpusPacket.durationOf(packetFrames - discarded).inWholeMicroseconds
            return MatroskaOpusEnd(
                lastPacketTimeUs = timeUs,
                lastPacketFrames = packetFrames,
                discardFrames = discarded,
                codecDelayNs = codecDelayNs,
                presentationEndUs = Math.addExact(startUs, keptUs),
                timestampScaleNs = timestampScaleNs,
            )
        }
    }
}
