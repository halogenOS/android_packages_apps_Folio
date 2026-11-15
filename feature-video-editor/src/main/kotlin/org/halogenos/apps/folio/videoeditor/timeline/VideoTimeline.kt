// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.filmstrip.FilmstripPlanner
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.TrimOutcome
import org.halogenos.apps.folio.videoeditor.lanes.StripLaneAxis
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.transport.FrameClock

private val FocusRingWidth = 2.dp
private val lastHandleRank = TrimEdge.entries.maxOf { it.readingRankAfterParts }

@Composable
internal fun VideoTimeline(
    video: OpenedVideo,
    transport: EditorTransport<SourceTime>,
    frameClock: FrameClock<SourceTime>,
    view: TimelineView,
    ruler: Dp,
    host: ToolHost,
    editing: Boolean,
    onPrecision: () -> Unit,
    onTypeTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val facts = video.facts
    val document by video.document.collectAsState()
    val selection by video.selection.collectAsState()
    val tools by video.tools.selection.collectAsState()
    val plan by video.plan.collectAsState()
    val state by transport.state.collectAsState()
    val cuts = document.cuts
    val timing = remember(facts) { TimelineTiming.of(facts.duration, facts.frames) }
    val planner = remember(facts) { FilmstripPlanner(facts) }
    val trimHandles = tools.active.trimHandles
    val marks = remember(tools) { PartMarks(tools::hasPartBadge, tools::partLabel) }
    val enabled = state.health.operable && editing
    val haptics = LocalHapticFeedback.current
    var focused by remember { mutableStateOf(false) }
    val focusColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    var widthPx by remember { mutableIntStateOf(0) }
    val frameTicksVisible = {
        density.timelineGeometry(widthPx.toFloat(), facts.duration, ruler, view.viewport, timing)
            ?.let { TimelineDetail(it.axis, timing, density.timelineDetailThresholds()).frameTicksVisible } == true
    }
    val setup = remember(video, transport, frameClock, view, timing, ruler, trimHandles) {
        TimelineGestureSetup(video, transport, frameClock, view, timing, ruler, trimHandles)
    }
    BoxWithConstraints(
        modifier
            .border(FocusRingWidth, if (focused) focusColor else Color.Transparent, TimelineShapes.Media)
            .onFocusChanged { focused = it.isFocused }
            .onSizeChanged { widthPx = it.width }
            .onKeyEvent { enabled && handleKey(it, video, transport, frameTicksVisible, haptics) }
            .focusable(enabled)
            .timelineGestures(setup, enabled, onPrecision, onTypeTime),
    ) {
        val width = constraints.maxWidth.toFloat()
        val geometry = density.timelineGeometry(width, facts.duration, ruler, view.viewport, timing)
            ?: return@BoxWithConstraints
        RevealPlayhead(transport, frameClock, view, geometry)
        if (ruler > 0.dp) {
            TimeRuler(facts.duration, geometry.axis.viewport, timing, facts.frames, Modifier.height(ruler)) {
                geometry.flagSpan(frameClock.position)
            }
        }
        TimelineFilmstrip(
            video.filmstrip,
            planner,
            cuts,
            selection,
            geometry.axis,
            marks,
            video::select,
            Modifier.offset(x = TimelineSizes.HorizontalPadding, y = ruler)
                .width(with(density) { geometry.axis.widthPx.toDp() })
                .height(TimelineSizes.StripHeight),
        )
        val laneAxis = StripLaneAxis(geometry.axis, plan.timeline) { geometry.axis.xAt(frameClock.position) }
        tools.lanes.forEachIndexed { index, lane ->
            Box(
                Modifier.offset(
                    x = TimelineSizes.HorizontalPadding,
                    y = ruler + TimelineSizes.StripHeight + TimelineSizes.Unit +
                        (TimelineSizes.LaneHeight + TimelineSizes.Unit) * index,
                )
                    .width(with(density) { geometry.axis.widthPx.toDp() })
                    .height(TimelineSizes.LaneHeight),
            ) { lane(laneAxis, host) }
        }
        val partCount = cuts.sections.size
        Playhead(
            facts,
            transport,
            state,
            frameClock,
            geometry,
            traversalIndex = (partCount + 1 + if (trimHandles) lastHandleRank else 0).toFloat(),
            onTypeTime = onTypeTime,
            modifier = Modifier.fillMaxSize(),
        )
        if (trimHandles) {
            TrimEdge.entries.filter { geometry.axis.isVisible(it.timeOf(cuts)) }.forEach { edge ->
                TrimHandle(
                    facts,
                    cuts,
                    edge,
                    traversalIndex = (partCount + edge.readingRankAfterParts).toFloat(),
                    onTrim = { time -> trimFromAccessibility(video, transport, edge, time) },
                    onPrecision = onPrecision,
                    modifier = Modifier.offset {
                        val bounds = geometry.handleBounds(edge.timeOf(cuts))
                        IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt())
                    },
                )
            }
        }
    }
}

@Composable
internal fun TimelineStripPlaceholder(ruler: Dp) {
    Box(
        Modifier.padding(start = TimelineSizes.HorizontalPadding, top = ruler, end = TimelineSizes.HorizontalPadding)
            .fillMaxWidth()
            .height(TimelineSizes.StripHeight)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, TimelineShapes.Media),
    )
}

private data class FollowedPosition(val position: SourceTime, val playing: Boolean)

@Composable
private fun RevealPlayhead(
    transport: EditorTransport<SourceTime>,
    frameClock: FrameClock<SourceTime>,
    view: TimelineView,
    geometry: TimelineGeometry,
) {
    val current by rememberUpdatedState(geometry)
    LaunchedEffect(transport, frameClock, view) {
        var previous: SourceTime? = null
        combine(transport.state, snapshotFlow { frameClock.position }) { state, shown ->
            FollowedPosition(if (state.playing) shown else state.target, state.playing)
        }
            .distinctUntilChanged()
            .drop(1)
            .collect { followed ->
                val shown = if (followed.playing) {
                    ShownPosition.Played(previous, followed.position)
                } else {
                    ShownPosition.Requested(followed.position)
                }
                previous = followed.position
                view.moveTo(current.axis.viewport.following(shown, current.axis.duration), current)
            }
    }
}

private fun handleKey(
    event: KeyEvent,
    video: OpenedVideo,
    transport: EditorTransport<SourceTime>,
    frameTicksVisible: () -> Boolean,
    haptics: HapticFeedback,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val step = when (event.key) {
        Key.DirectionLeft -> FrameStep.PREVIOUS
        Key.DirectionRight -> FrameStep.NEXT
        Key.Spacebar -> {
            if (transport.state.value.playing) transport.pause() else transport.play()
            return true
        }
        else -> return false
    }
    val current = transport.readClock()
    val target = adjacentPlayheadFrame(video.facts.frames, current, step)
    transport.scrubTo(video.facts, target)
    if (target != current && frameTicksVisible()) haptics.perform(TimelineHaptic.FRAME_STEP)
    return true
}

private fun trimFromAccessibility(
    video: OpenedVideo,
    transport: EditorTransport<SourceTime>,
    edge: TrimEdge,
    time: SourceTime,
): Boolean {
    val bounds = edge.boundsAt(time, video.document.value.cuts)
    val changed = video.trim(bounds.start, bounds.end) == TrimOutcome.Trimmed
    transport.inspect(edge.previewTime(video.facts.frames, video.document.value.cuts))
    return changed
}
