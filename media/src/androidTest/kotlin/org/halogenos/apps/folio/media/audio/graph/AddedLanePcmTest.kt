// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AddedLanePcmTest {
    private val format = pcm16At(1_000)
    private val level = 1_000.toShort()

    private fun added(lane: AddedLane, result: MediaDuration, loops: Int): Pair<List<ResultPcm>, Boolean> =
        runBlocking {
            val spec = AudioGraphSpec(original = null, added = lane)
            CollectedGraph(spec, LaneFormats(original = null, added = format.pcm)).use { collected ->
                val pcm = AddedLanePcm(lane, format, result, collected.graph)
                repeat(loops) {
                    if (!pcm.complete) {
                        pcm.append(constantInt16(3_000, level), SourceWindow(offset = 0, frames = 3_000, timeUs = 0))
                        if (lane.loop) pcm.nextLoop()
                    }
                }
                val complete = pcm.complete
                pcm.finish()
                collected.graph.finish()
                collected.output.toList() to complete
            }
        }

    @Test
    fun offsetTrimAndLoopsShareOneResultClock() {
        val lane = addedLane(offset = seconds(0.5), trimStart = seconds(1.0), trimEnd = seconds(2.0), loop = true)
        val samples = added(lane, seconds(4.5), loops = 3).first.samples().toList()
        assertEquals(4_500, samples.size)
        assertTrue(samples.take(500).all { it == 0f })
        assertTrue(samples.subList(500, 3_500).all { it != 0f })
        assertTrue(samples.drop(3_500).all { it == 0f })
    }

    @Test
    fun audioThatDoesNotLoopStopsAtTheResultEnd() {
        val lane = addedLane(offset = seconds(0.5), trimStart = seconds(0.0), trimEnd = seconds(3.0), loop = false)
        val (output, complete) = added(lane, seconds(2.0), loops = 1)
        assertEquals(2_000, output.sumOf { it.frames })
        assertTrue(output.contiguousFrom(0))
        assertTrue(complete)
    }

    @Test
    fun anOffsetPastTheResultLeavesOnlySilence() {
        val lane = addedLane(offset = seconds(3.0), trimStart = seconds(0.0), trimEnd = seconds(3.0), loop = false)
        val output = added(lane, seconds(2.0), loops = 1).first
        assertEquals(2_000, output.sumOf { it.frames })
        assertTrue(output.samples().all { it == 0f })
    }
}
