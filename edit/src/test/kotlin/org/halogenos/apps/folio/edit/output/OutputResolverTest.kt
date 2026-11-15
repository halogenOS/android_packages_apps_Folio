// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.testing.EIGHT_BIT_PROFILE
import org.halogenos.apps.folio.edit.testing.FakeEncoderCaps
import org.halogenos.apps.folio.edit.testing.TEN_BIT_PROFILE
import org.halogenos.apps.folio.edit.testing.UnusableCombination
import org.halogenos.apps.folio.edit.testing.conditions
import org.halogenos.apps.folio.edit.testing.encodedFacts
import org.halogenos.apps.folio.edit.testing.fakeEncoder
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.PixelAspect
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputResolverTest {
    private val avc = fakeEncoder(name = "avc")
    private val hevc = fakeEncoder(name = "hevc", codec = VideoCodec.HEVC)
    private val av1 = fakeEncoder(name = "av1", codec = VideoCodec.AV1)
    private val main10 = fakeEncoder(name = "hevc10", codec = VideoCodec.HEVC, profiles = setOf(TEN_BIT_PROFILE))

    private fun resolve(
        preset: OutputPreset,
        facts: SourceFacts = encodedFacts(),
        caps: FakeEncoderCaps = FakeEncoderCaps(listOf(avc, hevc, av1)),
        graphics: GraphicsCheck = GraphicsCheck.Available(GraphicsCapacity { true }),
        pixelPasses: Boolean = false,
    ) = OutputResolver.resolve(preset, conditions(facts, caps, graphics, pixelPasses))

    private fun writable(
        preset: OutputPreset,
        facts: SourceFacts = encodedFacts(),
        caps: FakeEncoderCaps = FakeEncoderCaps(listOf(avc, hevc, av1)),
        graphics: GraphicsCheck = GraphicsCheck.Available(GraphicsCapacity { true }),
        pixelPasses: Boolean = false,
    ) = resolve(preset, facts, caps, graphics, pixelPasses) as OutputResolution.Writable

    private fun refused(refusal: RenderRefusal) = setOf(OutputAdjustment.SizeRefused(refusal))

    private fun shortSide(pixels: Int?) = pixels?.let(::ShortSide)

    private fun workingSetWithin(limit: ByteSize) =
        GraphicsCheck.Available(GraphicsCapacity { it.pixels * RGBA8_WORKING_BYTES <= limit.bytes })

    @Test
    fun `the original keeps the source codec size rate and bitrate`() {
        val source = encodedFacts(codec = VideoCodec.HEVC)
        val result = writable(OutputPreset.Original, source)
        assertEquals(VideoCodec.HEVC, result.output.settings.codec)
        assertEquals(OutputGeometry.of(source.video), result.geometry)
        assertEquals(BitRate.ofKbps(12_000), result.output.settings.videoBitrate)
        assertNull(result.output.settings.shortSide)
        assertNull(result.output.settings.fpsCap)
        assertTrue(result.adjustments.isEmpty())
    }

    @Test
    fun `smaller uses hardware hevc and half the scaled bitrate with a pixel floor`() {
        val result = writable(OutputPreset.Smaller, encodedFacts(3840, 2160, bitRate = 20_000_000))
        assertEquals(VideoCodec.HEVC, result.output.settings.codec)
        assertEquals(ShortSide(1080), result.output.settings.shortSide)
        assertEquals(PixelSize(1920, 1080), result.geometry.frame)
        assertEquals(BitRate.ofKbps(2_500), result.output.settings.videoBitrate)
        assertFalse(result.output.softwareOnly)
    }

    @Test
    fun `presets never choose a software only codec but an explicit custom choice can`() {
        val softwareHevc = fakeEncoder(name = "software-hevc", codec = VideoCodec.HEVC, hardware = false)
        val caps = FakeEncoderCaps(listOf(avc, softwareHevc))
        val source = encodedFacts(codec = VideoCodec.HEVC)
        assertEquals(VideoCodec.AVC, writable(OutputPreset.Original, source, caps).output.settings.codec)
        assertEquals(VideoCodec.AVC, writable(OutputPreset.Smaller, source, caps).output.settings.codec)
        val custom = writable(OutputPreset.Custom(CodecChoice.HEVC), source, caps)
        assertEquals(VideoCodec.HEVC, custom.output.settings.codec)
        assertTrue(custom.output.softwareOnly)
        assertEquals(setOf(OutputAdjustment.CodecChanged), resolve(OutputPreset.Original, source, caps).adjustments)
    }

    @Test
    fun `an upscale is limited only by what the encoder writes`() {
        val result = writable(OutputPreset.Custom(shortSide = ShortSide(2160)), encodedFacts(640, 360))
        assertEquals(ShortSide(2160), result.output.settings.shortSide)
        assertEquals(PixelSize(3840, 2160), result.geometry.frame)
        assertTrue(result.adjustments.isEmpty())
    }

    @Test
    fun `the original short side is the display short side`() {
        val anamorphic = encodedFacts(aspect = PixelAspect(1, 2))
        val result = writable(OutputPreset.Custom(shortSide = ShortSide(1440)), anamorphic)
        assertEquals(ShortSide(960), result.originalShortSide)
        assertEquals(PixelSize(1440, 1620), result.geometry.frame)
    }

    @Test
    fun `a rejected size falls back to the next smaller supported size`() {
        val caps = FakeEncoderCaps(listOf(avc)) { frame, _ -> frame.longSide <= 1920 }
        val result = writable(OutputPreset.Custom(shortSide = ShortSide(2160)), caps = caps)
        assertEquals(ShortSide(1080), result.output.settings.shortSide)
        assertEquals(setOf(OutputAdjustment.SizeUnsupported), result.adjustments)
    }

    @Test
    fun `the size choices contain only sizes the selected encoder supports`() {
        val caps = FakeEncoderCaps(listOf(avc)) { frame, _ -> frame.longSide <= 2560 }
        val result = writable(OutputPreset.Custom(shortSide = ShortSide(720)), caps = caps)
        assertEquals(listOf(null, 480, 720, 1440).map(::shortSide), result.shortSideChoices)
        assertEquals(ShortSide(1080), result.originalShortSide)
    }

    @Test
    fun `the encoder alignment applies before the size support is checked`() {
        val aligned = fakeEncoder(name = "aligned", alignment = FrameAlignment(16, 32))
        val result =
            writable(OutputPreset.Custom(shortSide = ShortSide(720)), caps = FakeEncoderCaps(listOf(aligned)))
        assertEquals(PixelSize(1280, 704), result.geometry.frame)
        assertEquals(aligned, result.output.encoder)
        assertEquals(setOf(OutputAdjustment.SizeUnsupported), result.adjustments)
    }

    @Test
    fun `an unavailable or unusable codec falls back to the same codec and then avc`() {
        val source = encodedFacts(codec = VideoCodec.HEVC)
        val caps = FakeEncoderCaps(listOf(avc, hevc))
        val same = writable(OutputPreset.Custom(CodecChoice.AV1), source, caps)
        assertEquals(VideoCodec.HEVC, same.output.settings.codec)
        assertEquals(listOf(CodecChoice.SAME, CodecChoice.AVC, CodecChoice.HEVC), same.codecChoices)
        assertEquals(setOf(OutputAdjustment.CodecChanged), same.adjustments)

        val profiles = listOf(ProfileChoice.Default, ProfileChoice.Specific(EIGHT_BIT_PROFILE))
        val unusable = profiles.mapTo(HashSet()) { profile ->
            UnusableCombination("hevc", profile, ShortSide(1080), EncoderInput.FLEXIBLE_YUV)
        }
        val unusableHevc = FakeEncoderCaps(listOf(avc, hevc), unusable)
        val fallback = writable(OutputPreset.Custom(CodecChoice.HEVC), source, unusableHevc)
        assertEquals(VideoCodec.AVC, fallback.output.settings.codec)
        assertEquals(listOf(CodecChoice.AVC), fallback.codecChoices)
        assertEquals(setOf(OutputAdjustment.CodecChanged), fallback.adjustments)
    }

    @Test
    fun `frame rate audio and explicit bitrate requests are reconciled without rescaling the bitrate`() {
        val capped = writable(
            OutputPreset.Custom(
                shortSide = ShortSide(720),
                videoBitrate = BitRate.ofKbps(18_000),
                fpsCap = FrameRate(24),
                audioBitrate = BitRate.ofKbps(320),
            ),
        )
        assertEquals(BitRate.ofKbps(18_000), capped.output.settings.videoBitrate)
        assertEquals(FrameRate(24), capped.output.settings.fpsCap)
        assertEquals(BitRate.ofKbps(256), capped.output.settings.audioBitrate)
        assertNull(writable(OutputPreset.Custom(fpsCap = FrameRate(60))).output.settings.fpsCap)
        val silent = writable(OutputPreset.Custom(audioBitrate = BitRate.ofKbps(256)), encodedFacts(channels = null))
        assertNull(silent.output.settings.audioBitrate)
        val above = writable(OutputPreset.Custom(videoBitrate = BitRate.ofKbps(30_000)))
        assertEquals(BitRate.ofKbps(20_000), above.output.settings.videoBitrate)
    }

    @Test
    fun `an audio choice fits every output track layout`() {
        val mono = encodedFacts(channels = 1)
        val mixed = mono.copy(tracks = mono.tracks + encodedFacts(channels = 2).tracks.last())
        val requested = OutputPreset.Custom(audioBitrate = BitRate.ofKbps(320))
        assertEquals(BitRate.ofKbps(128), writable(requested, mixed).output.settings.audioBitrate)
    }

    @Test
    fun `custom offers frame rate caps below the source rate and audio bitrates every track layout allows`() {
        val mono = encodedFacts(channels = 1)
        val mixed = mono.copy(tracks = mono.tracks + encodedFacts(channels = 2).tracks.last())
        val custom = writable(OutputPreset.Custom(), mixed)
        assertEquals(listOf(FrameRate(24)), custom.frameRateCapChoices)
        assertEquals(listOf(BitRate.ofKbps(128)), custom.audioBitrateChoices)
        assertEquals(AUDIO_BITRATE_CHOICES, writable(OutputPreset.Custom()).audioBitrateChoices)
        assertTrue(writable(OutputPreset.Custom(), encodedFacts(channels = null)).audioBitrateChoices.isEmpty())
    }

    @Test
    fun `a resize returns to the original when graphics cannot render it`() {
        val settings = OutputPreset.Custom(shortSide = ShortSide(720))
        val refusals = mapOf(
            RenderRefusal.GRAPHICS_CHECK_FAILED to GraphicsCheck.Failed,
            RenderRefusal.PAST_GRAPHICS_LIMIT to GraphicsCheck.Available(GraphicsCapacity { it.longSide <= 1000 }),
        )
        for ((refusal, graphics) in refusals) {
            val result = writable(settings, graphics = graphics)
            assertEquals(OutputGeometry.of(encodedFacts().video), result.geometry)
            assertNull(result.output.settings.shortSide)
            assertEquals(listOf(null), result.shortSideChoices)
            assertEquals(refused(refusal), result.adjustments)
        }
    }

    @Test
    fun `a numeric size never repeats the original size`() {
        val result = writable(OutputPreset.Custom(shortSide = ShortSide(720)))
        assertEquals(ShortSide(1080), result.originalShortSide)
        assertEquals(listOf(null, 480, 720, 1440, 2160).map(::shortSide), result.shortSideChoices)
    }

    @Test
    fun `fallback encoders support the selected aligned frame`() {
        val aligned = fakeEncoder(name = "aligned", alignment = FrameAlignment(2, 32))
        val result =
            writable(OutputPreset.Custom(shortSide = ShortSide(720)), caps = FakeEncoderCaps(listOf(avc, aligned)))
        assertEquals(PixelSize(1280, 720), result.geometry.frame)
        assertEquals(avc, result.output.encoder)
        assertTrue(result.output.alternates.isEmpty())
    }

    @Test
    fun `a resize above the working set of the graphics returns to the original`() {
        val result = writable(
            OutputPreset.Custom(shortSide = ShortSide(1080)),
            encodedFacts(2560, 1440),
            graphics = workingSetWithin(64.mebibytes * 2 / 5),
        )
        assertNull(result.output.settings.shortSide)
        assertEquals(PixelSize(2560, 1440), result.geometry.frame)
        assertEquals(listOf(null), result.shortSideChoices)
        assertEquals(refused(RenderRefusal.PAST_GRAPHICS_LIMIT), result.adjustments)
    }

    @Test
    fun `a resize checks the working set of the source as well as of the output`() {
        val result = writable(
            OutputPreset.Custom(shortSide = ShortSide(1080)),
            encodedFacts(3840, 2160),
            graphics = workingSetWithin(64.mebibytes),
        )
        assertNull(result.output.settings.shortSide)
        assertEquals(PixelSize(3840, 2160), result.geometry.frame)
        assertEquals(listOf(null), result.shortSideChoices)
    }

    @Test
    fun `a source the graphics cannot read returns a resize to the original`() {
        val source = encodedFacts(layout = null)
        val result = writable(OutputPreset.Custom(shortSide = ShortSide(720)), source)
        assertNull(result.output.settings.shortSide)
        assertEquals(listOf(null), result.shortSideChoices)
        assertEquals(refused(RenderRefusal.UNREADABLE_LAYOUT), result.adjustments)
    }

    @Test
    fun `the original alignment cannot introduce a resize without graphics`() {
        val aligned = fakeEncoder(name = "aligned", alignment = FrameAlignment(16, 16))
        val source = encodedFacts(1400, 900)
        val caps = FakeEncoderCaps(listOf(aligned))
        val result = resolve(OutputPreset.Original, source, caps, graphics = GraphicsCheck.Failed)
        assertTrue(result is OutputResolution.Unwritable)
    }

    @Test
    fun `a preset without a hardware encoder is unsupported`() {
        val result = resolve(
            OutputPreset.Smaller,
            caps = FakeEncoderCaps(listOf(fakeEncoder(hardware = false))),
        )
        assertTrue(result is OutputResolution.Unwritable)
    }

    @Test
    fun `the same codec maps a source that mp4 cannot keep to avc`() {
        val vp9 = fakeEncoder(name = "vp9", codec = VideoCodec.VP9)
        val caps = FakeEncoderCaps(listOf(avc, vp9))
        val result = writable(OutputPreset.Original, encodedFacts(codec = VideoCodec.VP9), caps)
        assertEquals(VideoCodec.AVC, result.output.settings.codec)
        assertEquals(setOf(OutputAdjustment.CodecChanged), result.adjustments)
        assertEquals(listOf(CodecChoice.AVC), result.codecChoices)
    }

    @Test
    fun `an hdr source whose codec mp4 cannot keep is unsupported`() {
        val vp9 = fakeEncoder(name = "vp9", codec = VideoCodec.VP9, profiles = setOf(TEN_BIT_PROFILE))
        val source = encodedFacts(codec = VideoCodec.VP9, transfer = ColorTransfer.HLG)
        val result = resolve(OutputPreset.Original, source, FakeEncoderCaps(listOf(avc, vp9)))
        assertEquals(OutputPreset.Custom(CodecChoice.AVC), (result as OutputResolution.Unwritable).requested)
    }

    @Test
    fun `an hdr source offers no avc and needs an advertised ten bit profile`() {
        val source = encodedFacts(codec = VideoCodec.HEVC, transfer = ColorTransfer.HLG)
        val result =
            writable(OutputPreset.Custom(CodecChoice.AVC), source, FakeEncoderCaps(listOf(avc, main10)))
        assertEquals(VideoCodec.HEVC, result.output.settings.codec)
        assertEquals(setOf(OutputAdjustment.CodecChanged), result.adjustments)
        assertFalse(CodecChoice.AVC in result.codecChoices)
    }

    @Test
    fun `hdr pixel edits offer eight bit sdr encoders and resizing`() {
        val source =
            encodedFacts(codec = VideoCodec.HEVC, transfer = ColorTransfer.HLG, layout = DecodedLayout.TEN_BIT_420)
        val caps = FakeEncoderCaps(listOf(avc, main10))
        val resized = OutputPreset.Custom(CodecChoice.AVC, shortSide = ShortSide(720))
        val edited = writable(resized, source, caps, pixelPasses = true)
        assertEquals(VideoCodec.AVC, edited.output.settings.codec)
        assertEquals(PixelSize(1280, 720), edited.geometry.frame)
        assertTrue(CodecChoice.AVC in edited.codecChoices)
        val cutOnly = writable(OutputPreset.Custom(CodecChoice.AVC), source, caps)
        assertEquals(VideoCodec.HEVC, cutOnly.output.settings.codec)
        assertFalse(CodecChoice.AVC in cutOnly.codecChoices)
    }

    @Test
    fun `a resize accepts a surface only encoder for the graphics path`() {
        val surfaceHevc = fakeEncoder(name = "hevc", codec = VideoCodec.HEVC, inputs = setOf(EncoderInput.SURFACE))
        val caps = FakeEncoderCaps(listOf(avc, surfaceHevc))
        val result = writable(OutputPreset.Smaller, encodedFacts(3840, 2160), caps)
        assertEquals(VideoCodec.HEVC, result.output.settings.codec)
        assertEquals(PixelSize(1920, 1080), result.geometry.frame)
    }

    @Test
    fun `bitrate advice uses codec factors and plain tier boundaries`() {
        val encoderRange = BitRate(100_000)..BitRate(20_000_000)
        val advice = BitrateAdvice.of(encodedFacts(), PixelSize(960, 540), VideoCodec.HEVC, encoderRange)
        assertEquals(BitRate.ofKbps(2_100), advice.recommended)
        assertEquals(BitRate.ofKbps(100)..BitRate.ofKbps(20_000), advice.range)
        fun kbps(numerator: Long, denominator: Long, offset: Long) =
            BitRate.ofKbps(advice.recommended.wholeKbps * numerator / denominator + offset)
        assertEquals(QualityTier.LOWER, advice.tier(kbps(3, 4, -1)))
        assertEquals(QualityTier.RECOMMENDED, advice.tier(kbps(3, 4, 0)))
        assertEquals(QualityTier.RECOMMENDED, advice.tier(kbps(3, 2, 0)))
        assertEquals(QualityTier.HIGHER, advice.tier(kbps(3, 2, 1)))
        val span = advice.range.endInclusive.bitsPerSecond - advice.range.start.bitsPerSecond
        assertTrue(span / advice.step.bitsPerSecond <= 40)
    }
}

private const val RGBA8_WORKING_BYTES = 16
