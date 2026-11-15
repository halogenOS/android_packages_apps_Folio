// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultInterval
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.history.EditGesture
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.edit.plan.MixedLane
import org.halogenos.apps.folio.edit.plan.gainAt
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.edit.tools.music.MusicModule
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.lanes.StripLaneAxis
import org.halogenos.apps.folio.videoeditor.lanes.view.INNER_WAVEFORM_SHARE
import org.halogenos.apps.folio.videoeditor.lanes.view.LaneRole
import org.halogenos.apps.folio.videoeditor.lanes.view.LaneState
import org.halogenos.apps.folio.videoeditor.lanes.view.PeakRangeIndex
import org.halogenos.apps.folio.videoeditor.lanes.view.StripLane
import org.halogenos.apps.folio.videoeditor.lanes.view.drawPeakColumn
import org.halogenos.apps.folio.videoeditor.lanes.view.drawSourceWaveform
import org.halogenos.apps.folio.videoeditor.lanes.view.laneLoadingAlpha
import org.halogenos.apps.folio.videoeditor.lanes.view.laneState
import org.halogenos.apps.folio.videoeditor.lanes.view.rememberPeakIndex
import org.halogenos.apps.folio.videoeditor.timeline.clockText
import org.halogenos.apps.folio.videoeditor.timeline.currentLocale
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

private const val GHOST_ALPHA = 0.35f
private val HandleWidth = 48.dp
private val HandleHeight = 40.dp
private val HandleLineWidth = 4.dp

@Composable
internal fun AddedAudioLane(
    axis: StripLaneAxis,
    added: AddedAudio,
    graph: AudioGraphSpec?,
    status: AddedInputStatus,
    original: AudioAnalysisState,
    host: ToolHost,
) {
    val name = stringResource(R.string.video_music_added)
    val analysis = (status as? AddedInputStatus.Ready)?.analysis ?: AudioAnalysisState.Loading
    val laneState = if (status is AddedInputStatus.Refused) LaneState.FAILED else analysis.laneState
    val stateText = stringResource(
        (status as? AddedInputStatus.Refused)?.issue?.reason ?: when (laneState) {
            LaneState.LOADING -> R.string.video_audio_waveform_loading
            LaneState.READY -> R.string.video_music_waveform
            LaneState.FAILED -> R.string.video_audio_waveform_failed
        },
    )
    val earlier = stringResource(R.string.video_timeline_frame_earlier)
    val later = stringResource(R.string.video_timeline_frame_later)
    val palette = LaneRole.SECONDARY.palette
    val ghost = LaneRole.PRIMARY.palette.content.copy(alpha = GHOST_ALPHA)
    val track = EditorColors.control
    val containerAlpha = laneLoadingAlpha(laneState == LaneState.LOADING)
    val clip = added.clip(axis.resultEnd)
    val originalPeaks = rememberPeakIndex(original)
    val addedPeaks = rememberPeakIndex(analysis)
    fun stepOffset(step: FrameStep): Boolean {
        host.editAdded { it.withOffset(axis.steppedResult(host, it.offset, step), axis.resultEnd) }
        return true
    }
    StripLane(
        title = added.input.name,
        description = name,
        stateText = stateText,
        state = laneState,
        marks = added.laneMarks,
        palette = palette,
        playheadX = axis.playheadX,
        modifier = Modifier.fillMaxSize().semantics {
            customActions = listOf(
                CustomAccessibilityAction(earlier) { stepOffset(FrameStep.PREVIOUS) },
                CustomAccessibilityAction(later) { stepOffset(FrameStep.NEXT) },
            )
        },
    ) {
        Canvas(Modifier.fillMaxSize().addedOffsetDrag(axis, host)) {
            drawRect(track)
            val spans = clip?.let(axis::sourceSpansOf).orEmpty().map { span ->
                axis.xAt(span.start).coerceIn(0f, size.width) to axis.xAt(span.end).coerceIn(0f, size.width)
            }
            for ((start, end) in spans) {
                drawRect(palette.container, Offset(start, 0f), Size(end - start, size.height), containerAlpha.value)
            }
            originalPeaks?.let { drawSourceWaveform(axis, it, ghost) }
            when {
                clip == null -> Unit
                addedPeaks == null -> for ((start, end) in spans) {
                    drawLine(palette.content, Offset(start, size.height / 2), Offset(end, size.height / 2))
                }
                else -> drawAddedWaveform(axis, added, graph, clip, addedPeaks, palette.content)
            }
        }
        AddedTrimEdge.entries.forEach { AddedTrimHandle(added, axis, host, it) }
    }
}

private enum class AddedTrimEdge(@param:StringRes val label: Int) {
    START(R.string.video_timeline_trim_start) {
        override fun resultTime(added: AddedAudio) = added.offset

        override fun trim(added: AddedAudio) = added.trimStart

        override fun withTrim(added: AddedAudio, trim: MediaDuration) = added.withTrimStart(trim)
    },
    END(R.string.video_timeline_trim_end) {
        override fun resultTime(added: AddedAudio) = added.offset + (added.trimEnd - added.trimStart)

        override fun trim(added: AddedAudio) = added.trimEnd

        override fun withTrim(added: AddedAudio, trim: MediaDuration) = added.withTrimEnd(trim)
    },
    ;

