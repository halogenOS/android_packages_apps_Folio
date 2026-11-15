// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.ui.geometry.Offset
import kotlin.time.Duration.Companion.milliseconds

private val SnapReleasingHold = 300.milliseconds

internal fun timelineMovedAfterHold(downUptimeMs: Long, moveUptimeMs: Long): Boolean =
    moveUptimeMs >= downUptimeMs && (moveUptimeMs - downUptimeMs).milliseconds >= SnapReleasingHold

internal enum class TimelineDoubleTap {
    RULER,
    STRIP,
}

internal fun timelineDoubleTap(hit: TimelineHit, rulerVisible: Boolean, aboveStrip: Boolean): TimelineDoubleTap? =
    when {
        rulerVisible && (hit == TimelineHit.Ruler || hit == TimelineHit.Knob && aboveStrip) -> TimelineDoubleTap.RULER
        !rulerVisible && (hit is TimelineHit.Part || hit == TimelineHit.Strip) -> TimelineDoubleTap.STRIP
        else -> null
    }

internal data class PendingTimelineTap(val position: Offset, val hit: TimelineHit, val doubleTap: TimelineDoubleTap)
