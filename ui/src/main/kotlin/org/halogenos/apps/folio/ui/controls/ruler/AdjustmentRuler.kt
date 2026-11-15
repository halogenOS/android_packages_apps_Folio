// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.controls.ruler

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import org.halogenos.apps.folio.core.controls.RulerFocus
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.edit.history.EditGesture

private const val LONG_TICK_EVERY = 10
private const val FRACTION_DIGITS = 2
private const val SPAN_ALPHA = 0.45f
private const val ZERO_ALPHA = 0.6f
private val rulerHeight = 48.dp
private val tickSpacing = 8.dp
private val shortTick = 12.dp
private val longTick = 22.dp
private val focusedTick = 40.dp
private val tickWidth = 2.dp
private val restingTickColor = Color.White.copy(alpha = 0.45f)
private val disabledTickColor = Color.White.copy(alpha = 0.2f)

@Composable
fun <K : Any> AdjustmentRuler(
    key: K,
    value: Int,
    scale: RulerScale,
    label: String,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
    onGestureStart: (() -> EditGesture?)?,
    modifier: Modifier = Modifier,
) {
    val change by rememberUpdatedState(onValueChange)
    val startGesture by rememberUpdatedState(onGestureStart)
    val latest by rememberUpdatedState(value)
    val number = rememberRulerNumber(scale, value)
    val view = LocalView.current
    val focus = remember(key, scale) { RulerFocus(scale.index(value)) }
    var frame by remember(focus) { mutableLongStateOf(0L) }
    var accepted by remember(focus) { mutableLongStateOf(0L) }
    fun emit(next: Int) {
        accepted++
        change(next)
        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
    }
    fun request(candidate: Int) {
        scale.accepted(shown = latest, candidate = candidate)?.let(::emit)
    }
    val selected = scale.index(value)
    LaunchedEffect(focus, selected, enabled, accepted) {
        val durationScale = if (enabled) currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f else 0f
        withFrameNanos { time ->
            focus.select(selected, time, durationScale)
            frame = time
        }
        while (focus.animating(frame)) frame = withFrameNanos { it }
    }
    val accent = MaterialTheme.colorScheme.primary
    Canvas(
        modifier.fillMaxWidth().height(rulerHeight)
            .semantics {
                contentDescription = label
                stateDescription = number
                progressBarRangeInfo = ProgressBarRangeInfo(scale.shown(value), scale.shownRange, scale.intervals - 1)
                if (enabled) {
                    setProgress { shown ->
                        val next = scale.fromShown(shown)
                        next?.let(::request)
                        next != null
                    }
                } else {
                    disabled()
                }
            }
            .onKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionLeft -> scale.stepped(latest, -1)
                    Key.DirectionRight -> scale.stepped(latest, 1)
                    Key.MoveHome -> scale.range.first
                    Key.MoveEnd -> scale.range.last
                    else -> null
                }
                if (enabled && step != null && event.type == KeyEventType.KeyDown) request(step)
                enabled && step != null
            }
            .focusable(enabled)
            .pointerInput(enabled, scale, key) {
                if (!enabled) return@pointerInput
                val spacing = tickSpacing.toPx()
                var dragged = 0f
                var tick = 0
                var gesture: EditGesture? = null
                fun endGesture() {
                    gesture?.commit()
                    gesture = null
                }
                try {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragged = scale.position(latest)
                            tick = scale.index(latest)
                            gesture = startGesture?.invoke()
                        },
                        onDragEnd = ::endGesture,
                        onDragCancel = ::endGesture,
                    ) { pointer, delta ->
                        pointer.consume()
                        dragged = (dragged - delta / spacing).coerceIn(0f, scale.intervals.toFloat())
                        val reached = dragged.roundToInt()
                        if (reached != tick) {
                            focus.dragTo(tick, reached)
                            tick = reached
                            emit(scale.value(reached))
                        }
                    }
                } finally {
                    endGesture()
                }
            },
    ) {
        val spacing = tickSpacing.toPx()
        val center = size.width / 2
        val position = scale.position(value)
        val middle = size.height / 2
        val inactive = if (enabled) restingTickColor else disabledTickColor
        for (tick in floor(position - center / spacing).toInt()..ceil(position + center / spacing).toInt()) {
            val x = center + (tick - position) * spacing
            val emphasis = focus.amount(tick, frame)
            val outside = tick !in 0..scale.intervals
            val resting = if (tick % LONG_TICK_EVERY == 0) longTick else shortTick
            val height = (resting + (focusedTick - resting) * emphasis).toPx()
            val color = when {
                outside -> disabledTickColor
                tick == selected -> accent
                emphasis > 0f -> accent.copy(alpha = SPAN_ALPHA + (1f - SPAN_ALPHA) * emphasis)
                scale.value(tick) == 0 -> accent.copy(alpha = ZERO_ALPHA)
                else -> inactive
            }
            drawLine(
                color,
                Offset(x, middle - height / 2),
                Offset(x, middle + height / 2),
                (tickWidth + 1.dp * emphasis).toPx(),
                StrokeCap.Round,
            )
        }
    }
}

@Composable
fun rememberRulerNumber(scale: RulerScale, value: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = FRACTION_DIGITS }
    }
    return format.format(scale.shown(value))
}
