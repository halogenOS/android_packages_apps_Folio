// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.edit.video.VideoSection

internal data class TimelinePartTarget(
    val section: VideoSection,
    val index: Int,
    val leftPx: Float,
    val widthPx: Float,
    val tapLeftPx: Float,
    val tapWidthPx: Float,
) {
    val centerXPx: Float get() = leftPx + widthPx / 2

    fun tapContains(axisXPx: Float): Boolean = axisXPx >= tapLeftPx && axisXPx <= tapLeftPx + tapWidthPx
}

internal fun timelinePartTargets(
    axis: TimelineAxis,
    cuts: VideoCuts,
    minimumTapWidthPx: Float,
): List<TimelinePartTarget> {
    require(minimumTapWidthPx.isFinite() && minimumTapWidthPx >= 0f) { "A tap width is a width" }
    return cuts.sections.mapIndexedNotNull { index, section ->
        axis.clip(section.visible)?.let { visible ->
            val left = axis.xAt(visible.start)
            val width = axis.xAt(visible.end) - left
            val tapWidth = if (axis.isFit) width else maxOf(width, minimumTapWidthPx)
            TimelinePartTarget(
                section,
                index,
                leftPx = left,
                widthPx = width,
                tapLeftPx = left + (width - tapWidth) / 2,
                tapWidthPx = tapWidth,
            )
        }
    }
}
