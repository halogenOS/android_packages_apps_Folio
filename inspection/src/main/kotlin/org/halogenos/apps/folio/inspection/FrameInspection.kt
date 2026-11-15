// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import android.content.Context
import android.net.Uri
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.inspection.InspectionProgress
import org.halogenos.apps.folio.core.inspection.InspectionQueue
import org.halogenos.apps.folio.core.inspection.InspectionRequest
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.inspection.FrameSeeker.Result
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DecodeTarget
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.FrameCodecs
import org.halogenos.apps.folio.media.decode.IndexedVideo
import org.halogenos.apps.folio.media.decode.VideoTrack

enum class Handover {
    PLAYER_SHOWN,
    OUTPUT_LOST,
    PLAYER_UNRESPONSIVE,
}

private class Steps(val holding: FrameStep?, val moving: Boolean)

private data class Inspected(
    val size: PixelSize? = null,
    val index: FrameIndexState = FrameIndexState.Reading,
    val selected: Frame? = null,
    val frameFailure: DecodeFailure? = null,
    val attached: Boolean = false,
) {
    val video: IndexedVideo? get() = (index as? FrameIndexState.Read)?.video
}

sealed interface SteppedFrames {
    data object OfSource : SteppedFrames

    class Given(val frames: () -> FrameIndex) : SteppedFrames
}

