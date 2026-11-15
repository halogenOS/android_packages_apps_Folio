// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.music

import java.time.Instant
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.history.VideoEditHistory
import org.halogenos.apps.folio.edit.plan.AddedLane
import org.halogenos.apps.folio.edit.plan.AudioProcessorSpec
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.GainRamp
import org.halogenos.apps.folio.edit.plan.OriginalLane
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.duration
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.plan
import org.halogenos.apps.folio.edit.testing.reread
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.resultSpan
import org.halogenos.apps.folio.edit.testing.roundTripped
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.tools.audio.AudioLevel
import org.halogenos.apps.folio.edit.tools.audio.AudioVolumeModule
import org.halogenos.apps.folio.edit.tools.audio.AudioVolumeState
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.edit.video.InputRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicModuleTest {
    private val facts = videoFacts(everySecond(10), seconds(10))
    private val withAudio = videoFacts(everySecond(10), seconds(10), audio = true)
    private val input =
        InputRef(ContentUri("content://audio/1"), size = 100, Instant.ofEpochMilli(20), name = "Tone", digest = null)
    private val video = VideoDocument(cutsOf(seconds(10)))

    private fun level(volumePerMille: Int = 1_000, fadeInUs: Long = 0, fadeOutUs: Long = 0) =
        AudioLevel(Gain(volumePerMille), Fades(duration(fadeInUs), duration(fadeOutUs)))

    private fun added(
        offsetUs: Long = 0,
        loop: Boolean = false,
        level: AudioLevel = AudioLevel(),
        duckingPerMille: Int = 0,
        replacesOriginal: Boolean = false,
    ) = AddedAudio(
        input,
        length = duration(seconds(4)),
        trimEnd = duration(seconds(3)),
        trimStart = duration(seconds(1)),
        offset = result(offsetUs),
        loop = loop,
        level = level,
        ducking = Gain(duckingPerMille),
        replacesOriginal = replacesOriginal,
    )

    private fun VideoDocument.music(added: AddedAudio?) = with(MusicModule, EditScope.Whole, MusicState(added))

    @Test
    fun `the clip plays for the length of its trim from its offset and ends with the result`() {
        assertEquals(resultSpan(seconds(1), seconds(3)), added(offsetUs = seconds(1)).clip(result(seconds(10))))
        assertEquals(resultSpan(seconds(1), 2_500_000), added(offsetUs = seconds(1)).clip(result(2_500_000)))
    }

    @Test
    fun `a looping clip plays until the end of the result`() {
        val clip = added(offsetUs = seconds(1), loop = true).clip(result(seconds(10)))
        assertEquals(resultSpan(seconds(1), seconds(10)), clip)
    }

    @Test
    fun `a clip that starts at or after the end of the result has no interval`() {
        assertNull(added(offsetUs = seconds(10)).clip(result(seconds(10))))
        assertNull(added(offsetUs = seconds(11), loop = true).clip(result(seconds(10))))
    }

    @Test
    fun `the added lane carries its placement level and ducking`() {
        val state = AddedAudio(
            input,
            length = duration(seconds(4)),
            trimEnd = duration(2_500_000),
            trimStart = duration(500_000),
            offset = result(seconds(1)),
            loop = true,
            level = level(volumePerMille = 500, fadeInUs = 200_000),
            ducking = Gain(700),
        )
        val audio = requireNotNull(facts.plan(video.music(state), MusicModule).audio)
        assertNull(audio.original)
        val expected = AddedLane(
            input,
            trimStart = duration(500_000),
            trimEnd = duration(2_500_000),
            offset = result(seconds(1)),
            loop = true,
            processors = listOf(
                AudioProcessorSpec.Ramp(resultSpan(seconds(1), seconds(10)), GainRamp.steady(Gain(500))),
                AudioProcessorSpec.Ramp(resultSpan(seconds(1), 1_200_000), GainRamp.FADE_IN),
                AudioProcessorSpec.Duck(Gain(700)),
            ),
        )
        assertEquals(expected, audio.added)
    }

    @Test
    fun `replacing the original silences it in the plan and keeps its volume state`() {
        val quieter = AudioVolumeState(level(volumePerMille = 400))
        val document = video.with(AudioVolumeModule, EditScope.Whole, quieter).music(added(replacesOriginal = true))
        assertEquals(quieter, document.modules[AudioVolumeModule, EditScope.Whole])
        val silenced = AudioProcessorSpec.Ramp(resultSpan(0, seconds(10)), GainRamp.steady(Gain.SILENT))
        val original = withAudio.plan(document, AudioVolumeModule, MusicModule).audio?.original?.processors.orEmpty()
        assertTrue(silenced in original)
    }

    @Test
    fun `added audio that does not replace the original keeps it as it is`() {
        val original = withAudio.plan(video.music(added()), MusicModule).audio?.original
        assertEquals(OriginalLane(emptyList()), original)
    }

    @Test
    fun `removing the music restores the original audio`() {
        val removed = video.music(added(replacesOriginal = true)).music(null)
        assertEquals(withAudio.plan(video, MusicModule).audio, withAudio.plan(removed, MusicModule).audio)
    }

    @Test
    fun `an added audio state round trips with its input`() {
        val state = MusicState(added(offsetUs = seconds(1), loop = true, duckingPerMille = 800))
        assertEquals(state, MusicModule.roundTripped(state))
        assertEquals(MusicState(), MusicModule.roundTripped(MusicState()))
    }

    @Test
    fun `an added audio input round trips through a draft with its module state`() {
        val document = video.with(MusicModule, EditScope.Whole, MusicState(added()))
        val draft = VideoDraft(document)
        assertEquals(DraftRead.Restored(draft), facts.reread(draft, MusicModule))
        assertEquals(listOf(input), document.inputs)
    }

    @Test
    fun `replacement changes one history entry and removes the old input`() {
        val second = input.copy(uri = ContentUri("content://audio/2"), name = "Other")
        val old = video.music(AddedAudio(input, duration(seconds(2)), trimEnd = duration(seconds(2))))
        val history = VideoEditHistory(old)
        val updated = old.music(AddedAudio(second, duration(seconds(3)), trimEnd = duration(seconds(3))))
        history.change(updated)
        assertEquals(listOf(second), updated.inputs)
        assertTrue(history.undo())
        assertEquals(old, history.document)
        assertEquals(emptyList<InputRef>(), old.music(null).inputs)
    }

    @Test
    fun `state rejects invalid trim and controls`() {
        val short = duration(1)
        val two = duration(2)
        val invalid = listOf<() -> Any>(
            { AddedAudio(input, short, trimEnd = two) },
            { AddedAudio(input, two, trimEnd = two, trimStart = two) },
            { AddedAudio(input, two, trimEnd = two, ducking = Gain(1_001)) },
            { AudioLevel(Gain(AudioLevel.LOUDEST.perMille + 1)) },
        )
        for (create in invalid) assertThrows(IllegalArgumentException::class.java) { create() }
        assertEquals(MusicState(), video.modules.effective(MusicModule, EditScope.Whole))
    }
}
