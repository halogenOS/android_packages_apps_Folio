// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.export.plan.ExpectedTrack
import org.halogenos.apps.folio.engine.export.plan.ExportEstimate
import org.halogenos.apps.folio.engine.export.plan.ExportRoute
import org.halogenos.apps.folio.engine.export.plan.TrackOrigin
import org.halogenos.apps.folio.engine.export.plan.measuresLoudness
import org.halogenos.apps.folio.media.decode.plan.DecodePlan
import org.halogenos.apps.folio.media.remux.timing.RemuxProofPlan
import org.halogenos.apps.folio.media.remux.timing.RemuxTiming
import org.halogenos.apps.folio.media.remux.timing.decodedFrames

data class ExportStageTotals(val units: Map<ExportStage, Long>) {
    init {
        require(units.values.all { it >= 0 }) { "Stage totals are counted from zero" }
    }

    fun estimated(costs: ExportStageCosts): Duration? {
        var nanos = 0.0
        for ((stage, work) in units.filterValues { it > 0 }) {
            nanos += work * (costs.nanosPerUnit[stage] ?: return null)
        }
        return ceil(nanos).toLong().nanoseconds
    }

    companion object {
        fun of(plan: RenderPlan<*>, facts: SourceFacts, estimate: ExportEstimate): ExportStageTotals {
            val expected = estimate.expected
            val timeline = plan.timeline
            val videoSamples = expected.video.map { facts.tracks[it.origin.index].samples }
            val checked = expected.duration.us * expected.tracks.size
            val audio = expected.tracks.filterIsInstance<ExpectedTrack.Audio>().sumOf { track ->
                decodedAudioUnits(facts, track.origin) + expected.duration.us
            }
            val routed = when (estimate.route) {
                ExportRoute.COPY -> mapOf(ExportStage.CHECKING to timeline.duration.us * facts.tracks.size)
                ExportRoute.REMUX -> mapOf(
                    ExportStage.PREPARING to PREPARATION_UNITS + videoSamples.sumOf { remuxProofFrames(timeline, it) },
                    ExportStage.VIDEO to videoSamples.sumOf { copiedSamples(timeline, it) },
                    ExportStage.CHECKING to checked + videoSamples.sumOf {
                        RemuxProofPlan.validationUnits(timeline, it)
                    },
                )
                ExportRoute.ENCODE -> mapOf(
                    ExportStage.VIDEO to expected.video.sumOf { track ->
                        encodedVideoUnits(timeline, facts.tracks[track.origin.index].samples, track.frames.size)
                    },
                    ExportStage.CHECKING to checked,
                )
            }
            val analysis = timeline.duration.us.takeIf { plan.measuresLoudness }
            return ExportStageTotals(
                mapOf(
                    ExportStage.PREPARING to PREPARATION_UNITS,
                    ExportStage.VIDEO to 0L,
                    ExportStage.AUDIO to audio,
                    ExportStage.FINISHING to estimate.size.bytes,
                    ExportStage.SAVING to estimate.size.bytes,
                ) + routed + listOfNotNull(analysis?.let { ExportStage.ANALYSIS to it }),
            )
        }

        fun decodedAudioUnits(facts: SourceFacts, origin: TrackOrigin): Long = when (origin) {
            TrackOrigin.Added -> 0L
            is TrackOrigin.Source -> (facts.tracks[origin.index].format.duration ?: facts.duration).us
        }

        fun encodedVideoUnits(timeline: ResultTimeline, samples: TrackSamples, retained: Int): Long =
            decodedOutputs(DecodePlan.of(samples, timeline.plan), samples) + retained

        fun decodedOutputs(plan: DecodePlan, samples: TrackSamples): Long = when (plan) {
            DecodePlan.Full -> samples.times.size.toLong()
            is DecodePlan.Ranges -> plan.ranges.sumOf { it.outputs.toLong() }
        }

        fun copiedSamples(timeline: ResultTimeline, samples: TrackSamples): Long =
            RemuxTiming.bySpan(timeline, samples).sumOf { it.size.toLong() }

        fun remuxProofFrames(timeline: ResultTimeline, samples: TrackSamples): Long =
            RemuxProofPlan.source(timeline, samples).decodedFrames

        private const val PREPARATION_UNITS = 1L
    }
}
