// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import kotlin.math.ceil
import kotlin.math.roundToLong
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec

enum class QualityTier {
    LOWER,
    RECOMMENDED,
    HIGHER,
}

data class BitrateAdvice(val recommended: BitRate, val range: ClosedRange<BitRate>, val step: BitRate) {
    init {
        require(recommended in range) { "The recommendation lies in the range" }
    }

    fun tier(video: BitRate): QualityTier =
        when {
            video.bitsPerSecond * 4 < recommended.bitsPerSecond * 3 -> QualityTier.LOWER
            video.bitsPerSecond * 2 <= recommended.bitsPerSecond * 3 -> QualityTier.RECOMMENDED
            else -> QualityTier.HIGHER
        }

    companion object {
        private const val SMALLER_BITS_PER_PIXEL = 0.04
        private const val RULER_STEPS = 40
        private val STEP_FACTORS = listOf(1L, 2L, 5L)
        private const val DECADE = 10L

        fun of(
            facts: SourceFacts,
            frame: PixelSize,
            codec: VideoCodec,
            encoderRange: ClosedRange<BitRate>,
        ): BitrateAdvice {
            val range = encoderRange.inWholeKbps()
            val recommended = facts.videoBitRate.bitsPerSecond * facts.pixelRatio(frame) * codec.relativeBitrate
            return BitrateAdvice(inWholeKbps(recommended).coerceIn(range), range, rulerStep(range))
        }

        fun original(facts: SourceFacts): BitRate = inWholeKbps(facts.videoBitRate.bitsPerSecond.toDouble())

        fun smaller(
            facts: SourceFacts,
            frame: PixelSize,
            rate: FrameRate,
            encoderRange: ClosedRange<BitRate>,
        ): BitRate {
            val half = facts.videoBitRate.bitsPerSecond * facts.pixelRatio(frame) / 2
            val floor = frame.pixels * rate.perSecond * SMALLER_BITS_PER_PIXEL
            return inWholeKbps(maxOf(half, floor)).coerceIn(encoderRange.inWholeKbps())
        }

        private fun SourceFacts.pixelRatio(frame: PixelSize): Double = frame.pixels.toDouble() / video.size.pixels

        private fun inWholeKbps(bitsPerSecond: Double): BitRate =
            BitRate.ofKbps((bitsPerSecond / BitRate.BITS_PER_KILOBIT).roundToLong().coerceAtLeast(1))

        private fun ClosedRange<BitRate>.inWholeKbps(): ClosedRange<BitRate> {
            val lowest = maxOf(1, ceil(start.bitsPerSecond.toDouble() / BitRate.BITS_PER_KILOBIT).toLong())
            return BitRate.ofKbps(lowest)..BitRate.ofKbps(maxOf(lowest, endInclusive.wholeKbps))
        }

        private fun rulerStep(range: ClosedRange<BitRate>): BitRate {
            val kbps = range.endInclusive.wholeKbps - range.start.wholeKbps + 1
            val minimum = maxOf(1L, ceil(kbps.toDouble() / RULER_STEPS).toLong())
            val step = generateSequence(1L) { it * DECADE }
                .flatMap { magnitude -> STEP_FACTORS.map { it * magnitude } }
                .first { it >= minimum }
            return BitRate.ofKbps(step)
        }
    }
}

val SourceFacts.videoBitRate: BitRate
    get() = video.bitRate ?: BitRate(
        (tracks[videoIndex].samples.bytes * Byte.SIZE_BITS / duration.inSeconds)
            .toLong().coerceAtLeast(1),
    )
