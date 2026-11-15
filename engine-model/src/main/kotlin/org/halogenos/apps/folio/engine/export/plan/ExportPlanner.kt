// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.output.BitrateAdvice
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.output.RenderRefusal
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.OriginalLane
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.frameRateCap
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.media.encode.EncodeTransport
import org.halogenos.apps.folio.media.remux.timing.RemuxTiming

object ExportPlanner {
    fun route(request: RenderRequest, facts: SourceFacts, container: SourceContainer): ExportRoute =
        when {
            !request.container.keepsVideo -> ExportRoute.ENCODE
            container == SourceContainer.MP4 && facts.saveBlocker == null && request.leavesSourceUnchanged(facts) ->
                ExportRoute.COPY
            request.copiesSamplesOf(facts) -> ExportRoute.REMUX
            else -> ExportRoute.ENCODE
        }

    fun rendersPixels(plan: RenderPlan<*>, video: TrackFormat.Video): Boolean =
        !plan.video.pixelIdentity || plan.video.geometry.frame != video.size

    fun renderingRefusal(plan: RenderPlan<*>, video: TrackFormat.Video): RenderRefusal? = when {
        !rendersPixels(plan, video) -> null
        video.layout != DecodedLayout.SDR_EIGHT_BIT_420 && plan.video.sdrConversion == SdrConversion.NONE ->
            RenderRefusal.UNREADABLE_LAYOUT
        !video.size.hasEvenSides || !plan.video.geometry.frame.hasEvenSides -> RenderRefusal.ODD_SIDES
        else -> null
    }

    fun transport(plan: RenderPlan<*>, video: TrackFormat.Video): EncodeTransport = when {
        rendersPixels(plan, video) -> EncodeTransport.GL
        video.layout == DecodedLayout.SDR_EIGHT_BIT_420 -> EncodeTransport.PLANE
        else -> EncodeTransport.SURFACE
    }

    private fun RenderRequest.leavesSourceUnchanged(facts: SourceFacts): Boolean {
        val settings = output.settings
        val whole = ResultTimeline.of(CutPlan(listOf(SourceInterval(SourceTime.START, facts.end))))
        val sourceAudio = AudioGraphSpec(OriginalLane(emptyList()), added = null).takeIf { facts.hasAudio }
        return plan.timeline == whole && plan.audio == sourceAudio && keepsVideoSamples(facts) &&
            plan.video.geometry == OutputGeometry.of(facts.video) && settings.shortSide == null &&
            settings.audioBitrate == null
    }

    private fun RenderRequest.copiesSamplesOf(facts: SourceFacts): Boolean {
        val samples = facts.tracks[facts.videoIndex].samples
        val reordered = RemuxTiming.maxReorderDistance(samples.times) > 0
        val sync = samples.syncTimes.toHashSet()
        val independent = plan.timeline.spans.all { span ->
            val end = span.source.end
            span.source.start.us in sync && (end == facts.end || end.us in sync || !reordered)
        }
        return facts.saveBlocker == null && facts.tracks.count { it.format is TrackFormat.Video } == 1 &&
            keepsVideoSamples(facts) && plan.video.geometry.frame == facts.video.size && independent &&
            !RemuxTiming.hasLeadingPictures(plan.timeline, samples)
    }

    private fun RenderRequest.keepsVideoSamples(facts: SourceFacts): Boolean {
        val settings = output.settings
        return plan.timeline.spans.all { it.rate == Rate.NORMAL } && plan.target.frameRateCap == null &&
            plan.video.pixelIdentity && facts.video.codec?.keptInMp4 == true && settings.codec == facts.video.codec &&
            settings.fpsCap == null && settings.videoBitrate == BitrateAdvice.original(facts)
    }
}
