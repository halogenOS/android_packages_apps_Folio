// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.engine.audio.ResultAudio
import org.halogenos.apps.folio.engine.audio.ResultAudioOutput
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.plan.measuresLoudness
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageSpan
import org.halogenos.apps.folio.media.audio.PcmFormat
import org.halogenos.apps.folio.media.audio.ResultPcm
import org.halogenos.apps.folio.media.audio.analysis.LoudnessAnalysis
import org.halogenos.apps.folio.media.audio.analysis.LoudnessMeasurement

internal suspend fun measuredRequest(
    analysis: LoudnessAnalysis,
    request: RenderRequest,
    meter: ExportMeter,
    audio: suspend () -> ResultAudio,
): RenderRequest {
    val graph = request.plan.audio
    if (graph == null || !request.plan.measuresLoudness) return request
    val timeline = request.plan.timeline
    val analyzed = ExportStageSpan(meter, ExportStage.ANALYSIS, timeline.duration.us)
    val measured = meter.measure(ExportStage.ANALYSIS) {
        analysis.measure(request.source, timeline, graph) { measurement ->
            audio().render(timeline, graph, ResultTime.START, MeasuredOutput(measurement, analyzed))
        }
    }
    analyzed.skipRemaining()
    return request.withLoudness(measured)
}

private class MeasuredOutput(private val measurement: LoudnessMeasurement, private val analyzed: ExportStageSpan) :
    ResultAudioOutput {
    private var format: PcmFormat? = null

    override fun open(format: PcmFormat) {
        this.format = format
        measurement.open(format)
    }

    override suspend fun write(pcm: ResultPcm) {
        measurement.append(pcm)
        analyzed.reach(checkNotNull(format) { "The result audio writes after it opened" }.timeOf(pcm.end).us)
    }
}
