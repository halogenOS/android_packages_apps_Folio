// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.grid

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.halogenos.apps.folio.core.library.TimelineExtent
import org.halogenos.apps.folio.core.library.TimelineLayout
import org.halogenos.apps.folio.core.library.TimelineRowKind
import org.halogenos.apps.folio.core.library.TimelineScrollTarget
import org.halogenos.apps.folio.library.R

private const val REVEAL_MILLISECONDS = 160
private const val HIDE_AFTER_MILLISECONDS = 600L
private const val KEYBOARD_STEPS_PER_VIEWPORT = 10
private val trackWidth = 48.dp
private val thumbLength = 48.dp
private val barWidth = 4.dp
private val trackInset = 8.dp
private val edgeTouchWidth = 18.dp
private val barRestingInset = 1.dp
private val barRevealTravel = 15.dp
private const val TRACK_ALPHA = 0.15f
private const val THUMB_RESTING_ALPHA = 0.4f
private val bubbleTrackClearance = 52.dp
private val bubbleOffset = 44.dp

@Composable
internal fun TimelineScroller(
    layout: TimelineLayout,
    state: LazyGridState,
    headers: List<String>,
    dateLabel: (LocalDate?) -> String,
    headerStyle: TextStyle,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val measurer = rememberTextMeasurer()
    val extent = remember(layout, width, density, headers, headerStyle, measurer, enabled) {
        with(density) {
            val side = TimelineSpacing.side.roundToPx()
            val gap = TimelineSpacing.gap.roundToPx()
            val cells = layout.cellHeights(width, side, gap)
            val textWidth = (width - 2 * side - TimelineSpacing.headerStart.roundToPx()).coerceAtLeast(1)
            val headerPadding = TimelineSpacing.headerTop.roundToPx() + TimelineSpacing.headerBottom.roundToPx()
            val headerHeights = headers.map { label ->
                val constraints = Constraints(maxWidth = textWidth)
                val text = if (!enabled || width == 0) 1
                else measurer.measure(AnnotatedString(label), headerStyle, constraints = constraints).size.height
                text + headerPadding
            }
            var section = -1
            val rowHeights = layout.rows.map { row ->
                when (row.kind) {
                    TimelineRowKind.HEADER -> headerHeights[++section]
                    TimelineRowKind.SQUARE -> cells.square
                    TimelineRowKind.WIDE -> cells.wide
                }
            }
            TimelineExtent(layout, rowHeights, gap, TimelineSpacing.bottom.roundToPx())
        }
    }
    val available by remember(state, enabled) {
        derivedStateOf {
            enabled && width > 0 && state.layoutInfo.viewportSize.height > 0 &&
                (state.canScrollBackward || state.canScrollForward)
        }
    }
    val progress by remember(state, extent) {
        derivedStateOf {
            when {
                !state.canScrollBackward -> 0f
                !state.canScrollForward -> 1f
                else -> {
                    val position = extent.position(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
                    val range = extent.scrollRange(state.layoutInfo.viewportSize.height).coerceAtLeast(1)
                    (position.toDouble() / range).toFloat().coerceIn(0f, 1f)
                }
            }
        }
    }
    val scroller = remember(state) { TimelineScrollerState() }
    DisposableEffect(scroller) { onDispose { scroller.close() } }
    LaunchedEffect(scroller, extent, enabled) {
        scroller.requests.collectLatest { request ->
            if (request !is ScrollRequest.To || !enabled || layout.itemCount == 0) return@collectLatest
            val range = extent.scrollRange(state.layoutInfo.viewportSize.height)
            val target = if (request.position >= range && range > 0) TimelineScrollTarget(layout.itemCount - 1, 0)
            else extent.at(request.position.coerceIn(0, range))
            state.scrollToItem(target.itemIndex, target.offset)
        }
    }
    var focused by remember { mutableStateOf(false) }
    var trackHeight by remember { mutableIntStateOf(0) }
    var bubbleHeight by remember { mutableIntStateOf(0) }
    val viewportHeight by remember(state) { derivedStateOf { state.layoutInfo.viewportSize.height } }
    val inset = with(density) { trackInset.toPx() }
    val thumbHeight = minOf(with(density) { thumbLength.toPx() }, trackHeight.toFloat())
    val travel = (trackHeight - thumbHeight).coerceAtLeast(1f)
    LaunchedEffect(scroller) {
        snapshotFlow { state.isScrollInProgress || scroller.dragging }.collectLatest { active ->
            if (!active) delay(HIDE_AFTER_MILLISECONDS)
            scroller.expose(active)
        }
    }
    val reveal by animateFloatAsState(
        if (scroller.exposed || focused || scroller.dragging) 1f else 0f,
        tween(REVEAL_MILLISECONDS),
    )
    val move by rememberUpdatedState { y: Float ->
        val fraction = ((y - inset - thumbHeight / 2f) / travel).coerceIn(0f, 1f)
        scroller.dragTo(fraction, extent.positionAtFraction(fraction, state.layoutInfo.viewportSize.height))
    }
    Box(
        modifier.fillMaxSize().clipToBounds().onSizeChanged { width = it.width }.edgeDrag(
            available,
            with(density) { edgeTouchWidth.toPx() },
            direction,
            onStart = {
                scroller.startDrag()
                move(it)
            },
            onMove = { move(it) },
            onEnd = scroller::endDrag,
        ),
    ) {
        content()
        if (!available) return@Box
        val value = if (scroller.dragging) scroller.draggedProgress else progress
        val date by remember(state, layout) {
            derivedStateOf { layout.rows.getOrNull(layout.rowForItem(state.firstVisibleItemIndex))?.date }
        }
        val hint = dateLabel(date)
        val palette = MaterialTheme.colorScheme
        val label = stringResource(R.string.timeline_position)
        Canvas(
            Modifier.align(Alignment.CenterEnd).width(trackWidth).fillMaxHeight().padding(vertical = trackInset)
                .onSizeChanged { trackHeight = it.height }
                .onFocusChanged {
                    focused = it.isFocused
                    if (!focused) scroller.releaseKeyboard()
                }
                .onKeyEvent { event ->
                    when (event.type) {
                        KeyEventType.KeyUp -> {
                            scroller.releaseKeyboard()
                            false
                        }
                        KeyEventType.KeyDown -> {
                            val viewport = state.layoutInfo.viewportSize.height
                            val step = (viewport / KEYBOARD_STEPS_PER_VIEWPORT).toLong()
                            val current = scroller.keyboardTarget
                                ?: extent.position(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
                            val target = when (event.key) {
                                Key.DirectionUp -> current - step
                                Key.DirectionDown -> current + step
                                Key.PageUp -> current - viewport
                                Key.PageDown -> current + viewport
                                Key.MoveHome -> 0L
                                Key.MoveEnd -> extent.scrollRange(viewport)
                                else -> return@onKeyEvent false
                            }.coerceIn(0, extent.scrollRange(viewport))
                            scroller.stepTo(target)
                        }
                        else -> false
                    }
                }
                .focusable()
                .semantics {
                    contentDescription = label
                    stateDescription = hint
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                    setProgress { fraction ->
                        extent.positionAtFraction(fraction, state.layoutInfo.viewportSize.height)
                            ?.let(scroller::scrollTo) ?: false
                    }
                },
        ) {
            val bar = barWidth.toPx()
            val distance = barRestingInset.toPx() + barRevealTravel.toPx() * reveal
            val x = if (direction == LayoutDirection.Rtl) distance - bar else size.width - distance
            drawRoundRect(
                palette.onSurfaceVariant.copy(alpha = TRACK_ALPHA * reveal),
                Offset(x, 0f),
                Size(bar, size.height),
                CornerRadius(bar),
            )
            drawRoundRect(
                palette.primary.copy(alpha = THUMB_RESTING_ALPHA + (1f - THUMB_RESTING_ALPHA) * reveal),
                Offset(x, value * travel),
                Size(bar, thumbHeight),
                CornerRadius(bar),
            )
        }
        if (scroller.dragging) {
            Surface(
                Modifier.align(Alignment.TopEnd)
                    .widthIn(max = with(density) { (width - bubbleTrackClearance.roundToPx()).coerceAtLeast(1).toDp() })
                    .onSizeChanged { bubbleHeight = it.height }
                    .offset {
                        val top = (inset + value * travel).roundToInt()
                        val lowest = (viewportHeight - bubbleHeight).coerceAtLeast(0)
                        IntOffset(-bubbleOffset.roundToPx(), top.coerceIn(0, lowest))
                    },
                shape = RoundedCornerShape(12.dp),
                color = palette.primary,
                contentColor = palette.onPrimary,
                shadowElevation = 3.dp,
            ) {
                Text(
                    hint,
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
