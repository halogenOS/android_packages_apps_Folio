// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.inspection.InspectionQueue
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.preview.audio.AudioLane
import org.halogenos.apps.folio.engine.preview.playback.FrameWait
import org.halogenos.apps.folio.engine.preview.timeline.PreviewPlan
import org.halogenos.apps.folio.engine.preview.video.PlayCallbacks
import org.halogenos.apps.folio.engine.preview.video.VideoLane
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.inspection.frameOf
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal class PlayedView(
    val displayFrame: MediaDuration,
    val awaitShown: suspend (MonotonicTime) -> FrameWait,
    val awaitDisplayFrame: suspend () -> Unit,
)

internal class PlanPlays(private val queue: InspectionQueue, private val audio: AudioLane) {
    private var job: Job? = null
    private val shown = MutableStateFlow<Frame?>(null)
    private var started = SourceTime.START

    val running: Boolean get() = job != null

    val position: SourceTime get() = shown.value?.time ?: started

    fun start(
        scope: CoroutineScope,
        lane: VideoLane,
        preview: PreviewPlan<*>,
        from: SourceTime,
        view: PlayedView,
        ended: () -> Unit,
        failed: suspend (failure: TransportFailure, replaced: Boolean) -> Unit,
    ): Boolean {
        val kept = preview.positions.kept
        val start = kept.playStart(preview.positions.frames.frameOf(from).time)
        if (!audio.acquireFocus()) return false
        shown.value = null
        started = from
        job = scope.launch {
            val callbacks = PlayCallbacks(
                startClock = { audio.play(scope, kept.timeline, preview.audio, kept.resultTime(start)) },
                awaitShown = view.awaitShown,
                awaitDisplayFrame = view.awaitDisplayFrame,
                valid = { isActive },
                onShown = { shown.value = it },
            )
            try {
                val reached = queue.exclusive { lane.play(kept, start, view.displayFrame, callbacks) }
                ensureActive()
                if (reached) ended()
            } catch (failure: GlFailure) {
                failed(TransportFailure.Gl(failure), !isActive)
            } catch (failure: DecodeFailure) {
                failed(TransportFailure.Media(failure), !isActive)
            }
        }
        return true
    }

    fun stop(): Frame? {
        val stopped = job
        job = null
        stopped?.cancel()
        audio.stop()
        return shown.value.takeIf { stopped != null }
    }
}
