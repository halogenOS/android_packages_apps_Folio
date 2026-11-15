// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts

internal fun at(us: Long) = SourceTime(us)

internal fun span(us: Long) = MediaDuration(us)

internal fun interval(startUs: Long, endUs: Long) = SourceInterval(SourceTime(startUs), SourceTime(endUs))

internal fun window(startUs: Long, spanUs: Long) = TimelineViewport.Window(SourceTime(startUs), MediaDuration(spanUs))

internal fun axis(durationUs: Long, widthPx: Float, viewport: TimelineViewport = TimelineViewport.Fit) =
    TimelineAxis(MediaDuration(durationUs), widthPx, viewport)

internal fun frames(vararg timesUs: Long, syncUs: LongArray = LongArray(0)) = FrameIndex.of(timesUs, syncTimes = syncUs)

internal fun cuts(
    durationUs: Long,
    startUs: Long = 0,
    endUs: Long = durationUs,
    splitsUs: List<Long> = emptyList(),
    removed: Set<SourceInterval> = emptySet(),
) = VideoCuts(MediaDuration(durationUs), SourceTime(startUs), SourceTime(endUs), splitsUs.map(::SourceTime), removed)

internal fun geometry(
    axis: TimelineAxis,
    horizontalPaddingPx: Float = 24f,
    stripTopPx: Float = 28f,
    stripHeightPx: Float = 96f,
    handleWidthPx: Float = 4f,
    flagWidthPx: Float = 0f,
    flagHeightPx: Float = 0f,
) = TimelineGeometry(
    axis,
    shortestSpan = MediaDuration(1),
    horizontalPaddingPx = horizontalPaddingPx,
    stripTopPx = stripTopPx,
    stripHeightPx = stripHeightPx,
    hitSizePx = 48f,
    playheadLineWidthPx = 2f,
    handleWidthPx = handleWidthPx,
    flagWidthPx = flagWidthPx,
    flagHeightPx = flagHeightPx,
)

internal val defaultThresholds = TimelineDetailThresholds(frameTickPx = 6f, keyframeMarkPx = 24f)
