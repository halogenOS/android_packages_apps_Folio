// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.preview.video.InspectionScale
import org.halogenos.apps.folio.inspection.FrameSteps

interface TransportPositions<T : TimePoint<T>> {
    val state: StateFlow<TransportState<T>>

    fun readClock(): T

    fun scrub(position: T)

    fun inspect(position: T)

    suspend fun settle(): T?
}

interface TransportPlayback : FrameSteps {
    val capabilities: StateFlow<TransportCapabilities>

    fun play()

    fun pause()

    fun retry()

    fun setPlan(plan: RenderPlan<*>)

    fun setForeground(foreground: Boolean)

    fun trimMemory()

    fun release()

    suspend fun releaseAndJoin()
}

interface FrameReadback {
    suspend fun readPausedFrame(size: PixelSize, plan: RenderPlan<*>? = null): Bitmap?

    fun readShownFrame(): Bitmap?
}

interface InspectionZoom {
    fun setInspectionScale(scale: InspectionScale)
}

interface ClockSwitching<T : TimePoint<T>> {
    fun selectMode(position: T)
}

interface EditorTransport<T : TimePoint<T>> : TransportPositions<T>, TransportPlayback {
    fun createView(context: Context): View
}
