// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.testing

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.output.EncoderCaps
import org.halogenos.apps.folio.edit.output.AvailableEncoder
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.EncoderProfile
import org.halogenos.apps.folio.edit.output.FrameAlignment
import org.halogenos.apps.folio.edit.output.ProfileChoice
import org.halogenos.apps.folio.edit.output.ProfileDepth
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.VideoCodec

private val SIDES = 16..4096

data class FakeProfile(override val depth: ProfileDepth) : EncoderProfile {
    override val value: Int get() = depth.ordinal
}

data class UnusableCombination(
    val encoder: String,
    val profile: ProfileChoice,
    val shortSide: ShortSide,
    val input: EncoderInput,
)

class FakeEncoderCaps(
    private val known: List<AvailableEncoder>,
    private val unusable: Set<UnusableCombination> = emptySet(),
    private val accepts: (frame: PixelSize, rate: FrameRate) -> Boolean = { _, _ -> true },
) : EncoderCaps {
    override fun encoders(codec: VideoCodec): List<AvailableEncoder> =
        known.filter { it.codec == codec }.sortedByDescending(AvailableEncoder::hardware)

    override fun supports(encoder: AvailableEncoder, frame: PixelSize, rate: FrameRate, input: EncoderInput): Boolean =
        frame.width in SIDES && frame.height in SIDES &&
            frame.width % encoder.alignment.width == 0 && frame.height % encoder.alignment.height == 0 &&
            input in encoder.inputs && accepts(frame, rate)

    override fun isUsable(
        encoder: AvailableEncoder,
        profile: ProfileChoice,
        shortSide: ShortSide,
        input: EncoderInput,
    ) = UnusableCombination(encoder.name, profile, shortSide, input) !in unusable
}

val EIGHT_BIT_PROFILE = FakeProfile(ProfileDepth.EIGHT_BIT_420)

val TEN_BIT_PROFILE = FakeProfile(ProfileDepth.TEN_BIT_420)

fun fakeEncoder(
    name: String = "encoder",
    codec: VideoCodec = VideoCodec.AVC,
    hardware: Boolean = true,
    alignment: FrameAlignment = FrameAlignment.EVEN,
    profiles: Set<EncoderProfile> = setOf(EIGHT_BIT_PROFILE),
    inputs: Set<EncoderInput> = EncoderInput.entries.toSet(),
) = AvailableEncoder(name, codec, hardware, alignment, BitRate(100_000)..BitRate(20_000_000), profiles, inputs)
