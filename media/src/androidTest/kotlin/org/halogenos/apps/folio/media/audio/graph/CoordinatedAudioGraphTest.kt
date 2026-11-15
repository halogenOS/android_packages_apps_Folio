// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.dsp.audio.FrameCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CoordinatedAudioGraphTest {
    private val format = monoAt(48_000)

    @Test
    fun aShortAddedLaneDoesNotHoldBackTheOriginal() = runBlocking {
        val spec = plainOriginal.copy(added = addedLane(seconds(0.0), seconds(0.0), seconds(0.1), loop = false))
        CollectedGraph(spec, LaneFormats(original = format, added = format)).use { collected ->
            val graph = collected.graph
            val original = launch(Dispatchers.Default) {
                var start = 0L
                while (start < 10_000) {
                    val frames = minOf(1_024L, 10_000 - start).toInt()
                    graph.process(GraphLane.ORIGINAL, block(frames, 1f), FrameCount(start))
                    start += frames
                }
                graph.finishLane(GraphLane.ORIGINAL)
            }
            val added = launch(Dispatchers.Default) {
                graph.process(GraphLane.ADDED, block(1_024, 0.5f), FrameCount(0))
                graph.finishLane(GraphLane.ADDED)
            }
            joinAll(original, added)
            graph.finish()

            val output = collected.output
            assertEquals(10_000, output.sumOf { it.frames })
            assertTrue(output.contiguousFrom(0))
            assertEquals(1.5f, output.first().samples.first(), 0f)
            assertEquals(1f, output.last().samples.last(), 0f)
        }
    }
}
