// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

import java.util.Random
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DelayedCopyTest {
    private val source = FloatArray(4_096) { sin(2 * PI * 0.03 * it * it / 4_096).toFloat() }

    @Test
    fun `a delayed noisy band-limited copy is found at its exact lag`() {
        for (lag in listOf(0, 1, 777, 2_048)) {
            val output = FloatArray(source.size + 3_000)
            smoothed(source).copyInto(output, lag)
            addNoise(output, seed = lag.toLong(), level = 0.1)
            val found = findDelayedCopy(source, output)
            assertTrue("lag $lag gave $found", found is DelayedCopy.Found)
            assertEquals(lag.toLong(), (found as DelayedCopy.Found).copy.lag)
        }
    }

    @Test
    fun `two equally strong copies leave the lag ambiguous`() {
        val output = FloatArray(source.size * 2 + 1_000)
        source.copyInto(output, 300)
        source.indices.forEach { output[it + 300 + 1_600] += source[it] }
        val found = findDelayedCopy(source, output)
        assertTrue("$found", found is DelayedCopy.Ambiguous)
        val lags = (found as DelayedCopy.Ambiguous).let { setOf(it.copy.lag, it.rival.lag) }
        assertEquals(setOf(300L, 1_900L), lags)
    }

    @Test
    fun `an inverted copy is no copy at its lag`() {
        val output = FloatArray(source.size + 2_000)
        source.forEachIndexed { index, sample -> output[index + 500] = -sample }
        val found = findDelayedCopy(source, output)
        assertTrue("$found", found !is DelayedCopy.Found)
    }

    @Test
    fun `silence, a constant level and unrelated noise hold no copy`() {
        val silent = FloatArray(source.size + 2_000)
        assertEquals(DelayedCopy.Absent(best = null), findDelayedCopy(source, silent))
        assertEquals(DelayedCopy.Absent(best = null), findDelayedCopy(FloatArray(source.size), source))
        val constant = FloatArray(source.size + 2_000) { 0.5f }
        assertTrue(findDelayedCopy(source, constant) !is DelayedCopy.Found)
        val noise = FloatArray(source.size + 2_000).also { addNoise(it, seed = 7, level = 1.0) }
        assertTrue(findDelayedCopy(source, noise) !is DelayedCopy.Found)
    }

    @Test
    fun `an output shorter than the source is searched at every lag it overlaps`() {
        val output = source.copyOfRange(0, 1_000)
        val found = findDelayedCopy(source, output)
        assertTrue("$found", found is DelayedCopy.Found)
        assertEquals(0L, (found as DelayedCopy.Found).copy.lag)
    }

    private fun smoothed(signal: FloatArray): FloatArray = FloatArray(signal.size) { index ->
        (-2..2).sumOf { offset -> signal.getOrElse(index + offset) { 0f }.toDouble() }.toFloat() / 5
    }

    private fun addNoise(output: FloatArray, seed: Long, level: Double) {
        val random = Random(seed)
        output.indices.forEach { output[it] += (random.nextGaussian() * level).toFloat() }
    }
}
