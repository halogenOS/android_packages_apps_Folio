// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.testing

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.output.AvailableEncoder
import org.halogenos.apps.folio.edit.output.EncoderCaps
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.EncoderProfile
import org.halogenos.apps.folio.edit.output.FrameAlignment
import org.halogenos.apps.folio.edit.output.GraphicsCapacity
import org.halogenos.apps.folio.edit.output.GraphicsCheck
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.edit.output.ProfileChoice
import org.halogenos.apps.folio.edit.output.ProfileDepth
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.engine.export.plan.SourceContainer
import org.halogenos.apps.folio.videoeditor.result.ResultRequests

private object EightBitProfile : EncoderProfile {
    override val depth = ProfileDepth.EIGHT_BIT_420
    override val value = 1
}

private class OneEncoder(private val encoder: AvailableEncoder) : EncoderCaps {
    override fun encoders(codec: VideoCodec) = listOf(encoder).filter { it.codec == codec }

    override fun supports(encoder: AvailableEncoder, frame: PixelSize, rate: FrameRate, input: EncoderInput) = true

    override fun isUsable(
        encoder: AvailableEncoder,
        profile: ProfileChoice,
        shortSide: ShortSide,
        input: EncoderInput,
    ) = true
}

private val hardwareAvcEncoder = AvailableEncoder(
    "encoder",
    VideoCodec.AVC,
    hardware = true,
    FrameAlignment.EVEN,
    BitRate(100_000)..BitRate(20_000_000),
    setOf(EightBitProfile),
    EncoderInput.entries.toSet(),
)

internal fun SourceFacts.requestsWithHardwareAvc() = ResultRequests(
    this,
    ModuleRegistry(emptyList()),
    SourceContainer.MP4,
    OneEncoder(hardwareAvcEncoder),
    GraphicsCheck.Available(GraphicsCapacity { true }),
)

internal fun SourceFacts.originalOutput() =
    requestsWithHardwareAvc().resolution(wholeDocument(), OutputPreset.Original) as OutputResolution.Writable
