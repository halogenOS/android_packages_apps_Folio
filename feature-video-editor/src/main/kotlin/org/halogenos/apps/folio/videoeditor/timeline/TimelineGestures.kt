// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.transport.FrameClock

internal class TimelineGestureSetup(
    val video: OpenedVideo,
    val transport: EditorTransport<SourceTime>,
    val frameClock: FrameClock<SourceTime>,
    val view: TimelineView,
    val timing: TimelineTiming,
    val ruler: Dp,
    val trimHandles: Boolean,
) {
    val duration get() = video.facts.duration
}

private fun Density.timelineGeometry(widthPx: Float, setup: TimelineGestureSetup) =
    timelineGeometry(widthPx, setup.duration, setup.ruler, setup.view.viewport, setup.timing)

@Composable
internal fun Modifier.timelineGestures(
    setup: TimelineGestureSetup,
    enabled: Boolean,
    onPrecision: () -> Unit,
    onTypeTime: () -> Unit,
): Modifier {
    val precision by rememberUpdatedState(onPrecision)
    val typeTime by rememberUpdatedState(onTypeTime)
    val haptics = LocalHapticFeedback.current
    return pointerInput(setup, enabled, haptics) {
        if (!enabled) return@pointerInput
        coroutineScope {
            val actions = TimelineActions(
                setup.video,
                setup.transport,
                haptics,
                geometry = { timelineGeometry(size.width.toFloat(), setup) },
                setup.timing,
                timelineDetailThresholds(),
                TimelineSizes.SnapRadius.toPx(),
                typeTime = { typeTime() },
            )
            val edgeScroll = TimelineEdgeScroll()
            launch { scrollAtEdges(actions, setup.view, edgeScroll) }
            awaitEachGesture { followGesture(setup, actions, edgeScroll) { precision() } }
        }
    }
}

private suspend fun PointerInputScope.scrollAtEdges(
    actions: TimelineActions,
    view: TimelineView,
    edgeScroll: TimelineEdgeScroll,
) {
    val edgeWidth = TimelineSizes.EdgeScrollWidth.toPx()
    val duration = actions.facts.duration
    edgeScroll.run(
        speedUsPerSecond = { request ->
            actions.geometry()?.axis?.let { axis ->
                val speed = timelineEdgeScrollSpeed(request.positionXPx, axis.widthPx, edgeWidth) * axis.usPerPx
                val probe = if (speed > 0) 1L else -1L
                speed.takeIf { it != 0.0 && axis.viewport.panBy(probe, duration) != axis.viewport }
            } ?: 0.0
        },
        pan = { request, offsetUs ->
            actions.geometry()?.let { geometry ->
                val before = geometry.axis.viewport
                val panned = before.panBy(offsetUs, duration)
                (panned != before).also { moved ->
                    if (moved) {
                        view.moveTo(panned, geometry)
                        request.move()
                    }
                }
            } ?: false
        },
    )
}

private suspend fun AwaitPointerEventScope.followGesture(
    setup: TimelineGestureSetup,
    actions: TimelineActions,
    edgeScroll: TimelineEdgeScroll,
    onPrecision: () -> Unit,
) {
    var down = awaitFirstDown()
    var pendingTap: PendingTimelineTap? = null
    while (true) {
        val cuts = actions.cuts
        val geometry = actions.geometry() ?: return
        val playhead = setup.frameClock.position
        val hit = geometry.hit(down.position, playhead, cuts, setup.trimHandles)
        val doubleTap = timelineDoubleTap(hit, setup.ruler > 0.dp, geometry.aboveStrip(down.position))
        fun tapPending() {
            pendingTap?.let { actions.tap(it.hit, it.position, cuts) }
            pendingTap = null
        }
        pendingTap?.let { pending ->
            val apart = (down.position - pending.position).getDistance() > viewConfiguration.touchSlop
            if (doubleTap != pending.doubleTap || apart) tapPending()
        }
        val outcome = awaitOutcome(down, hit)
        if (outcome !is TimelinePressOutcome.Released) tapPending()
        when (outcome) {
            TimelinePressOutcome.Cancelled -> Unit
            TimelinePressOutcome.LongPressed -> onPrecision()
            is TimelinePressOutcome.MultiTouch ->
                if (hit != TimelineHit.Ruler) pinchViewport(outcome.event, actions, setup.view)
            TimelinePressOutcome.Released -> {
                if (pendingTap != null) {
                    val toggled = geometry.axis.viewport.toggleFrameLevel(
                        playhead,
                        actions.facts.duration,
                        actions.timing,
                        frameScale(geometry),
                    )
                    setup.view.moveTo(toggled, geometry)
                } else if (doubleTap == null) {
                    actions.tap(hit, down.position, cuts)
                } else {
                    val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
                    if (secondDown == null) {
                        actions.tap(hit, down.position, cuts)
                    } else {
                        pendingTap = PendingTimelineTap(down.position, hit, doubleTap)
                        down = secondDown
                        continue
                    }
                }
            }
            is TimelinePressOutcome.Moved -> {
                val drag = when (hit) {
                    is TimelineHit.Handle -> dragTrim(
                        actions,
                        TrimGrab(outcome.change, down.position, hit.edge, playhead, outcome.afterHold),
                        edgeScroll,
                    )
                    TimelineHit.Flag, TimelineHit.Knob, is TimelineHit.Part, TimelineHit.Strip ->
                        dragPlayhead(actions, outcome.change, playheadHaptics(actions, playhead), edgeScroll)
                    TimelineHit.Ruler -> null
                }
                if (drag is TimelineDragOutcome.SecondPointer) pinchViewport(drag.event, actions, setup.view)
            }
        }
        return
    }
}

private suspend fun AwaitPointerEventScope.awaitOutcome(down: PointerInputChange, hit: TimelineHit) =
    if (hit is TimelineHit.Handle) {
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitPressOutcome(down) }
            ?: TimelinePressOutcome.LongPressed
    } else {
        awaitPressOutcome(down)
    }

private fun playheadHaptics(actions: TimelineActions, playhead: SourceTime) =
    TimelineHaptics(initialFrame = actions.facts.frameBoundary(playhead))
