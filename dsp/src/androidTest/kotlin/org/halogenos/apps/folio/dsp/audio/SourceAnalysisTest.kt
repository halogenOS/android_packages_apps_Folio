// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.time.Duration
import org.halogenos.apps.folio.core.video.MediaDuration
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SourceAnalysisTest {
    private val mono = ChannelCount(1)
    private val rate = SampleRate(1_000)

    private fun block(vararg samples: Float) =
        FloatPcm(mono, samples.size).apply {
            this.samples.put(samples)
            frames = samples.size
        }

    @Test
    fun waveformKeepsTheExtremesOfEachTenMillisecondWindow() {
        val peaks = WaveformBuilder(rate, mono).use { builder ->
            builder.append(block(-0.5f, 0.25f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f), start = Duration.ZERO)
            builder.peaks(MediaDuration.ofMilliseconds(20))
        }
        assertEquals(2, peaks.windows)
        val extremes = listOf(peaks.minimum(0, 0), peaks.maximum(0, 0), peaks.maximum(1, 0))
        assertEquals(listOf<Short>(-16_384, 8_192, 32_767), extremes)
    }

    @Test
    fun rmsWindowsReachTheDuration() {
        val windows = RmsBuilder(rate, mono).use { builder ->
            builder.append(block(*FloatArray(50) { 1f }), start = Duration.ZERO)
            builder.covering(MediaDuration.ofMilliseconds(120))
        }
        assertEquals(listOf(1.0, 0.0, 0.0), windows.meanSquares)
    }
}
