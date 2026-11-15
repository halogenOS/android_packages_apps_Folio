// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.inspection.InspectionQueue
import org.halogenos.apps.folio.core.inspection.InspectionRequest
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.preview.playback.FrameWait
import org.halogenos.apps.folio.engine.preview.timeline.PreviewPlan
import org.halogenos.apps.folio.engine.preview.video.Showing
import org.halogenos.apps.folio.engine.preview.video.VideoLane
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.inspection.frameOf
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal class PausedFrames(
    private val queue: InspectionQueue,
    private val preview: () -> PreviewPlan<*>,
    private val presenting: () -> PreviewSession?,
    private val playing: () -> Boolean,
    private val failed: (TransportFailure) -> Unit,
) {
    private val failedFrame = MutableStateFlow(false)
    private var fill: Job? = null

    val frameFailed: StateFlow<Boolean> = failedFrame.asStateFlow()

    fun clearFrameFailure() {
        failedFrame.value = false
    }

    fun sourceFrameAt(time: SourceTime): Frame = preview().positions.kept.source.at(time)

    suspend fun present(request: InspectionRequest): Boolean {
        val showing = presenting() ?: return false
        val position = preview().positions.frames.frameOf(request.time)
        val exact = queue.resolve(request, position.time)
        val valid = { queue.isCurrent(exact) && showing.active }
        try {
            val keyframeFirst = exact.presentation == Presentation.KEYFRAME_FIRST
            val shown = showing.lane.show(sourceFrameAt(position.time), keyframeFirst, valid) {
                awaitShown(it, exact, showing)
            }
            when (shown) {
                Showing.SHOWN -> Unit
                Showing.STOPPED -> return false
                Showing.FAILED -> return failFrame(showing.lane, exact)
            }
            failedFrame.value = false
            queue.markPresented(exact)
            if (!playing()) fillRing(exact)
            return true
        } catch (failure: GlFailure) {
            failed(TransportFailure.Gl(failure))
            return false
        } catch (failure: DecodeFailure) {
            return failFrame(showing.lane, exact)
        }
    }

    suspend fun failFrame(lane: VideoLane, request: InspectionRequest): Boolean {
        if (queue.isCurrent(request) && presenting() != null) failedFrame.value = true
        lane.closeDecoder()
        return false
    }

    suspend fun awaitShown(marker: MonotonicTime, request: InspectionRequest, showing: PreviewSession) =
        withContext(Dispatchers.Main.immediate) {
            if (!showing.active) return@withContext FrameWait.SURFACE_CHANGED
            showing.attached.view.awaitFrame(
                marker,
                current = { queue.isCurrent(request) },
                superseded = { queue.awaitSuperseded(request) },
                changed = showing::awaitEnd,
                awaitCommit = false,
            )
        }

    fun fillRing(request: InspectionRequest) {
        stopFill()
        val showing = presenting() ?: return
        val frame = sourceFrameAt(preview().positions.frames.frameOf(request.time).time)
        fill = showing.scope.launch {
            queue.exclusive {
                val valid = { isActive && queue.isCurrent(request) }
                if (!valid()) return@exclusive
                try {
                    showing.lane.fill(frame, valid)
                } catch (failure: GlFailure) {
                    failed(TransportFailure.Gl(failure))
                } catch (failure: DecodeFailure) {
                    showing.lane.closeDecoder()
                }
            }
        }
    }

    fun stopFill() {
        fill?.cancel()
    }
}
