// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.halogenos.apps.folio.edit.video.Rate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioStageTest {
    private val stereo = ChannelCount(2)

    private fun AudioStage.framesFor(inputFrames: Int): Int {
        val input = FloatPcm(stereo, inputFrames).apply {
            samples.put(FloatArray(inputFrames * 2) { (it % 7) / 7f })
            frames = inputFrames
        }
        val output = FloatPcm(stereo, 256)
        var total = 0
        process(input, output) { total += it.frames }
        finish(output) { total += it.frames }
        return total
    }

    @Test
    fun doubleSpeedHalvesTheFrames() {
        AudioStage.speedChange(Rate(200), stereo, outputFrames = FrameCount(10_000)).use {
            assertEquals(500, it.framesFor(1_000))
        }
    }

    @Test
    fun resamplingToAHigherRateAddsFramesInProportion() {
        AudioStage.resampler(SampleRate(32_000), SampleRate(48_000), stereo).use {
            assertEquals(1_500, it.framesFor(1_000))
        }
    }

    @Test
    fun pitchKeepingStretchStopsAtTheRequestedLength() {
        AudioStage.pitchKeepingStretch(SampleRate(48_000), Rate(150), stereo, outputFrames = FrameCount(1_000)).use {
            assertEquals(1_000, it.framesFor(4_800))
        }
    }

    @Test
    fun closedStageRefusesWork() {
        val stage = AudioStage.speedChange(Rate(50), stereo, outputFrames = FrameCount(100))
        stage.close()
        assertThrows(IllegalStateException::class.java) { stage.framesFor(10) }
    }
}
