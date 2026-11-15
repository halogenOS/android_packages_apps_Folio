// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.testing

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.EncoderCaps
import org.halogenos.apps.folio.edit.output.GraphicsCapacity
import org.halogenos.apps.folio.edit.output.GraphicsCheck
import org.halogenos.apps.folio.edit.output.OutputConditions
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.PixelAspect
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.edit.video.SourceTrack
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.edit.video.VideoCuts

fun encodedFacts(
    width: Int = 1920,
    height: Int = 1080,
    codec: VideoCodec = VideoCodec.AVC,
    bitRate: Int = 12_000_000,
    channels: Int? = 2,
    transfer: ColorTransfer = ColorTransfer.UNSPECIFIED,
    aspect: PixelAspect = PixelAspect.SQUARE,
    layout: DecodedLayout? = DecodedLayout.SDR_EIGHT_BIT_420.takeUnless { transfer.hdr },
    rotation: Rotation = Rotation.DEGREES_0,
): SourceFacts {
    val times = LongArray(60) { it * 33_333L }
    val standard = if (transfer.hdr) ColorStandard.BT2020 else ColorStandard.UNSPECIFIED
    val video = TrackFormat.Video(
        codec,
        duration = MediaDuration(2_000_000),
        bitRate = BitRate(bitRate.toLong()),
        size = PixelSize(width, height),
        rotation = rotation,
        layout = layout,
        color = ColorDescription(standard = standard, transfer = transfer),
        pixelAspect = aspect,
    )
    val audio = channels?.let {
        SourceTrack(TrackFormat.Audio(AAC, MediaDuration(2_000_000), null, 48_000, it), samples(times))
    }
    val tracks = listOf(SourceTrack(video, samples(times, size = bitRate / 8 / 30))) + listOfNotNull(audio)
    return SourceFacts(SourceIdentity("source"), assetLength = null, tracks)
}

fun conditions(
    facts: SourceFacts,
    caps: EncoderCaps,
    graphics: GraphicsCheck = GraphicsCheck.Available(GraphicsCapacity { true }),
    pixelPasses: Boolean = false,
): OutputConditions {
    val modules = listOfNotNull(LevelModule.takeIf { pixelPasses })
    val document = VideoDocument(VideoCuts(facts.duration))
    return OutputConditions(facts, caps, graphics, RenderPlanner(document, facts, ModuleRegistry(modules)))
}
