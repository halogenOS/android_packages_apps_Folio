// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.content.Context
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions
import org.halogenos.apps.folio.engine.preview.timeline.PositionKind
import org.halogenos.apps.folio.inspection.FrameSteps

internal interface SourceTransportState {
    fun <T : TimePoint<T>> on(positions: PlanPositions<T>): TransportState<T>
}

internal interface PreviewEngine : FrameReadback {
    val scope: CoroutineScope
    val state: StateFlow<SourceTransportState>
    val capabilities: StateFlow<TransportCapabilities>
    val positions: PlanPositions<*>
    val steps: FrameSteps
    val plan: RenderPlan<*>

    fun readClock(): SourceTime

    fun scrub(time: SourceTime)

    fun inspect(time: SourceTime)

    suspend fun settle(): SourceTime?

    fun play()

    fun pause()

    fun retry()

    fun setPlan(plan: RenderPlan<*>)

    fun setMode(kind: PositionKind<*>, at: SourceTime)

    fun setForeground(foreground: Boolean)

    fun trimMemory()

    fun release()

    suspend fun releaseAndJoin()

    fun createView(context: Context): View
}
