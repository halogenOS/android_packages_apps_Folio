// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import org.halogenos.apps.folio.core.inspection.InspectionProgress
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.engine.preview.audio.AudioHealth
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions

internal data class EngineState(
    val health: TransportHealth,
    val playing: Boolean,
    val progress: InspectionProgress,
    val attached: Boolean,
    val holding: FrameStep?,
    val audio: AudioHealth,
) : SourceTransportState {
    val target: SourceTime get() = progress.requested.target

    val settling: Boolean
        get() = health !is TransportHealth.Failed && health != TransportHealth.FrameFailed && !playing &&
            progress.presenting

    val acknowledged: SourceTime?
        get() = progress.presented?.takeIf { it.version == progress.requested.version && !playing && attached }?.time

    override fun <T : TimePoint<T>> on(positions: PlanPositions<T>) = TransportState(
        health = health,
        playing = playing,
        settling = settling,
        acknowledged = acknowledged?.let(positions::positionOf),
        target = positions.positionOf(target),
        holding = holding,
        audio = audio,
    )
}
