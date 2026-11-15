// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.media.remux.timing.RemuxTiming

data class ExportEstimate(val route: ExportRoute, val expected: ExpectedOutput, val size: ByteSize) {
    val videoCodec: VideoCodec? get() = expected.video.firstOrNull()?.codec

    val frameRate: FrameRate?
        get() = expected.video.firstOrNull()?.let { FrameRate.averageOf(it.frames.size, expected.duration) }

    companion object {
        fun of(
            request: RenderRequest,
            facts: SourceFacts,
            container: SourceContainer,
            route: ExportRoute = ExportPlanner.route(request, facts, container),
        ): ExportEstimate {
            val expected = ExpectedOutput.of(request, facts, route)
            val settings = request.output.settings
            val audioRates = expected.tracks.filterIsInstance<ExpectedTrack.Audio>().map(ExpectedTrack.Audio::rate)
            val encodedAudio = SizeEstimate.encoded(expected.duration, audioRates)
            val size = when (route) {
                ExportRoute.COPY -> ByteSize(facts.assetLength ?: facts.tracks.sumOf { it.samples.bytes })
                ExportRoute.REMUX -> expected.video.fold(encodedAudio) { size, track ->
                    val samples = facts.tracks[track.origin.index].samples
                    size + ByteSize(RemuxTiming.retainedBytes(request.plan.timeline, samples))
                }
                ExportRoute.ENCODE ->
                    SizeEstimate.encoded(expected.duration, expected.video.map { settings.videoBitrate } + audioRates)
            }
            return ExportEstimate(route, expected, size)
        }
    }
}
