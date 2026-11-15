// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlin.math.abs
import org.halogenos.apps.folio.core.video.SourceTime

internal sealed interface TimelinePressOutcome {
    data object Cancelled : TimelinePressOutcome

    data object LongPressed : TimelinePressOutcome

    data object Released : TimelinePressOutcome

    data class Moved(val change: PointerInputChange, val afterHold: Boolean) : TimelinePressOutcome

    data class MultiTouch(val event: PointerEvent) : TimelinePressOutcome
}

internal class TrimGrab(
    val first: PointerInputChange,
    val down: Offset,
    val edge: TrimEdge,
    val playhead: SourceTime,
    val afterHold: Boolean,
)

internal sealed interface TimelineDragOutcome {
    data object Released : TimelineDragOutcome

    data object Cancelled : TimelineDragOutcome

    data class SecondPointer(val event: PointerEvent) : TimelineDragOutcome
}

internal suspend fun AwaitPointerEventScope.awaitPressOutcome(down: PointerInputChange): TimelinePressOutcome {
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } > 1) return TimelinePressOutcome.MultiTouch(event)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return TimelinePressOutcome.Cancelled
        if (!change.pressed) return TimelinePressOutcome.Released
        if (change.isConsumed) return TimelinePressOutcome.Cancelled
        val delta = change.position - down.position
        if (abs(delta.x) >= viewConfiguration.touchSlop) {
            return TimelinePressOutcome.Moved(change, timelineMovedAfterHold(down.uptimeMillis, change.uptimeMillis))
        }
        if (abs(delta.y) >= viewConfiguration.touchSlop) return TimelinePressOutcome.Cancelled
    }
}

internal suspend fun AwaitPointerEventScope.awaitDrag(
    first: PointerInputChange,
    onMove: (Offset) -> Unit,
): TimelineDragOutcome {
    var change = first
    while (true) {
        change.consume()
        onMove(change.position)
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } > 1) return TimelineDragOutcome.SecondPointer(event)
        change = event.changes.firstOrNull { it.id == first.id } ?: return TimelineDragOutcome.Cancelled
        if (!change.pressed) {
            change.consume()
            return TimelineDragOutcome.Released
        }
        if (change.isConsumed) return TimelineDragOutcome.Cancelled
    }
}

internal suspend fun AwaitPointerEventScope.dragPlayhead(
    actions: TimelineActions,
    first: PointerInputChange,
    playheadHaptics: TimelineHaptics,
    edgeScroll: TimelineEdgeScroll,
): TimelineDragOutcome {
    val geometry = actions.geometry() ?: return TimelineDragOutcome.Cancelled
    val cuts = actions.cuts
    val snap = actions.playheadSnap(geometry, cuts)
    var latest = first.position
    fun move() = actions.scrub(latest, cuts, playheadHaptics, snap)
    actions.video.setViewportGestureActive(true)
    try {
        return awaitDrag(first) { position ->
            latest = position
            edgeScroll.request = TimelineEdgeRequest(position.x - geometry.horizontalPaddingPx, ::move)
            move()
        }
    } finally {
        edgeScroll.request = null
        actions.video.setViewportGestureActive(false)
    }
}

internal suspend fun AwaitPointerEventScope.dragTrim(
    actions: TimelineActions,
    grab: TrimGrab,
    edgeScroll: TimelineEdgeScroll,
): TimelineDragOutcome {
    val geometry = actions.geometry() ?: return TimelineDragOutcome.Cancelled
    val edge = grab.edge
    val snapping = if (grab.afterHold) {
        TrimSnapping.Free
    } else {
        TrimSnapping.Snapping(grab.playhead, actions.shownKeyframes(geometry), actions.snapRadiusPx)
    }
    val drag = TrimDrag(
        actions.facts.frames,
        actions.cuts,
        edge,
        geometry.axis,
        grab.down.x - geometry.horizontalPaddingPx,
        snapping,
    )
    var latest = grab.first.position
    fun move(position: Offset): Boolean {
        latest = position
        val live = actions.geometry() ?: return false
        val step = drag.moveAt(position.x - live.horizontalPaddingPx, live.axis)
        step.haptics.forEach(actions.haptics::perform)
        return actions.trim(edge, step.time)
    }
    fun moveAndPreview(position: Offset) {
        if (move(position)) actions.previewTrim(edge)
    }
    val restored = actions.transport.readClock()
    val gesture = actions.video.beginGesture()
    var outcome: TimelineDragOutcome = TimelineDragOutcome.Cancelled
    actions.video.setViewportGestureActive(true)
    try {
        actions.previewTrim(edge)
        outcome = awaitDrag(grab.first) { position ->
            edgeScroll.request = TimelineEdgeRequest(position.x - geometry.horizontalPaddingPx) {
                moveAndPreview(latest)
            }
            moveAndPreview(position)
        }
    } finally {
        edgeScroll.request = null
        actions.video.setViewportGestureActive(false)
        if (outcome == TimelineDragOutcome.Released) {
            gesture?.commit()
            actions.transport.inspect(actions.trimPreviewTime(edge))
        } else {
            gesture?.cancel()
            actions.transport.inspect(restored)
        }
    }
    return outcome
}

internal suspend fun AwaitPointerEventScope.pinchViewport(
    firstEvent: PointerEvent,
    actions: TimelineActions,
    view: TimelineView,
) {
    val geometry = actions.geometry() ?: return
    val ids = firstEvent.changes.filter { it.pressed }.take(2).map { it.id }
    if (ids.size != 2) return
    fun axisXs(event: PointerEvent) =
        ids.map { id -> event.changes.first { it.id == id }.position.x - geometry.horizontalPaddingPx }
    val duration = actions.facts.duration
    val initial = axisXs(firstEvent)
    val minSpan = frameLevelSpan(duration, actions.timing, frameScale(geometry))
    val pinch = TimelinePinch(geometry.axis, initial[0], initial[1], minSpan)
    var event = firstEvent
    actions.video.setViewportGestureActive(true)
    try {
        while (true) {
            val changes = ids.map { id -> event.changes.first { it.id == id } }
            if (changes.any { !it.pressed }) return
            changes.forEach(PointerInputChange::consume)
            val xs = axisXs(event)
            view.moveTo(pinch.update(xs[0], xs[1], duration), geometry)
            event = awaitPointerEvent()
        }
    } finally {
        actions.video.setViewportGestureActive(false)
    }
}
