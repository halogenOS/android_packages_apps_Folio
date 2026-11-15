// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Decibels
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.Loudness
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioGraphTest {
    private val format = monoAt(48_000)
    private val originalOnly = LaneFormats(original = format, added = null)
    private val mixed = plainOriginal.copy(added = addedLane(seconds(0.0), seconds(0.0), seconds(1.0), loop = false))

    @Test
    fun theOutputOfAPlainGraphDoesNotDependOnHowTheInputIsSplit() {
        fun processed(chunks: List<Int>): List<ResultPcm> = AudioGraph(plainOriginal, originalOnly, FrameCount(0)).use {
            chunks.flatMapIndexed { index, frames -> it.process(GraphLane.ORIGINAL, block(frames, index + 1f)) } +
                it.finishLane(GraphLane.ORIGINAL) + it.finish()
        }
        val whole = processed(listOf(11))
        val chunked = processed(listOf(1, 4, 2, 3, 1))
        assertEquals(11, chunked.sumOf { it.frames })
        assertTrue(chunked.contiguousFrom(0))
        assertArrayEquals(FloatArray(11) { 1f }, whole.samples(), 0f)
        assertArrayEquals(floatArrayOf(1f, 2f, 2f, 2f, 2f, 3f, 3f, 4f, 4f, 4f, 5f), chunked.samples(), 0f)
    }

    @Test
    fun aGainChangeAppliesFromTheNextInputBlock() {
        AudioGraph(plainOriginal, originalOnly, FrameCount(0)).use { graph ->
            assertArrayEquals(FloatArray(8) { 1f }, graph.process(GraphLane.ORIGINAL, block(8, 1f)).samples(), 0f)
            graph.update(originalWith(AudioProcessorSpec.Ramp(resultSpan(0.0, 1.0), GainRamp.steady(Gain(500)))))
            assertArrayEquals(FloatArray(8) { 0.5f }, graph.process(GraphLane.ORIGINAL, block(8, 1f)).samples(), 0f)
        }
    }

    @Test
    fun aMixedGraphKeepsBufferedInputAcrossAnUpdate() {
        AudioGraph(mixed, LaneFormats(original = format, added = format), FrameCount(0)).use { graph ->
            assertEquals(emptyList<ResultPcm>(), graph.process(GraphLane.ORIGINAL, block(8, 1f)))
            graph.update(mixed.copy(master = listOf(AudioProcessorSpec.Normalize(Loudness.Measured(Decibels(0))))))
            val output = graph.process(GraphLane.ADDED, block(8, 1f))
            assertArrayEquals(FloatArray(8) { 2f }, output.samples(), 0f)
        }
    }

    @Test
    fun addedAudioAtAnotherRateIsResampledToTheRateOfTheOriginal() {
        AudioGraph(mixed, LaneFormats(original = format, added = monoAt(24_000)), FrameCount(0)).use { graph ->
            val output = graph.process(GraphLane.ORIGINAL, block(4_800, 0.5f)) +
                graph.process(GraphLane.ADDED, block(2_400, 0.25f)) +
                graph.finishLane(GraphLane.ADDED) +
                graph.finishLane(GraphLane.ORIGINAL) +
                graph.finish()
            assertEquals(4_800, output.sumOf { it.frames })
            assertTrue(output.contiguousFrom(0))
        }
    }
}
