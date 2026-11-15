// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R

private val MajorTick = TickStyle(height = 5.dp, stroke = 1.5.dp)
private val MinorTick = TickStyle(height = 3.dp, stroke = 1.dp)
private val FrameTick = TickStyle(height = 3.dp, stroke = 1.dp)
private val KeyframeTick = TickStyle(height = 6.dp, stroke = 2.dp)
private val LabelGap = 12.dp
private val FlagGap = 4.dp
private const val PERCENT = 100.0

private class TickStyle(val height: Dp, val stroke: Dp)

private class RulerLabel(val layout: TextLayoutResult, val leftPx: Float) {
    val span: ClosedFloatingPointRange<Float> = leftPx..(leftPx + layout.size.width)
}

@Composable
internal fun TimeRuler(
    duration: MediaDuration,
    viewport: TimelineViewport,
    timing: TimelineTiming,
    frames: FrameIndex,
    modifier: Modifier = Modifier,
    flag: () -> ClosedFloatingPointRange<Float>? = { null },
) {
    val measurer = rememberTextMeasurer()
    val locale = currentLocale()
    val labelStyle = MaterialTheme.typography.labelSmall.tabular()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val tickColor = MaterialTheme.colorScheme.outline
    val keyframeColor = MaterialTheme.colorScheme.primary
    val description = stringResource(R.string.video_timeline_ruler)
    val visible = viewport.visibleRange(duration)
    val zoomed = !viewport.isFit(duration)
    val percent = (visible.duration / duration * PERCENT).roundToInt().coerceIn(1, 99)
    val zoomState = pluralStringResource(R.plurals.video_timeline_visible_window, percent, percent)
    Spacer(
        modifier
            .fillMaxWidth()
            .semantics {
                traversalIndex = 0f
                contentDescription = description
                if (zoomed) {
                    stateDescription = zoomState
                    horizontalScrollAxisRange = ScrollAxisRange(
                        value = { visible.start.us.toFloat() },
                        maxValue = { (duration - visible.duration).us.toFloat() },
                    )
                }
            }
            .padding(horizontal = TimelineSizes.HorizontalPadding)
            .drawWithCache {
                val axis = TimelineAxis(duration, size.width, viewport)
                fun labelOf(time: SourceTime, scale: TimeRulerScale) =
                    measurer.measure(
                        rulerLabel(time, scale, locale),
                        labelStyle,
                        softWrap = false,
                        maxLines = 1,
                        density = unscaledFont,
                    )
                val scale = TimeRulerScale.finestFitting(axis.visibleRange.duration, size.width, LabelGap.toPx()) {
                    labelOf(axis.visibleRange.end, it).size.width.toFloat()
                }
                val detail = TimelineDetail(axis, timing, timelineDetailThresholds())
                val marked = detail.frameTicksVisible || detail.keyframeMarksVisible
                val ticks = rulerTicks(axis.visibleRange, scale)
                val labels = ticks.filter { it.major }.map { tick ->
                    val label = labelOf(tick.time, scale)
                    val farthestLeft = (size.width - label.size.width).coerceAtLeast(0f)
                    RulerLabel(label, (axis.xAt(tick.time) - label.size.width / 2f).coerceIn(0f, farthestLeft))
                }
                val marks = detail.rulerMarks(frames)
                val spans = labels.map { it.span }
                val flagGapPx = FlagGap.toPx()
                val hidden = derivedStateOf { labelsNearFlag(spans, flag(), flagGapPx) }
                onDrawBehind {
                    ticks.filter { it.major || !marked }.forEach { tick ->
                        drawTick(axis.xAt(tick.time), if (tick.major) MajorTick else MinorTick, tickColor)
                    }
                    labels.forEachIndexed { index, label ->
                        if (index !in hidden.value) drawText(label.layout, labelColor, Offset(label.leftPx, 0f))
                    }
                    marks.forEach { mark ->
                        when (mark.kind) {
                            TimelineMarkKind.FRAME -> drawTick(axis.xAt(mark.time), FrameTick, tickColor)
                            TimelineMarkKind.KEYFRAME -> drawTick(axis.xAt(mark.time), KeyframeTick, keyframeColor)
                        }
                    }
                }
            },
    )
}

private fun DrawScope.drawTick(x: Float, style: TickStyle, color: Color) {
    drawLine(color, Offset(x, size.height - style.height.toPx()), Offset(x, size.height), style.stroke.toPx())
}