class FrameInspection(
    context: Context,
    source: Uri,
    private val stepped: SteppedFrames,
    codecs: FrameCodecs = DeviceFrameCodecs,
) : FrameSteps {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val inspected = MutableStateFlow(Inspected())
    private val queue = InspectionQueue(scope, SourceTime.START, present = ::present)
    private val seeker = FrameSeeker(context, source, codecs, scope)
    private val stepper = FrameStepper(scope, queue, Moves(), MonotonicHoldClock)
    private var player: InspectedPlayer? = null
    private var outputs: FrameOutputs? = null

    val state: StateFlow<InspectionState> =
        combine(
            inspected,
            queue.state,
            stepper.holding,
            stepper.moving,
            seeker.playerOutput,
        ) { inspected, progress, holding, moving, output ->
            stateOf(inspected, progress, Steps(holding, moving), output)
        }.stateIn(
            scope,
            SharingStarted.Eagerly,
            stateOf(inspected.value, queue.state.value, Steps(holding = null, moving = false), PlayerOutput.NONE),
        )

    val requested: InspectionRequest get() = queue.requested

    val target: SourceTime get() = requested.target

    private val frames: FrameIndex? get() = inspected.value.video?.steppedFrames

    private val IndexedVideo.steppedFrames: FrameIndex
        get() = when (stepped) {
            SteppedFrames.OfSource -> frames
            is SteppedFrames.Given -> stepped.frames()
        }

    init {
        scope.launch {
            val index = try {
                withContext(Dispatchers.IO) {
                    VideoTrack.open(context, source).use { track ->
                        inspected.update { it.copy(size = track.displaySize) }
                        FrameIndexState.Read(track.index(codecs))
                    }
                }
            } catch (failure: DecodeFailure) {
                this@FrameInspection.warn("The frame index could not be read, so frame steps stay off", failure)
                FrameIndexState.Unreadable(failure)
            }
            inspected.update { it.copy(index = index) }
        }
    }

    fun connect(player: InspectedPlayer?) {
        onMainThread()
        if (player === this.player) return
        stepper.stop()
        if (this.player != null) {
            seeker.playerReleased()
            seeker.outputsChanged(outputs)
            queue.forgetPresented()
        }
        this.player = player
        if (player != null && outputs != null) showRequestedWith(player)
    }

    fun seek(time: SourceTime, presentation: Presentation) {
        onMainThread()
        stepper.stop()
        queue.submit(request(time, presentation))
    }

    fun pause() {
        onMainThread()
        stepper.endHold()
        pausePlayer()
    }

    override fun step(step: FrameStep) {
        onMainThread()
        if (player != null) stepper.step(step)
    }

    override fun hold(step: FrameStep) {
        onMainThread()
        if (player != null && outputs != null) stepper.hold(step)
    }

    override fun endHold() {
        onMainThread()
        stepper.endHold()
    }

    suspend fun handBack(): Handover {
        onMainThread()
        stepper.stop()
        val player = checkNotNull(player) { "Only a connected player can show the video" }
        val from = inspected.value.selected?.time ?: queue.requested.target
        return when (queue.exclusive { seeker.handBack(player, from) }) {
            Result.PRESENTED -> {
                inspected.update { it.copy(selected = null) }
                queue.forgetPresented()
                Handover.PLAYER_SHOWN
            }
            Result.PLAYER_UNRESPONSIVE -> Handover.PLAYER_UNRESPONSIVE
            Result.OUTPUT_CHANGED, Result.SUPERSEDED -> Handover.OUTPUT_LOST
        }
    }

    fun createOutputs(context: Context): FrameOutputs =
        FrameOutputs(context).apply {
            onReady = { attach(this) }
            onLost = { detach(this) }
        }

    fun close() {
        onMainThread()
        stepper.stop()
        player = null
        outputs = null
        seeker.outputsChanged(null)
        seeker.playerReleased()
        scope.cancel()
    }

    private fun attach(outputs: FrameOutputs) {
        onMainThread()
        queue.forgetPresented()
        this.outputs?.takeIf { it !== outputs }?.let(::detach)
        this.outputs = outputs
        inspected.update { it.copy(attached = true) }
        seeker.outputsChanged(outputs)
        player?.let(::showRequestedWith)
    }

    private fun detach(outputs: FrameOutputs): Job? {
        onMainThread()
        queue.forgetPresented()
        if (outputs === this.outputs) {
            stepper.stop()
            val paused = player?.pause()
            seeker.outputsChanged(null)
            player?.route(null)
            this.outputs = null
            inspected.update { it.copy(attached = false) }
            paused?.let(::settle)
        }
        return seeker.cleanup
    }

    private fun showRequestedWith(player: InspectedPlayer) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            queue.exclusive { seeker.attachPlayer(player) { this@FrameInspection.player === player } }
        }
        queue.submit(queue.requested)
    }

    private fun pausePlayer() {
        player?.pause()?.let(::settle)
    }

    private fun settle(position: SourceTime) {
        val index = frames ?: return
        if (!queue.state.value.presenting) queue.submit(request(index.atPlaybackPosition(position).time))
    }

    private fun request(time: SourceTime, presentation: Presentation = Presentation.EXACT): InspectionRequest {
        inspected.update { it.copy(frameFailure = null) }
        val index = frames
        val end = time.takeIf { index != null && index.atOrAfter(time) == null }
        return queue.request(index?.frameOf(time)?.time ?: time, presentation, end)
    }

    private suspend fun present(request: InspectionRequest): Boolean {
        val player = player ?: return false
        val video = inspected.first { it.index != FrameIndexState.Reading }.video
        val frame = video?.steppedFrames?.frameOf(request.time)
        val exact = queue.resolve(request, frame?.time ?: request.time)
        val result = try {
            if (video == null) {
                seeker.seekPlayer(player, exact.time)
            } else {
                val target = DecodeTarget(exact.time, video.frames.keyframeAtOrBefore(exact.time), exact.presentation)
                seeker.inspect(player, target, video, { queue.isCurrent(exact) }, { queue.awaitSuperseded(exact) })
            }
        } catch (failure: DecodeFailure) {
            return frameFailed(exact, failure)
        }
        if (result != Result.PRESENTED) return false
        inspected.update { it.copy(selected = frame, frameFailure = null) }
        if (video != null) queue.markPresented(exact)
        return true
    }

    private fun frameFailed(request: InspectionRequest, failure: DecodeFailure): Boolean {
        warn("The requested video frame could not be shown", failure)
        if (queue.isCurrent(request) && outputs != null) inspected.update { it.copy(frameFailure = failure) }
        return false
    }

    private fun stateOf(
        inspected: Inspected,
        progress: InspectionProgress,
        steps: Steps,
        output: PlayerOutput,
    ): InspectionState {
        val acknowledged = progress.presented?.takeIf {
            it.version == progress.requested.version && inspected.attached && output != PlayerOutput.SHOWN
        }
        val shown = acknowledged?.let { inspected.video?.steppedFrames?.at(it.time) }
        val display = when {
            steps.holding != null -> Display.Holding(steps.holding, shown)
            output == PlayerOutput.SHOWN -> Display.PlayerShown
            else -> Display.Inspected(shown, settling = progress.presenting || steps.moving)
        }
        return InspectionState(inspected.size, inspected.index, progress.requested, display, inspected.frameFailure)
    }

    private fun onMainThread() =
        check(Looper.myLooper() == Looper.getMainLooper()) { "Frame inspection runs on the main thread" }

    private inner class Moves : FrameMoves {
        override val frames: FrameIndex? get() = this@FrameInspection.frames

        override val selected: Frame? get() = inspected.value.selected?.let { frames?.at(it.time) }

        override fun pausePlayer() = this@FrameInspection.pausePlayer()

        override suspend fun show(time: SourceTime): Boolean = queue.await(request(time))

        override fun holdEnded(step: FrameStep) {
            val video = inspected.value.video ?: return
            val last = video.steppedFrames.last
            if (step == FrameStep.NEXT && selected == last) {
                queue.markPresented(queue.request(last.time, end = video.end))
            }
        }
    }
}
