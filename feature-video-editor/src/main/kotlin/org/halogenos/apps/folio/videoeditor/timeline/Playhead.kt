// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.engine.preview.TransportState
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.FontScaleLimit
import org.halogenos.apps.folio.videoeditor.transport.FrameClock
import org.halogenos.apps.folio.videoeditor.transport.FrameClockText

private val SettlingRingRadius = 6.dp
private val SettlingRingStroke = 1.5.dp
private const val SETTLING_RING_SWEEP_DEGREES = 280f
private const val FULL_TURN_DEGREES = 360f
private const val SETTLING_TURN_MS = 900

@Composable
internal fun Playhead(
    facts: SourceFacts,
    transport: EditorTransport<SourceTime>,
    state: TransportState<SourceTime>,
    frameClock: FrameClock<SourceTime>,
    geometry: TimelineGeometry,
    traversalIndex: Float,
    onTypeTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.onSurface
    val ringColor = MaterialTheme.colorScheme.primary
    val ringAngle = settlingRingAngle(state.settling)
    val description = stringResource(R.string.video_timeline_playhead)
    val settlingTemplate = stringResource(R.string.video_timeline_playhead_settling)
    val locale = currentLocale()
    val visible by remember(geometry, frameClock) { derivedStateOf { geometry.axis.isVisible(frameClock.position) } }
    val scrub = { progress: Float -> transport.scrubAt(facts, progress) }.takeIf { state.health.operable }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val position = frameClock.position
            if (!geometry.axis.isVisible(position)) return@Canvas
            val x = geometry.playheadXPx(position)
            val lineWidth = geometry.playheadLineWidthPx
            drawRect(lineColor, Offset(x - lineWidth / 2, geometry.stripTopPx), Size(lineWidth, geometry.stripHeightPx))
            ringAngle?.let { angle ->
                val radius = SettlingRingRadius.toPx()
                drawArc(
                    ringColor,
                    startAngle = angle.value,
                    sweepAngle = SETTLING_RING_SWEEP_DEGREES,
                    useCenter = false,
                    topLeft = Offset(x - radius, geometry.flagHeightPx),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = SettlingRingStroke.toPx()),
                )
            }
        }
        if (visible) {
            TimeFlag(
                facts,
                frameClock,
                Modifier.offset { IntOffset(geometry.flagTargetBounds(frameClock.position).left.roundToInt(), 0) },
                onTypeTime,
            )
        }
        Box(
            Modifier.offset { IntOffset(0, geometry.knobTopPx.roundToInt()) }
                .fillMaxWidth()
                .height(TimelineSizes.HitSize)
                .systemGestureExclusion(),
        )
        Box(
            Modifier.offset {
                val knob = geometry.knobBounds(frameClock.position)
                IntOffset(knob.left.roundToInt(), knob.top.roundToInt())
            }
                .size(TimelineSizes.HitSize)
                .semantics {
                    this.traversalIndex = traversalIndex
                    contentDescription = description
                    val shownTime = frameClock.semanticPosition.clockText(locale)
                    stateDescription = if (state.settling) settlingTemplate.format(locale, shownTime) else shownTime
                    playbackProgress(frameClock, facts, scrub)
                },
        )
    }
}

@Composable
private fun TimeFlag(
    facts: SourceFacts,
    frameClock: FrameClock<SourceTime>,
    modifier: Modifier,
    onTypeTime: () -> Unit,
) {
    val typeTime = stringResource(R.string.video_timeline_type_time)
    val locale = currentLocale()
    val flagWidth = TimelineSizes.flagWidth(facts.duration)
    val style = MaterialTheme.typography.bodySmall.tabular()
        .copy(color = MaterialTheme.colorScheme.surface, fontWeight = FontWeight.Medium)
    FontScaleLimit(EditorType.FONT_SCALE_FIXED) {
        Box(
            modifier
                .size(max(flagWidth, TimelineSizes.HitSize), max(TimelineSizes.FlagHeight, TimelineSizes.HitSize))
                .clearAndSetSemantics {
                    role = Role.Button
                    text = AnnotatedString(frameClock.semanticPosition.clockText(locale))
                    onClick(label = typeTime) {
                        onTypeTime()
                        true
                    }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier.size(flagWidth, TimelineSizes.FlagHeight)
                    .background(MaterialTheme.colorScheme.onSurface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                FrameClockText(frameClock, facts.duration.clockText(locale), style) { it.clockText(locale) }
            }
        }
    }
}

@Composable
private fun settlingRingAngle(settling: Boolean): State<Float>? =
    if (settling) {
        rememberInfiniteTransition().animateFloat(
            initialValue = 0f,
            targetValue = FULL_TURN_DEGREES,
            animationSpec = infiniteRepeatable(tween(SETTLING_TURN_MS, easing = LinearEasing)),
        )
    } else {
        null
    }

internal fun SemanticsPropertyReceiver.playbackProgress(
    frameClock: FrameClock<SourceTime>,
    facts: SourceFacts,
    scrub: ((Float) -> Boolean)?,
) {
    progressBarRangeInfo = ProgressBarRangeInfo(
        (frameClock.semanticPosition.us.toFloat() / facts.duration.us).coerceIn(0f, 1f),
        0f..1f,
    )
    if (scrub != null) setProgress(action = scrub) else disabled()
}
