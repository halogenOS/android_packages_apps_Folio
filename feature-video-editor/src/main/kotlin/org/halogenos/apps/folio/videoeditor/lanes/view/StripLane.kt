// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.lanes.view

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.videoeditor.lanes.LaneMark
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorShapes
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType

private val NameMinimumLane = 160.dp
private const val NAME_SHARE_OF_LANE = 0.5f
private const val PLATE_ALPHA = 0.86f
private const val SHIMMER_LOW = 0.3f
private const val SHIMMER_HIGH = 0.8f
private const val SHIMMER_STILL = 0.5f
private const val SHIMMER_MS = 900

internal class LanePalette(val container: Color, val content: Color)

internal enum class LaneRole {
    PRIMARY,
    SECONDARY,
    ;

    val palette: LanePalette
        @Composable get() = when (this) {
            PRIMARY -> LanePalette(EditorColors.lanePrimary, EditorColors.onLanePrimary)
            SECONDARY -> LanePalette(EditorColors.laneSecondary, EditorColors.onLaneSecondary)
        }
}

internal enum class LaneState {
    LOADING,
    READY,
    FAILED,
}

internal val AudioAnalysisState.laneState: LaneState
    get() = when (this) {
        AudioAnalysisState.Loading -> LaneState.LOADING
        is AudioAnalysisState.Ready -> LaneState.READY
        is AudioAnalysisState.Failed -> LaneState.FAILED
    }

internal fun laneNameMaxWidth(laneWidth: Dp): Dp? =
    if (laneWidth < NameMinimumLane) null else laneWidth * NAME_SHARE_OF_LANE

@Composable
internal fun laneLoadingAlpha(loading: Boolean): State<Float> {
    val still = remember(loading) { mutableFloatStateOf(if (loading) SHIMMER_STILL else 1f) }
    if (!loading || !ValueAnimator.areAnimatorsEnabled()) return still
    return rememberInfiniteTransition(label = "lane loading").animateFloat(
        initialValue = SHIMMER_LOW,
        targetValue = SHIMMER_HIGH,
        animationSpec = infiniteRepeatable(tween(SHIMMER_MS, easing = LinearEasing)),
        label = "lane loading alpha",
    )
}

internal data class LabelPlacement(val left: Float, val width: Float)

internal fun placeLaneLabel(laneWidth: Float, labelWidth: Float, gap: Float, playheadX: Float?): LabelPlacement {
    val atStart = LabelPlacement(gap, labelWidth)
    if (playheadX == null) return atStart
    val end = laneWidth - gap
    val before = playheadX - 2 * gap
    val after = end - (playheadX + gap)
    return when {
        before >= labelWidth -> atStart
        after >= labelWidth -> LabelPlacement(end - labelWidth, labelWidth)
        before >= after -> LabelPlacement(gap, before.coerceAtLeast(0f))
        else -> LabelPlacement(end - after, after)
    }
}

@Composable
internal fun StripLane(
    title: String,
    description: String,
    stateText: String,
    state: LaneState,
    marks: Set<LaneMark>,
    palette: LanePalette,
    playheadX: () -> Float?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val spokenState = (listOf(stateText) + marks.map { stringResource(it.label) }).joinToString(", ")
    BoxWithConstraints(
        modifier.clip(EditorShapes.Media).semantics {
            contentDescription = description
            stateDescription = spokenState
        },
    ) {
        content()
        laneNameMaxWidth(maxWidth)?.let { limit ->
            LanePlate(title, marks, palette, Modifier.clearOfPlayhead(limit, playheadX))
        }
        if (state == LaneState.FAILED) {
            Text(
                stateText,
                Modifier.align(Alignment.Center)
                    .clearAndSetSemantics {}
                    .background(palette.container.copy(alpha = PLATE_ALPHA), EditorShapes.Micro)
                    .padding(horizontal = EditorSpacing.Unit),
                color = palette.content,
                style = EditorType.Micro,
                maxLines = 1,
            )
        }
    }
}

private fun Modifier.clearOfPlayhead(limit: Dp, playheadX: () -> Float?): Modifier = layout { measurable, constraints ->
    val margin = EditorSpacing.Unit.roundToPx()
    val natural = measurable.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(limit.roundToPx())
    val place = placeLaneLabel(constraints.maxWidth.toFloat(), natural.toFloat(), margin.toFloat(), playheadX())
    val width = place.width.roundToInt()
    val plate = if (width > 0) measurable.measure(Constraints(maxWidth = width)) else null
    layout(constraints.maxWidth, (plate?.height ?: 0) + margin) { plate?.place(place.left.roundToInt(), margin) }
}

@Composable
private fun LanePlate(title: String, marks: Set<LaneMark>, palette: LanePalette, modifier: Modifier) {
    Row(
        modifier
            .clearAndSetSemantics {}
            .background(palette.container.copy(alpha = PLATE_ALPHA), EditorShapes.Micro)
            .padding(horizontal = EditorSpacing.Unit),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Unit),
    ) {
        Text(
            title,
            Modifier.weight(1f, fill = false),
            color = palette.content,
            style = EditorType.Micro,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        marks.forEach { mark -> AppIconImage(mark.icon, size = EditorSpacing.MarkIconSize, tint = palette.content) }
    }
}
