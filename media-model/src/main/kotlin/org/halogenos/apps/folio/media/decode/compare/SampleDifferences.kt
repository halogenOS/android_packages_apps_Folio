// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.compare

import java.nio.ByteBuffer
import kotlin.math.abs

private const val SAMPLE_MASK = 0xff

data class SampleDifference(val max: Int, val mean: Double) {
    val matches: Boolean get() = max <= MATCHING_MAX_STEPS && mean <= MATCHING_MEAN_STEPS

    private companion object {
        const val MATCHING_MAX_STEPS = 2
        const val MATCHING_MEAN_STEPS = 0.5
    }
}

class SampleDifferences {
    private var max = 0
    private var sum = 0L
    private var count = 0L

    val difference: SampleDifference get() = SampleDifference(max, if (count == 0L) 0.0 else sum.toDouble() / count)

    fun add(first: ByteBuffer, second: ByteBuffer, samplesPerPixel: Int = 1, compared: Int = samplesPerPixel) {
        require(first.remaining() == second.remaining()) { "Compared frames hold as many samples" }
        require(compared in 1..samplesPerPixel) { "Compare 1 to $samplesPerPixel samples of a pixel, not $compared" }
        for (index in 0 until first.remaining()) {
            if (index % samplesPerPixel >= compared) continue
            val difference = abs(first.sampleAt(first.position() + index) - second.sampleAt(second.position() + index))
            max = maxOf(max, difference)
            sum += difference
            count++
        }
    }

    private fun ByteBuffer.sampleAt(index: Int): Int = get(index).toInt() and SAMPLE_MASK
}
