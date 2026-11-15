// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.grid

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import org.halogenos.apps.folio.core.library.EdgeScroll
import org.halogenos.apps.folio.core.library.SelectionRange
import org.halogenos.apps.folio.core.media.MediaKey

private val edgeZone = 72.dp
private val fastestEdgeScroll = 1_200.dp

internal class DragSelection(
    val range: RangeDrag,
    val enabled: Boolean,
    val selecting: () -> Boolean,
    val press: (anchor: Int, position: Offset) -> Unit,
)

@Composable
internal fun rememberDragSelection(
    state: LazyGridState,
    keys: List<MediaKey>,
    selected: Set<MediaKey>,
    selecting: Boolean,
    enabled: Boolean,
    horizontalPadding: Int,
    onSelectionStart: () -> Unit,
    onSelectionChange: (Set<MediaKey>) -> Unit,
    onLongPress: (MediaKey) -> Unit,
): DragSelection {
    val currentSelected by rememberUpdatedState(selected)
    val currentSelecting by rememberUpdatedState(selecting)
    val start by rememberUpdatedState(onSelectionStart)
    val change by rememberUpdatedState(onSelectionChange)
    val longPress by rememberUpdatedState(onLongPress)
    val haptics = LocalHapticFeedback.current
    val range = remember(state, keys, horizontalPadding) { RangeDrag(state, keys, horizontalPadding) { change(it) } }
    val edge = with(LocalDensity.current) { edgeZone.toPx() }
    val fastest = with(LocalDensity.current) { fastestEdgeScroll.toPx() }
    LaunchedEffect(range, selecting, enabled) {
        if (!selecting || !enabled) range.end()
    }
    LaunchedEffect(range, edge, fastest) {
        snapshotFlow { range.edgeSpeed(edge, fastest) != 0f }.collectLatest { scrolling ->
            if (!scrolling) return@collectLatest
            var previous = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                val elapsed = (now - previous).nanoseconds.toDouble(DurationUnit.SECONDS).toFloat()
                previous = now
                val speed = range.edgeSpeed(edge, fastest)
                if (speed == 0f) break
                state.scrollBy(speed * elapsed)
                range.extend()
            }
        }
    }
    return DragSelection(range, enabled, selecting = { currentSelecting }) { anchor, position ->
        if (enabled) {
            start()
            range.begin(anchor, currentSelected, position)
        } else {
            longPress(keys[anchor])
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

internal fun Modifier.dragSelection(selection: DragSelection): Modifier =
    pointerInput(selection.range, selection.enabled) {
        val range = selection.range
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val anchor = range.indexAt(down.position) ?: return@awaitEachGesture
            val press = awaitSelectionStart(down, selection.enabled && selection.selecting()) ?: return@awaitEachGesture
            selection.press(anchor, press.position)
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach(PointerInputChange::consume)
                    val pointer = event.changes.firstOrNull { it.id == press.id }
                    if (pointer == null || event.changes.count { it.pressed } > 1) range.end()
                    else if (pointer.pressed) range.move(pointer.position)
                } while (event.changes.any { it.pressed })
            } finally {
                range.end()
            }
        }
    }

private suspend fun AwaitPointerEventScope.awaitSelectionStart(
    down: PointerInputChange,
    selecting: Boolean,
): PointerInputChange? {
    var latest = down
    var cancelled = false
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pointer = event.changes.firstOrNull { it.id == down.id }
            if (pointer == null || !pointer.pressed || pointer.isConsumed || event.changes.count { it.pressed } > 1) {
                cancelled = true
                break
            }
            latest = pointer
            if ((pointer.position - down.position).getDistance() >= viewConfiguration.touchSlop) {
                if (selecting) pointer.consume() else cancelled = true
                break
            }
        }
    }
    return latest.takeUnless { cancelled }
}

internal class RangeDrag(
    private val state: LazyGridState,
    private val keys: List<MediaKey>,
    private val horizontalPadding: Int,
    private val onChange: (Set<MediaKey>) -> Unit,
) {
    private val indices = keys.withIndex().associate { it.value.row.id to it.index }
    private var range: SelectionRange<MediaKey>? = null
    private var endpoint: Int? = null

    var pointer by mutableStateOf<Offset?>(null)
        private set

    fun edgeSpeed(edge: Float, fastest: Float): Float {
        val position = pointer ?: return 0f
        val height = state.layoutInfo.viewportSize.height.toFloat()
        if (height <= 0f) return 0f
        val speed = EdgeScroll(height, edge, fastest).speedAt(position.y)
        return speed.takeIf { (it < 0f && state.canScrollBackward) || (it > 0f && state.canScrollForward) } ?: 0f
    }

    fun indexAt(position: Offset, nearest: Boolean = false): Int? {
        val cursor = Offset(position.x - horizontalPadding, position.y)
        val media = state.layoutInfo.visibleItemsInfo.filter { it.key in indices }
        val hit = media.firstOrNull {
            cursor.x >= it.offset.x && cursor.x < it.offset.x + it.size.width &&
                cursor.y >= it.offset.y && cursor.y < it.offset.y + it.size.height
        } ?: media.takeIf { nearest }?.minByOrNull {
            (Offset(it.offset.x + it.size.width / 2f, it.offset.y + it.size.height / 2f) - cursor).getDistanceSquared()
        }
        return hit?.let { indices[it.key] }
    }

    fun begin(anchor: Int, selected: Set<MediaKey>, position: Offset) {
        range = SelectionRange(keys, selected, anchor)
        endpoint = null
        update(anchor)
        move(position)
    }

    fun move(position: Offset) {
        if (range == null) return
        pointer = position
        extend()
    }

    fun extend() {
        pointer?.let { indexAt(it, nearest = true)?.let(::update) }
    }

    fun end() {
        pointer = null
        range = null
    }

    private fun update(index: Int) {
        if (index == endpoint) return
        endpoint = index
        range?.let { onChange(it.extendTo(index)) }
    }
}
