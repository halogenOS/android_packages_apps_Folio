// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import kotlin.time.Duration
import org.halogenos.apps.folio.core.video.ClockAnchor
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ProgressClock
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.inspection.InspectionState

internal data class PlaybackState(
    val phase: PlaybackPhase,
    val inspected: InspectionState,
    val positionSaveFailed: Boolean,
)

internal sealed interface PlaybackPhase {
    data object Opening : PlaybackPhase

    data class Failed(val cause: PlaybackFailure) : PlaybackPhase

    data class Opened(val duration: MediaDuration, val motion: PlaybackMotion) : PlaybackPhase {
        init {
            require(!duration.isZero) { "A playable video lasts longer than zero" }
        }

        val end: SourceTime get() = SourceTime.START + duration

        fun positionAt(time: Duration, paused: SourceTime): SourceTime {
            val position = when (motion) {
                PlaybackMotion.Paused -> paused
                is PlaybackMotion.Starting -> motion.position
                is PlaybackMotion.Playing -> motion.positionAt(time)
            }
            return minOf(position, end)
        }
    }
}

internal sealed interface PlaybackMotion {
    data object Paused : PlaybackMotion

    data class Starting(val position: SourceTime) : PlaybackMotion

    data class Playing(val progress: ProgressClock, val native: ClockAnchor?) : PlaybackMotion {
        fun positionAt(time: Duration): SourceTime =
            native?.let { progress.read(it.positionAt(time)) } ?: progress.origin
    }
}
