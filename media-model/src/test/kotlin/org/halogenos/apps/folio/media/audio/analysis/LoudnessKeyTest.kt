// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Decibels
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.Loudness
import org.halogenos.apps.folio.edit.plan.OriginalLane
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LoudnessKeyTest {
    private val ramp = AudioProcessorSpec.Ramp(
        ResultInterval(ResultTime(0), ResultTime(1_000_000)),
        GainRamp(Gain.UNITY, Gain(500)),
    )
    private val oneSecond = timeline(start = 0)
    private val plain = AudioGraphSpec(original = OriginalLane(emptyList()), added = null)
    private val tone =
        InputRef(ContentUri("content://audio/1"), size = 100, modified = null, name = "Tone", digest = null)
    private val added = AddedLane(
        input = tone,
        trimStart = MediaDuration.ZERO,
        trimEnd = MediaDuration(1_000),
        offset = ResultTime.START,
        loop = false,
        processors = listOf(AudioProcessorSpec.Duck(Gain(500))),
    )

    private fun timeline(start: Long) =
        ResultTimeline.of(CutPlan(listOf(SourceInterval(SourceTime(start), SourceTime(1_000_000)))))

    private fun AudioGraphSpec.digest(on: ResultTimeline = oneSecond) = LoudnessKey.of(on, this).digest

    @Test
    fun `the key describes the mixed input and ignores the master processors`() {
        val input = plain.copy(original = OriginalLane(listOf(ramp)))
        val normalized =
            input.copy(master = listOf(AudioProcessorSpec.Normalize(Loudness.Measured(Decibels.of(7)))))
        assertEquals(input.digest(), normalized.digest())
        assertEquals(LoudnessKey.of(oneSecond, input), LoudnessKey.of(oneSecond, normalized))
    }

    @Test
    fun `every input processor changes the key`() {
        val ramped = plain.copy(original = OriginalLane(listOf(ramp)))
        assertNotEquals(plain.digest(), ramped.digest())
        val changed = plain.copy(original = OriginalLane(listOf(ramp.copy(ramp = GainRamp(Gain.UNITY, Gain(501))))))
        assertNotEquals(ramped.digest(), changed.digest())
    }

    @Test
    fun `the result timeline changes the key`() {
        assertNotEquals(plain.digest(), plain.digest(on = timeline(start = 100_000)))
    }

    @Test
    fun `placement, looping and content of added audio change the key`() {
        val mixed = plain.copy(added = added)
        assertNotEquals(mixed.digest(), plain.copy(added = added.copy(offset = ResultTime(10))).digest())
        assertNotEquals(mixed.digest(), plain.copy(added = added.copy(loop = true)).digest())
        val first = added.copy(input = tone.copy(size = null, digest = "a".repeat(64)))
        val second = added.copy(input = tone.copy(size = null, digest = "b".repeat(64)))
        assertNotEquals(plain.copy(added = first).digest(), plain.copy(added = second).digest())
    }
}