    abstract fun resultTime(added: AddedAudio): ResultTime

    abstract fun trim(added: AddedAudio): MediaDuration

    abstract fun withTrim(added: AddedAudio, trim: MediaDuration): AddedAudio

    fun movedTo(added: AddedAudio, target: ResultTime): AddedAudio {
        val from = resultTime(added)
        val trim = trim(added)
        return withTrim(added, if (target >= from) trim + (target - from) else trim - minOf(trim, from - target))
    }
}

@Composable
private fun AddedTrimHandle(added: AddedAudio, axis: StripLaneAxis, host: ToolHost, edge: AddedTrimEdge) {
    val locale = currentLocale()
    val label = stringResource(edge.label)
    val earlier = stringResource(R.string.video_timeline_frame_earlier)
    val later = stringResource(R.string.video_timeline_frame_later)
    val trim = edge.trim(added)
    val x = axis.xAtResult(edge.resultTime(added))
    fun step(step: FrameStep): Boolean {
        host.editAdded { edge.movedTo(it, axis.steppedResult(host, edge.resultTime(it), step)) }
        return true
    }
    Box(
        Modifier.offset { IntOffset((x - HandleWidth.toPx() / 2).roundToInt(), 0) }
            .width(HandleWidth)
            .height(HandleHeight)
            .systemGestureExclusion()
            .semantics {
                contentDescription = label
                stateDescription = trim.clockText(locale)
                progressBarRangeInfo = ProgressBarRangeInfo(trim.us.toFloat(), 0f..added.length.us.toFloat())
                setProgress { progress ->
                    progress.isFinite().also { finite ->
                        val requested = MediaDuration(progress.toLong().coerceAtLeast(0))
                        if (finite) host.editAdded { edge.withTrim(it, requested) }
                    }
                }
                customActions = listOf(
                    CustomAccessibilityAction(earlier) { step(FrameStep.PREVIOUS) },
                    CustomAccessibilityAction(later) { step(FrameStep.NEXT) },
                )
            }
            .pointerInput(edge, axis) {
                detectAddedDrag(host) { distance ->
                    host.editAdded { edge.movedTo(it, axis.resultTimeDragged(edge.resultTime(it), distance)) }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(HandleLineWidth).fillMaxHeight().background(EditorColors.accent))
    }
}

private fun Modifier.addedOffsetDrag(axis: StripLaneAxis, host: ToolHost): Modifier = this.pointerInput(axis) {
    detectAddedDrag(host) { distance ->
        host.editAdded { it.withOffset(axis.resultTimeDragged(it.offset, distance), axis.resultEnd) }
    }
}

private suspend fun PointerInputScope.detectAddedDrag(host: ToolHost, onDrag: (distance: Float) -> Unit) {
    var gesture: EditGesture? = null
    try {
        detectHorizontalDragGestures(
            onDragStart = { gesture = host.gesture() },
            onDragEnd = { gesture?.commit() },
            onDragCancel = { gesture?.cancel() },
        ) { _, distance -> onDrag(distance) }
    } finally {
        gesture?.close()
    }
}

private fun ToolHost.editAdded(change: (AddedAudio) -> AddedAudio) = edit { document ->
    val state = document.modules.effective(MusicModule, EditScope.Whole)
    state.added?.let { document.with(MusicModule, EditScope.Whole, state.copy(added = change(it))) } ?: document
}

private fun StripLaneAxis.steppedResult(host: ToolHost, time: ResultTime, step: FrameStep): ResultTime {
    val frames = host.facts.frames
    return resultTimeline.nearestResultAt(frames.adjacent(frames.at(resultTimeline.sourceAt(time)), step).time)
}

private fun DrawScope.drawAddedWaveform(
    axis: StripLaneAxis,
    added: AddedAudio,
    graph: AudioGraphSpec?,
    clip: ResultInterval,
    peaks: PeakRangeIndex,
    color: Color,
) {
    for (pixel in 0 until ceil(size.width).toInt()) {
        val first = axis.resultTimeline.resultAt(axis.timeAt(pixel.toFloat())) ?: continue
        val last = axis.resultTimeline.resultAt(axis.timeAt(pixel + 1f)) ?: continue
        if (last <= first) continue
        val heard = ResultInterval(first, last).intersection(clip) ?: continue
        val column = added.peaksOver(heard, peaks) ?: continue
        val gain = graph?.gainAt(MixedLane.ADDED, heard.start + heard.duration / 2) ?: Gain.SILENT
        drawPeakColumn(pixel + 0.5f, column, gain.amplitude, color, INNER_WAVEFORM_SHARE)
    }
}
