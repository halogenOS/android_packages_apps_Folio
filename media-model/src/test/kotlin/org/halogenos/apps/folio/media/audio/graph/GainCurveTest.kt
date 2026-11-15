// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.graph

import java.nio.FloatBuffer
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Decibels
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.Loudness
import org.halogenos.apps.folio.edit.video.Rate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GainCurveTest {
    private val rate = SampleRate(1_000)

    private fun span(startMs: Long, endMs: Long) = ResultInterval(milliseconds(startMs), milliseconds(endMs))

    private fun milliseconds(value: Long) = ResultTime.START + MediaDuration.ofMilliseconds(value)

    private fun fadeIn(startMs: Long, endMs: Long, excluded: List<ResultInterval> = emptyList()) =
        AudioProcessorSpec.Ramp(span(startMs, endMs), GainRamp.FADE_IN, excluded)

    private fun GainCurve.over(first: Long, frames: Int): FloatArray {
        val target = FloatBuffer.allocate(frames)
        scale(FloatBuffer.wrap(FloatArray(frames) { 1f }), target, frames = frames, channels = 1, firstFrame = first)
        return target.array()
    }

    @Test
    fun `a ramp acts on absolute result frames inside its span only`() {
        val curve = GainCurve.of(listOf(fadeIn(101, 105)), rate)
        assertArrayEquals(floatArrayOf(1f, 0f, 0.25f, 0.5f, 0.75f, 1f, 1f), curve.over(first = 100, frames = 7), 0f)
    }

    @Test
    fun `excluded parts of a ramp keep unity gain`() {
        val curve = GainCurve.of(listOf(fadeIn(100, 104, excluded = listOf(span(101, 103)))), rate)
        assertArrayEquals(floatArrayOf(0f, 1f, 1f, 0.75f), curve.over(first = 100, frames = 4), 0f)
    }

    @Test
    fun `the gain does not depend on how the frames are split into blocks`() {
        val curve = GainCurve.of(listOf(fadeIn(52, 56), AudioProcessorSpec.Ramp(span(50, 58), GainRamp.FADE_OUT)), rate)
        val whole = curve.over(first = 50, frames = 8)
        val chunked = listOf(1, 3, 2, 2).runningFold(50L) { start, frames -> start + frames }.zipWithNext()
            .map { (start, end) -> curve.over(first = start, frames = (end - start).toInt()) }
            .reduce { earlier, later -> earlier + later }
        assertArrayEquals(whole, chunked, 0f)
    }

    @Test
    fun `measured loudness scales by its amplitude and pending loudness keeps unity`() {
        val louder = GainCurve.of(listOf(AudioProcessorSpec.Normalize(Loudness.Measured(Decibels.of(20)))), rate)
        assertEquals(10f, louder.gainAt(0), 0.0001f)
        assertTrue(GainCurve.of(listOf(AudioProcessorSpec.Normalize(Loudness.Pending)), rate).unity)
    }

    @Test
    fun `stretches and ducking leave the gain curve at unity`() {
        val untouched = listOf(
            AudioProcessorSpec.Stretch(Rate(200), keepsPitch = true, span = span(0, 10)),
            AudioProcessorSpec.Duck(Gain(500)),
        )
        assertTrue(GainCurve.of(untouched, rate).unity)
        assertFalse(GainCurve.of(listOf(fadeIn(0, 10)), rate).unity)
    }
}
