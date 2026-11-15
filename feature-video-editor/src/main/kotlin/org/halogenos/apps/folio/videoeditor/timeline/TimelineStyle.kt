// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.withFontScaleLimit

private val LONG_VIDEO = MediaDuration.ofSeconds(3_600)

internal object TimelineSizes {
    val HorizontalPadding = 16.dp
    val StripHeight = 48.dp
    val LaneHeight = 40.dp
    val HitSize = 48.dp
    val PlayheadLineWidth = 2.dp
    val HandleWidth = 12.dp
    val SnapRadius = 8.dp
    val FlagHeight = 20.dp
    val EdgeScrollWidth = 24.dp
    val FrameLevelWidth = 6.dp
    val KeyframeMarkWidth = 24.dp
    val Gap = 8.dp
    val Unit = 4.dp

    fun flagWidth(duration: MediaDuration): Dp = if (duration >= LONG_VIDEO) 88.dp else 72.dp
}

internal object TimelineShapes {
    val Media = RoundedCornerShape(12.dp)
    val Micro = RoundedCornerShape(4.dp)
}

internal fun Density.timelineDetailThresholds() = TimelineDetailThresholds(
    frameTickPx = TimelineSizes.FrameLevelWidth.toPx(),
    keyframeMarkPx = TimelineSizes.KeyframeMarkWidth.toPx(),
)

internal fun Density.timelineGeometry(
    widthPx: Float,
    duration: MediaDuration,
    ruler: Dp,
    viewport: TimelineViewport,
    timing: TimelineTiming,
): TimelineGeometry? {
    val padding = TimelineSizes.HorizontalPadding.toPx()
    val axisWidth = widthPx - padding * 2
    if (axisWidth <= 0f) return null
    val shortestSpan = frameLevelSpan(duration, timing, FrameScale(axisWidth, TimelineSizes.FrameLevelWidth.toPx()))
    return TimelineGeometry(
        axis = TimelineAxis(duration, axisWidth, viewport.coerceIn(duration, shortestSpan)),
        shortestSpan = shortestSpan,
        horizontalPaddingPx = padding,
        stripTopPx = ruler.toPx(),
        stripHeightPx = TimelineSizes.StripHeight.toPx(),
        hitSizePx = TimelineSizes.HitSize.toPx(),
        playheadLineWidthPx = TimelineSizes.PlayheadLineWidth.toPx(),
        handleWidthPx = TimelineSizes.HandleWidth.toPx(),
        flagWidthPx = TimelineSizes.flagWidth(duration).toPx(),
        flagHeightPx = TimelineSizes.FlagHeight.toPx(),
    )
}

internal val Density.unscaledFont: Density get() = withFontScaleLimit(EditorType.FONT_SCALE_FIXED)

internal fun Density.frameScale(geometry: TimelineGeometry) =
    FrameScale(geometry.axis.widthPx, TimelineSizes.FrameLevelWidth.toPx())
