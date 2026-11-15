// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions
import org.halogenos.apps.folio.engine.preview.timeline.PositionKind
import org.halogenos.apps.folio.inspection.FrameSteps

class PreviewTransport<T : TimePoint<T>> internal constructor(
    private val engine: PreviewEngine,
    private val kind: PositionKind<T>,
) : EditorTransport<T>, FrameReadback, ClockSwitching<T>, FrameSteps by engine.steps {
    private val positions: PlanPositions<T> get() = kind.over(engine.positions.kept)

    override val state: StateFlow<TransportState<T>> = engine.state
        .map { it.on(positions) }
        .stateIn(engine.scope, SharingStarted.Eagerly, engine.state.value.on(positions))

    override val capabilities: StateFlow<TransportCapabilities> get() = engine.capabilities

    override fun readClock(): T = positions.positionOf(engine.readClock())

    override fun scrub(position: T) = engine.scrub(positions.sourceOf(position))

    override fun inspect(position: T) = engine.inspect(positions.sourceOf(position))

    override suspend fun settle(): T? = engine.settle()?.let(positions::positionOf)

    override fun play() = engine.play()

    override fun pause() = engine.pause()

    override fun retry() = engine.retry()

    override fun setPlan(plan: RenderPlan<*>) = engine.setPlan(plan)

    override fun setForeground(foreground: Boolean) = engine.setForeground(foreground)

    override fun trimMemory() = engine.trimMemory()

    override fun release() = engine.release()

    override suspend fun releaseAndJoin() = engine.releaseAndJoin()

    override fun createView(context: Context): View = engine.createView(context)

    override suspend fun readPausedFrame(size: PixelSize, plan: RenderPlan<*>?): Bitmap? =
        engine.readPausedFrame(size, plan)

    override fun readShownFrame(): Bitmap? = engine.readShownFrame()

    override fun selectMode(position: T) = engine.setMode(kind, positions.sourceOf(position))
}

class PreviewClocks internal constructor(engine: PreviewEngine, val zoom: InspectionZoom?) {
    val source = PreviewTransport(engine, PositionKind.Source)
    val result = PreviewTransport(engine, PositionKind.Result)
}
