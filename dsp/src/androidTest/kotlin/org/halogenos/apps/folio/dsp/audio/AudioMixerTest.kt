// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.halogenos.apps.folio.dsp.NativeCallException
import org.halogenos.apps.folio.dsp.NativeFailure
import org.halogenos.apps.folio.edit.plan.Gain
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioMixerTest {
    private val mono = ChannelCount(1)

    private fun block(vararg samples: Float) =
        FloatPcm(mono, samples.size).apply {
            this.samples.put(samples)
            frames = samples.size
        }

    @Test
    fun lanesAreSummedOnceEveryLaneHasSamples() {
        val mixed = mutableListOf<Float>()
        val output = FloatPcm(mono, 8)
        val collect = { pcm: FloatPcm -> repeat(pcm.frames) { mixed += pcm.samples.get(it) } }
        AudioMixer(LaneCount(2), MixerLane(0), SampleRate(48_000), mono).use { mixer ->
            mixer.process(MixerLane(0), block(1f, 2f, 3f), output, collect)
            assertEquals(emptyList<Float>(), mixed)
            mixer.process(MixerLane(1), block(10f, 20f), output, collect)
            mixer.finish(output, collect)
        }
        assertArrayEquals(floatArrayOf(11f, 22f, 3f), mixed.toFloatArray(), 0f)
    }

    @Test
    fun theOriginalLaneIsRefusedForDucking() {
        AudioMixer(LaneCount(2), MixerLane(0), SampleRate(48_000), mono).use { mixer ->
            val failure = assertThrows(NativeCallException::class.java) { mixer.duck(MixerLane(0), Gain(500)) }
            assertEquals(NativeFailure.ORIGINAL_LANE, failure.failure)
        }
    }
}
