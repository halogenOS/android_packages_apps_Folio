// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.engine.preview.audio.AudioHealth
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions
import org.halogenos.apps.folio.inspection.Display
import org.halogenos.apps.folio.inspection.InspectionState

internal data class PlaybackState(val phase: PlayerPhase, val inspected: InspectionState) : SourceTransportState {
    val playing: Boolean get() = phase == PlayerPhase.PLAYING

    val health: TransportHealth
        get() = when (phase) {
            PlayerPhase.OPENING -> TransportHealth.Opening
            PlayerPhase.FAILED -> TransportHealth.Failed(TransportFailure.Player)
            PlayerPhase.PAUSED, PlayerPhase.PLAYING ->
                if (inspected.frameFailure == null) TransportHealth.Ready else TransportHealth.FrameFailed
        }

    val acknowledged: SourceTime? get() = inspected.shown?.time?.takeIf { !playing }

    fun settledOn(version: Int): Boolean {
        val requested = inspected.requested.version
        if (requested > version) return true
        return requested == version &&
            (!health.operable || health == TransportHealth.FrameFailed || acknowledged != null)
    }

    override fun <T : TimePoint<T>> on(positions: PlanPositions<T>) = TransportState(
        health = health,
        playing = playing,
        settling = health == TransportHealth.Ready && !playing &&
            (inspected.display as? Display.Inspected)?.settling == true,
        acknowledged = acknowledged?.let(positions::positionOf),
        target = positions.positionOf(inspected.target),
        holding = inspected.holding,
        audio = AudioHealth.Playable,
    )
}
