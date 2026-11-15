// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import kotlin.math.ceil
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.MixedLane
import org.halogenos.apps.folio.edit.plan.gainAt
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.drawHatch
import org.halogenos.apps.folio.videoeditor.lanes.LaneMark
import org.halogenos.apps.folio.videoeditor.lanes.StripLaneAxis
import org.halogenos.apps.folio.videoeditor.lanes.view.LaneRole
import org.halogenos.apps.folio.videoeditor.lanes.view.LaneState
import org.halogenos.apps.folio.videoeditor.lanes.view.StripLane
import org.halogenos.apps.folio.videoeditor.lanes.view.drawSourceWaveform
import org.halogenos.apps.folio.videoeditor.lanes.view.laneLoadingAlpha
import org.halogenos.apps.folio.videoeditor.lanes.view.laneState
import org.halogenos.apps.folio.videoeditor.lanes.view.rememberPeakIndex

private const val SILENT_HATCH_ALPHA = 0.35f

@Composable
internal fun OriginalWaveformLane(
    axis: StripLaneAxis,
    analysis: AudioAnalysisState,
    graph: AudioGraphSpec?,
    marks: Set<LaneMark>,
) {
    val name = stringResource(R.string.video_audio_original)
    val laneState = analysis.laneState
    val stateText = stringResource(
        when (laneState) {
            LaneState.LOADING -> R.string.video_audio_waveform_loading
            LaneState.READY -> R.string.video_audio_waveform_original
            LaneState.FAILED -> R.string.video_audio_waveform_failed
        },
    )
    val palette = LaneRole.PRIMARY.palette
    val hatch = palette.content.copy(alpha = SILENT_HATCH_ALPHA)
    val containerAlpha = laneLoadingAlpha(laneState == LaneState.LOADING)
    val peaks = rememberPeakIndex(analysis)
    val amplitudeAt = { source: SourceTime ->
        axis.resultTimeline.resultAt(source)?.let { graph?.gainAt(MixedLane.ORIGINAL, it)?.amplitude ?: 0f }
    }
    StripLane(name, name, stateText, laneState, marks, palette, axis.playheadX, Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(palette.container, alpha = containerAlpha.value)
            when (laneState) {
                LaneState.READY -> peaks?.let {
                    drawSourceWaveform(axis, it, palette.content, amplitudeAt)
                    hatchSilence(axis, amplitudeAt) { drawHatch(hatch) }
                }
                LaneState.FAILED ->
                    drawLine(palette.content, Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
                LaneState.LOADING -> Unit
            }
        }
    }
}

private fun DrawScope.hatchSilence(
    axis: StripLaneAxis,
    amplitudeAt: (SourceTime) -> Float?,
    hatch: DrawScope.() -> Unit,
) {
    var silentFrom: Float? = null
    for (pixel in 0..ceil(size.width).toInt()) {
        val silent = pixel < size.width && amplitudeAt(axis.timeAt(pixel + 0.5f)) == 0f
        val start = silentFrom
        when {
            silent && start == null -> silentFrom = pixel.toFloat()
            !silent && start != null -> {
                clipRect(start, 0f, pixel.toFloat(), size.height) { hatch() }
                silentFrom = null
            }
        }
    }
}
