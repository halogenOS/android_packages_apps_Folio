// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.audio

import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.ModuleStates
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Decibels
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.Loudness
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.plan.OriginalLane
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.duration
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.exportTo
import org.halogenos.apps.folio.edit.testing.removing
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.resultSpan
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.splitting
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.edit.video.SplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioModulesTest {
    private val durationUs = seconds(10)
    private val facts = videoFacts(everySecond(10), durationUs, audio = true)
    private val whole = VideoDocument(cutsOf(durationUs))
    private val removedMiddle = cutsOf(durationUs).splitting(seconds(4)).splitting(seconds(6))
        .removing(sourceSpan(seconds(4), seconds(6)))

    private val registry =
        ModuleRegistry(listOf(AudioVolumeModule, AudioJoinsModule, AudioNormalizeModule, RemoveAudioModule))

    private fun state(volumePerMille: Int = 1_000, fadeInUs: Long = 0, fadeOutUs: Long = 0, muted: Boolean = false) =
        AudioVolumeState(AudioLevel(Gain(volumePerMille), Fades(duration(fadeInUs), duration(fadeOutUs))), muted)

    private fun ramp(startUs: Long, endUs: Long, startGain: Int, endGain: Int) =
        AudioProcessorSpec.Ramp(resultSpan(startUs, endUs), GainRamp(Gain(startGain), Gain(endGain)))

    private val identity = AudioGraphSpec(OriginalLane(emptyList()), added = null)

    private fun plan(
        document: VideoDocument,
        target: PlanTarget = PlanTarget.Preview,
        loudness: LoudnessLookup = LoudnessLookup.PENDING,
    ) = RenderPlanner(document, facts, registry).plan(target, loudness)

    private fun processors(document: VideoDocument) = plan(document).audio?.original?.processors

    private fun <S : ModuleState> roundTrip(module: EditModule<S>, state: S, stored: String) {
        assertEquals(Json.parseToJsonElement(stored), Json.encodeToJsonElement(module.state.serializer, state))
        assertEquals(state, Json.decodeFromString(module.state.serializer, stored))
    }

    @Test
    fun `defaults remove stored entries`() {
        val states = ModuleStates.EMPTY
            .with(AudioVolumeModule, EditScope.Whole, state(volumePerMille = 1_500))
            .with(AudioVolumeModule, EditScope.Whole, AudioVolumeState())
            .with(AudioJoinsModule, EditScope.Whole, AudioJoinsState(smooth = false))
            .with(AudioJoinsModule, EditScope.Whole, AudioJoinsState())
            .with(AudioNormalizeModule, EditScope.Whole, AudioNormalizeState(on = true))
            .with(AudioNormalizeModule, EditScope.Whole, AudioNormalizeState())
            .with(RemoveAudioModule, EditScope.Whole, RemoveAudioState(removed = true))
            .with(RemoveAudioModule, EditScope.Whole, RemoveAudioState())
        assertFalse(states.isNotEmpty())
    }

    @Test
    fun `every audio state round trips exactly`() {
        roundTrip(
            AudioVolumeModule,
            state(1_250, fadeInUs = 100_000, fadeOutUs = 200_000, muted = true),
            """{"level":{"volume":1250,"fades":{"fadeIn":100000,"fadeOut":200000}},"muted":true}""",
        )
        roundTrip(AudioJoinsModule, AudioJoinsState(false), """{"smooth":false}""")
        roundTrip(AudioNormalizeModule, AudioNormalizeState(true), """{"on":true}""")
        roundTrip(RemoveAudioModule, RemoveAudioState(true), """{"removed":true}""")
    }

    @Test
    fun `splitting propagates part volume to both halves`() {
        val states = ModuleStates.EMPTY.with(AudioVolumeModule, EditScope.Part(sourceSpan(0, durationUs)), state(1_500))
        val divided = VideoDocument(cutsOf(durationUs), states)
            .split(cutsOf(durationUs).splitAt(facts.frames, source(seconds(4))) as SplitResult.Splits)
        for (half in listOf(sourceSpan(0, seconds(4)), sourceSpan(seconds(4), durationUs))) {
            assertEquals(state(1_500), divided.modules[AudioVolumeModule, EditScope.Part(half)])
        }
    }

    @Test
    fun `an uncut document has the identity audio graph`() {
        assertEquals(identity, plan(whole).audio)
    }

    @Test
    fun `default joins ramp out to a discontinuity and back in by the same length`() {
        val (out, back) = processors(VideoDocument(removedMiddle)).orEmpty().map { it as AudioProcessorSpec.Ramp }
        val join = result(seconds(4))
        assertEquals(GainRamp.FADE_OUT, out.ramp)
        assertEquals(GainRamp.FADE_IN, back.ramp)
        assertEquals(join, out.span.end)
        assertEquals(join, back.span.start)
        assertEquals(out.span.duration, back.span.duration)
        assertFalse(out.span.duration.isZero)
        assertTrue(out.span.duration <= duration(seconds(4)) / 2)
    }

    @Test
    fun `a contiguous split and disabled joins have no ramps`() {
        assertEquals(identity, plan(VideoDocument(cutsOf(durationUs).splitting(seconds(4)))).audio)
        val disabled = VideoDocument(removedMiddle).with(AudioJoinsModule, EditScope.Whole, AudioJoinsState(false))
        assertEquals(identity, plan(disabled).audio)
    }

    @Test
    fun `join ramps clamp to half the shorter span`() {
        val cuts = cutsOf(durationUs).splitting(6_000).splitting(10_000).removing(sourceSpan(6_000, 10_000))
        assertEquals(
            listOf(ramp(3_000, 6_000, 1_000, 0), ramp(6_000, 9_000, 0, 1_000)),
            processors(VideoDocument(cuts)),
        )
    }

    @Test
    fun `volume mute and fades use absolute result times`() {
        val louder = state(1_500, fadeInUs = seconds(1), fadeOutUs = seconds(2))
        val document = whole.with(AudioVolumeModule, EditScope.Whole, louder)
        assertEquals(
            listOf(
                ramp(0, seconds(10), 1_500, 1_500),
                ramp(0, seconds(1), 0, 1_000),
                ramp(seconds(8), seconds(10), 1_000, 0),
            ),
            processors(document),
        )
        val muted = document.with(AudioVolumeModule, EditScope.Whole, louder.copy(muted = true))
        assertEquals(listOf(ramp(0, seconds(10), 0, 0)), processors(muted))
    }

    @Test
    fun `a part volume replaces the whole volume in the result range of its part`() {
        val part = EditScope.Part(sourceSpan(seconds(4), durationUs))
        val document = VideoDocument(cutsOf(durationUs).splitting(seconds(4)))
            .with(AudioVolumeModule, EditScope.Whole, state(1_500))
            .with(AudioVolumeModule, part, state(500))
        assertEquals(
            listOf(
                ramp(0, seconds(10), 1_500, 1_500).copy(excluded = listOf(resultSpan(seconds(4), seconds(10)))),
                ramp(seconds(4), seconds(10), 500, 500),
            ),
            processors(document),
        )
    }

    @Test
    fun `overlong part fades stay inside the part`() {
        val part = EditScope.Part(sourceSpan(seconds(4), seconds(5)))
        val document = VideoDocument(cutsOf(durationUs).splitting(seconds(4)).splitting(seconds(5)))
            .with(AudioVolumeModule, part, state(fadeInUs = seconds(5), fadeOutUs = seconds(5)))
        assertEquals(listOf(ramp(seconds(4), seconds(5), 0, 1_000)), processors(document))
    }

    @Test
    fun `normalize adds a measured master gain without changing the input graph`() {
        val document = whole.with(AudioNormalizeModule, EditScope.Whole, AudioNormalizeState(on = true))
        val gain = Loudness.Measured(Decibels(5_021))
        val measured = plan(document, exportTo(), loudness = { _, _ -> gain })
        assertEquals(listOf(AudioProcessorSpec.Normalize(gain)), measured.audio?.master)
        assertEquals(plan(document).audio?.copy(master = emptyList()), measured.audio?.copy(master = emptyList()))
    }

    @Test
    fun `remove audio leaves the result without audio`() {
        assertNull(plan(whole.with(RemoveAudioModule, EditScope.Whole, RemoveAudioState(true))).audio)
    }
}
