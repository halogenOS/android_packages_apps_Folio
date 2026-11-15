// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class KeptFramesTest {
    private val frames = FrameIndex.of(LongArray(10) { it * 100L }, syncTimes = longArrayOf(0, 500))

    private val kept = keep(sourceSpan(0, 300), sourceSpan(500, 800))

    private fun keep(vararg spans: SourceInterval) = KeptFrames(frames, ResultTimeline.of(CutPlan(spans.toList())))

    private val KeptFrames.sourceFrames: List<Int> get() = (0 until count).map { sourceFrame(it).index }

    private val KeptFrames.resultTimes: List<Long> get() = (0 until count).map { resultTime(it).us }

    @Test
    fun `kept frames follow the spans in result order`() {
        assertEquals(listOf(0, 1, 2, 5, 6, 7), kept.sourceFrames)
        assertEquals(listOf(0L, 100, 200, 300, 400, 500), kept.resultTimes)
        assertEquals(4, kept.keptAt(source(600)))
        assertNull(kept.keptAt(source(400)))
        assertEquals(listOf(0L, 100, 200, 500, 600, 700), (0 until kept.frames.count).map { kept.sourceTime(it).us })
    }

    @Test
    fun `a removed frame leads to the next kept frame`() {
        assertEquals(3, kept.firstFrom(source(300)))
        assertEquals(3, kept.firstFrom(source(500)))
        assertNull(kept.firstFrom(source(800)))
        assertEquals(3, kept.atOrAfter(ResultTime(250)))
        assertNull(kept.atOrAfter(ResultTime(501)))
    }

    @Test
    fun `play starts at the next kept frame and over from the start at the end`() {
        assertEquals(1, kept.playStart(source(100)))
        assertEquals(3, kept.playStart(source(400)))
        assertEquals(0, kept.playStart(source(700)))
        assertEquals(0, kept.playStart(source(900)))
    }

    @Test
    fun `a join is the first kept frame after removed frames`() {
        assertEquals(3, kept.joinAfter(0))
        assertEquals(3, kept.joinAfter(2))
        assertNull(kept.joinAfter(3))
    }

    @Test
    fun `touching spans form no join and a span without a frame adds none`() {
        val touching = keep(sourceSpan(0, 200), sourceSpan(200, 300), sourceSpan(310, 390), sourceSpan(700, 800))
        assertEquals(listOf(0, 1, 2, 7), touching.sourceFrames)
        assertEquals(listOf(0L, 100, 200, 380), touching.resultTimes)
        assertEquals(3, touching.joinAfter(0))
        assertNull(touching.joinAfter(3))
    }

    @Test
    fun `spans without a frame start hold nothing to show`() {
        assertThrows(IllegalArgumentException::class.java) { keep(sourceSpan(10, 90)) }
    }

    @Test
    fun `a frame rate cap keeps the same frames as the export`() {
        val capped = KeptFrames(frames, ResultTimeline.of(CutPlan(listOf(sourceSpan(0, 1_000)))), FrameRate(2_000))
        assertEquals(listOf(0, 5), capped.sourceFrames)
        assertEquals(listOf(0L, 500), capped.resultTimes)
        assertNull(capped.joinAfter(0))
    }

    @Test
    fun `faster playback keeps the frames the nominal rate retains`() {
        val faster = ResultTimeline(listOf(TimelineSpan(sourceSpan(0, 1_000), ResultTime.START, Rate(200))))
        val kept = KeptFrames(frames, faster)
        assertEquals(listOf(0, 2, 4, 6, 8), kept.sourceFrames)
        assertEquals(listOf(0L, 100, 200, 300, 400), kept.resultTimes)
        assertNull(kept.joinAfter(0))
        assertEquals(SourceTime(800), kept.sourceTime(kept.count - 1))
    }
}
