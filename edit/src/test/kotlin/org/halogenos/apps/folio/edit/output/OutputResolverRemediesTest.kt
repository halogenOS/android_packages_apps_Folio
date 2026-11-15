// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.edit.testing.FakeEncoderCaps
import org.halogenos.apps.folio.edit.testing.conditions
import org.halogenos.apps.folio.edit.testing.encodedFacts
import org.halogenos.apps.folio.edit.testing.fakeEncoder
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputResolverRemediesTest {
    private val hardware = fakeEncoder(name = "hardware")
    private val software = fakeEncoder(name = "software", hardware = false)

    private fun resolve(
        preset: OutputPreset,
        caps: FakeEncoderCaps,
        facts: SourceFacts = encodedFacts(3840, 2160, channels = null),
    ) = OutputResolver.resolve(preset, conditions(facts, caps))

    private fun remedies(resolution: OutputResolution) = (resolution as OutputResolution.Unwritable).remedies

    @Test
    fun `a request that an encoder can write offers no change`() {
        assertTrue(resolve(OutputPreset.Original, FakeEncoderCaps(listOf(hardware))) is OutputResolution.Writable)
    }

    @Test
    fun `an unwritable request offers every change after which an encoder writes it`() {
        val caps = FakeEncoderCaps(listOf(hardware)) { frame, rate -> frame.longSide <= 1280 || rate <= FrameRate(24) }
        assertEquals(
            listOf(
                OutputRemedy.FrameRateCap(FrameRate(24)),
                OutputRemedy.Size(ShortSide(720)),
                OutputRemedy.Size(ShortSide(480)),
            ),
            remedies(resolve(OutputPreset.Original, caps)),
        )
    }

    @Test
    fun `a software encoder is offered only where a preset leaves it out`() {
        val caps = FakeEncoderCaps(listOf(software))
        val source = encodedFacts(channels = null)
        assertEquals(OutputRemedy.SoftwareEncoder, remedies(resolve(OutputPreset.Original, caps, source)).first())
        val custom = resolve(OutputPreset.Custom(), caps, source) as OutputResolution.Writable
        assertEquals(software, custom.output.encoder)
    }

    @Test
    fun `no change is offered when no encoder exists`() {
        assertTrue(remedies(resolve(OutputPreset.Custom(), FakeEncoderCaps(emptyList()))).isEmpty())
    }

    @Test
    fun `a remedy keeps the size and codec the smaller preset asked for`() {
        val hevcSource = encodedFacts(3840, 2160, codec = VideoCodec.HEVC, channels = null)
        val unwritable = resolve(OutputPreset.Smaller, FakeEncoderCaps(listOf(software)), hevcSource)
        val requested = (unwritable as OutputResolution.Unwritable).requested
        val smaller = OutputPreset.Custom(CodecChoice.AVC, shortSide = ShortSide(1080))
        assertEquals(smaller, requested)
        assertEquals(smaller, OutputRemedy.SoftwareEncoder.applyTo(requested))
        val thirty = FrameRate(30)
        assertEquals(smaller.copy(fpsCap = thirty), OutputRemedy.FrameRateCap(thirty).applyTo(requested))
        assertEquals(smaller.copy(shortSide = ShortSide(720)), OutputRemedy.Size(ShortSide(720)).applyTo(requested))
    }
}
