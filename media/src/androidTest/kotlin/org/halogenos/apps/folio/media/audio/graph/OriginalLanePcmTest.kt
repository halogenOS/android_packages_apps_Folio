// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.nio.ByteBuffer
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.TimelineSpan
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OriginalLanePcmTest {
    private val slow = pcm16At(1_000)
    private val fourMilliseconds = keptSpans(0L to 4_000L)

    private class Window(val buffer: ByteBuffer, val frames: Int, val timeUs: Long)

    private fun window(timeUs: Long, vararg samples: Short) = Window(int16(*samples), samples.size, timeUs)

    private fun lane(
        timeline: ResultTimeline,
        windows: List<Window>,
        format: DecodedPcmFormat = slow,
        spec: AudioGraphSpec = plainOriginal,
        silence: TerminalSilence = TerminalSilence.WHEN_EMPTY,
        first: Long = 0,
        resumeAfter: Int? = null,
    ): List<ResultPcm> = runBlocking {
        CollectedGraph(spec, LaneFormats(original = format.pcm, added = null), first).use { collected ->
            OriginalLanePcm(timeline, format, spec, collected.graph, silence).use { lane ->
                windows.forEachIndexed { index, window ->
                    lane.append(window.buffer, SourceWindow(offset = 0, frames = window.frames, timeUs = window.timeUs))
                    if (index == resumeAfter) lane.resume()
                }
                lane.finish()
            }
            collected.graph.finish()
            collected.output.toList()
        }
    }

    @Test
    fun decodedAudioIsNotExtendedToTheVideoDuration() {
        val output = lane(fourMilliseconds, listOf(window(1_000, 100, -200)))
        assertArrayEquals(shortArrayOf(0, 100, -200), output.int16Samples())
    }

    @Test
    fun aTrackWithoutAudioBecomesSilenceForTheWholeResult() {
        assertArrayEquals(ShortArray(4), lane(fourMilliseconds, emptyList()).int16Samples())
    }

    @Test
    fun thePreviewPadsFromItsStartThroughTheResult() {
        val output = lane(
            fourMilliseconds,
            listOf(window(2_000, 50)),
            silence = TerminalSilence.THROUGH_RESULT,
            first = 2,
        )
        assertArrayEquals(shortArrayOf(50, 0), output.int16Samples())
        assertTrue(output.contiguousFrom(2))
    }

    @Test
    fun aResumeDropsPrerollBeforeTheFramesPlaced() {
        val windows = listOf(window(0, 10, 20), window(0, 10, 20, 30, 40))
        assertArrayEquals(shortArrayOf(10, 20, 30, 40), lane(fourMilliseconds, windows, resumeAfter = 0).int16Samples())
    }

    @Test
    fun everyKeptSpanContributesItsSourceFrames() {
        val output = lane(keptSpans(0L to 2_000L, 4_000L to 6_000L), listOf(window(0, 10, 20, 30, 40, 50, 60)))
        assertArrayEquals(shortArrayOf(10, 20, 50, 60), output.int16Samples())
    }

    @Test
    fun speedChangesFillTheResultDurationWithOrWithoutKeepingThePitch() {
        val format = pcm16At(48_000)
        val second = SourceInterval(SourceTime(0), SourceTime(1_000_000))
        val timeline = ResultTimeline(listOf(TimelineSpan(second, ResultTime.START, Rate(200))))
        val windows = (0 until 50).map { Window(constantInt16(960, 8_192), 960, it * 20_000L) }
        for (keepsPitch in listOf(true, false)) {
            val spec = originalWith(AudioProcessorSpec.Stretch(Rate(200), keepsPitch, resultSpan(0.0, 0.5)))
            val output = lane(timeline, windows, format = format, spec = spec)
            assertEquals(24_000, output.sumOf { it.frames })
            assertTrue(output.contiguousFrom(0))
        }
    }
}
