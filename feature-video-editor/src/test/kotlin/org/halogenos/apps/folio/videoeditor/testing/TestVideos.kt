// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.testing

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SampleSizes
import org.halogenos.apps.folio.core.video.SampleTimes
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.edit.video.SourceTrack
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.preview.TransportCapabilities
import org.halogenos.apps.folio.videoeditor.tools.ToolContext

fun twoSecondFacts(): SourceFacts {
    val times = longArrayOf(0, MediaDuration.ofSeconds(1).us)
    val samples = TrackSamples(
        SampleTimes.of(times),
        SampleTimes.of(times),
        bytes = 0,
        maxSampleSize = 0,
        encrypted = false,
        sizes = SampleSizes.of(IntArray(times.size)),
    )
    val video = TrackFormat.Video(
        VideoCodec.AVC,
        MediaDuration.ofSeconds(2),
        bitRate = null,
        size = PixelSize(640, 360),
        rotation = Rotation.DEGREES_0,
        layout = DecodedLayout.SDR_EIGHT_BIT_420,
    )
    return SourceFacts(SourceIdentity("source"), assetLength = null, listOf(SourceTrack(video, samples)))
}

fun SourceFacts.wholeDocument() = VideoDocument(VideoCuts(duration))

internal fun SourceFacts.contextOf(
    document: VideoDocument = wholeDocument(),
    registry: ModuleRegistry = ModuleRegistry(emptyList()),
    saveBusy: Boolean = false,
    running: SaveKind? = SaveKind.Rendered(RenderedKind.VIDEO).takeIf { saveBusy },
    shownFrame: SourceTime? = SourceTime.START,
) = ToolContext(
    this,
    document,
    selection = null,
    TransportCapabilities(pixelPasses = true, audioGraph = true, rates = true),
    running = running,
    plan = RenderPlanner(document, this, registry).plan(PlanTarget.Preview, LoudnessLookup.PENDING),
    shownFrame = shownFrame,
)
