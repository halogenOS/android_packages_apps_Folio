// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import android.media.AudioFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.halogenos.apps.folio.dsp.NativeCallException
import org.halogenos.apps.folio.dsp.NativeFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoudnessMeterTest {
    private val mono = ChannelCount(1)
    private val rate = SampleRate(48_000)

    @Test
    fun anInfiniteSampleIsRefused() {
        LoudnessMeter(rate, ChannelLayout.of(mono, AudioFormat.CHANNEL_OUT_MONO)).use { meter ->
            val block = FloatPcm(mono, 1).apply {
                samples.put(Float.POSITIVE_INFINITY)
                frames = 1
            }
            val failure = assertThrows(NativeCallException::class.java) { meter.append(block) }
            assertEquals(NativeFailure.NON_FINITE_SAMPLE, failure.failure)
        }
    }

    @Test
    fun surroundWithSoundOnlyInTheLowFrequencyChannelMeasuresAsSilence() {
        val surround = ChannelCount(6)
        val layout = ChannelLayout.of(surround, AudioFormat.CHANNEL_OUT_5POINT1)
        val lowFrequencyChannel = 3
        LoudnessMeter(rate, layout).use { meter ->
            val block = FloatPcm(surround, rate.hertz).apply {
                repeat(rate.hertz) { frame -> samples.put(frame * surround.value + lowFrequencyChannel, 0.5f) }
                frames = rate.hertz
            }
            meter.append(block)
            assertEquals(LoudnessReading.Silent, meter.measure())
        }
    }
}
