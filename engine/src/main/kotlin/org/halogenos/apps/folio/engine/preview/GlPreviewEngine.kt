// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.content.Context
import android.graphics.Bitmap
import android.view.Surface
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.inspection.InspectionQueue
import org.halogenos.apps.folio.core.inspection.InspectionRequest
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.engine.audio.LiveResultAudio
import org.halogenos.apps.folio.engine.preview.audio.AudioLane
import org.halogenos.apps.folio.engine.preview.audio.PcmSinks
import org.halogenos.apps.folio.engine.preview.thread.checkMainThread
import org.halogenos.apps.folio.engine.preview.timeline.PlanChange
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions
import org.halogenos.apps.folio.engine.preview.timeline.PositionKind
import org.halogenos.apps.folio.engine.preview.timeline.PreviewPlan
import org.halogenos.apps.folio.engine.preview.video.InspectionScale
import org.halogenos.apps.folio.engine.preview.video.LaneGlSetup
import org.halogenos.apps.folio.engine.preview.video.PreviewSource
import org.halogenos.apps.folio.engine.preview.video.VideoLane
import org.halogenos.apps.folio.engine.preview.video.previewSize
import org.halogenos.apps.folio.engine.preview.view.PlanView
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.inspection.FrameMoves
import org.halogenos.apps.folio.inspection.FrameStepper
import org.halogenos.apps.folio.inspection.FrameSteps
import org.halogenos.apps.folio.inspection.MonotonicHoldClock
import org.halogenos.apps.folio.inspection.frameOf
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal class GlPreviewEngine(
    context: Context,
    source: PreviewSource,
    initial: SourceTime,
    positions: PlanPositions<*>,
    plan: RenderPlan<*>,
    codecs: CodecBudget,
    private val gl: LaneGlSetup,
    private val failures: GlFailureReport,
    audio: LiveResultAudio,
    sinks: PcmSinks,
) : PreviewEngine, InspectionZoom {
    override val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val retiring = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    override var plan: RenderPlan<*> = plan
        private set
    private val preview = MutableStateFlow<PreviewPlan<*>>(PreviewPlan.of(positions, plan, gl.renderings))
    private var inspectionScale = InspectionScale.FITTED
    private val frames: FrameIndex get() = preview.value.positions.frames
    private val lanes = PlanLanes(retiring) { VideoLane(context, source, preview::value, codecs, gl) }
    private val lane: VideoLane get() = lanes.current
    private val audioLane = AudioLane(context, audio, sinks) { pause() }
    private val queue = InspectionQueue(
        scope,
        first = frames.frameOf(initial).time,
        presentation = Presentation.KEYFRAME_FIRST,
        end = initial.takeIf { frames.atOrAfter(it) == null },
        present = { paused.present(it) },
    )
    private val stepper = FrameStepper(scope, queue, Moves(), MonotonicHoldClock)
    private val plays = PlanPlays(queue, audioLane)
    private val phase = MutableStateFlow<TransportHealth>(TransportHealth.Opening)
    private val motion = MutableStateFlow(Motion.PAUSED)
    private val attachment = MutableStateFlow<Attachment>(Attachment.Detached)
    private val released = MutableStateFlow(false)
    private val capabilityState = MutableStateFlow(TransportCapabilities(false, audioGraph = true, rates = true))
    private var session: PreviewSession? = null
    private var foreground = true
    private var narrowing: Job? = null

    private val presenting: PreviewSession? get() = session?.takeIf { foreground }

    private val paused: PausedFrames = PausedFrames(
        queue,
        preview = preview::value,
        presenting = { presenting },
        playing = { motion.value == Motion.PLAYING },
        failed = ::fail,
    )

    private val health = combine(phase, paused.frameFailed) { phase, failed ->
        if (phase == TransportHealth.Ready && failed) TransportHealth.FrameFailed else phase
    }

    private val moves = combine(motion, stepper.holding) { motion, holding -> (motion == Motion.PLAYING) to holding }

    override val state: StateFlow<EngineState> = combine(health, moves, queue.state, attachment, audioLane.health) {
            health, (playing, holding), progress, shownOn, audio ->
        EngineState(health, playing, progress, shownOn is Attachment.Attached, holding, audio)
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        EngineState(phase.value, false, queue.state.value, false, null, audioLane.health.value),
    )

    override val capabilities: StateFlow<TransportCapabilities> = capabilityState.asStateFlow()

    override val steps: FrameSteps get() = stepper

    override val positions: PlanPositions<*> get() = preview.value.positions

    fun start() = openLane()

    override fun readClock(): SourceTime = if (plays.running) plays.position else queue.requested.target

    override fun play() {
        checkMainThread()
        stepper.stop()
        val showing = presenting ?: return
        if (plays.running) return
        val request = queue.requested
        val view = showing.attached.view
        val played = PlayedView(
            view.displayFrame,
            awaitShown = { paused.awaitShown(it, request, showing) },
            awaitDisplayFrame = view::awaitDisplayFrame,
        )
        val started = plays.start(
            showing.scope,
            showing.lane,
            preview.value,
            request.target,
            played,
            ended = ::pausePlayer,
            failed = { failure, replaced ->
                if (failure is TransportFailure.Gl) return@start fail(failure)
                warn("Playing the preview failed, it pauses on the frame it reached", failure.cause)
                showing.lane.closeDecoder()
                if (!replaced) pausePlayer()
            },
        )
        if (!started) return
        paused.stopFill()
        motion.value = Motion.PLAYING
    }

    override fun pause() {
        checkMainThread()
        stepper.stop()
        pausePlayer()
    }

    override fun scrub(time: SourceTime) = inspect(time, Presentation.KEYFRAME_FIRST)

    override fun inspect(time: SourceTime) = inspect(time, Presentation.EXACT)

    override fun retry() = when (state.value.health) {
        is TransportHealth.Failed -> reopen()
        TransportHealth.FrameFailed -> queue.submit(request(queue.requested.target))
        TransportHealth.Opening, TransportHealth.Ready -> Unit
    }

    override fun setPlan(plan: RenderPlan<*>) {
        checkMainThread()
        this.plan = plan
        val following = preview.value.following(plan)
        when (val change = preview.value.changeTo(following)) {
            is PlanChange.AudioOnly -> {
                preview.value = following
                change.graph?.let(audioLane::applyGraph)
            }
            is PlanChange.Presented -> presentChangedPlan(following, change)
        }
    }

    private fun presentChangedPlan(following: PreviewPlan<*>, change: PlanChange.Presented) {
        pause()
        preview.value = following
        queue.forgetPresented()
        when {
            change.geometry -> renewSession()
            change.timeline -> queue.submit(request(queue.requested.target))
            else -> queue.submit(request(queue.requested.target, queue.requested.presentation))
        }
    }

    override fun setInspectionScale(scale: InspectionScale) {
        checkMainThread()
        if (!capabilityState.value.pixelPasses || inspectionScale == scale) return
        interruptPlay()
        inspectionScale = scale
        renewSession()
    }

    override fun setMode(kind: PositionKind<*>, at: SourceTime) {
        checkMainThread()
        pause()
        preview.value = preview.value.withPositions(kind.over(preview.value.positions.kept))
        queue.forgetPresented()
        queue.submit(request(at, Presentation.KEYFRAME_FIRST))
    }

    override suspend fun settle(): SourceTime? {
        pause()
        presentTarget()
        val version = queue.requested.version
        val settled = combine(state, released, ::Pair).first { (current, gone) ->
            gone || current.progress.requested.version != version || !current.health.operable ||
                current.health == TransportHealth.FrameFailed || current.acknowledged != null
        }.first
        return settled.acknowledged?.takeIf { settled.progress.requested.version == version }
    }

    override suspend fun readPausedFrame(size: PixelSize, plan: RenderPlan<*>?): Bitmap? {
        val time = settle() ?: return null
        val through = plan?.let { preview.value.following(it) } ?: preview.value
        val reading = lane
        return try {
            reading.readPausedFrame(paused.sourceFrameAt(time), size, through)
        } catch (failure: GlFailure) {
            fail(TransportFailure.Gl(failure))
            null
        } catch (failure: DecodeFailure) {
            paused.failFrame(reading, queue.requested)
            null
        }
    }

    override fun readShownFrame(): Bitmap? = (attachment.value as? Attachment.Attached)?.view?.readShownFrame()

    override fun setForeground(foreground: Boolean) {
        checkMainThread()
        this.foreground = foreground
        if (foreground) return presentTarget()
        pause()
        paused.stopFill()
        val closing = lane
        closing.scope.launch { closing.closeDecoder() }
    }

    override fun trimMemory() {
        checkMainThread()
        paused.stopFill()
        val trimmed = lane
        trimmed.scope.launch { trimmed.trimMemory() }
    }

    override fun release() {
        checkMainThread()
        if (released.value) return
        released.value = true
        stepper.stop()
        plays.stop()
        motion.value = Motion.PAUSED
        endSession()
        scope.cancel()
        lanes.retire()
    }

    override suspend fun releaseAndJoin() {
        release()
        retiring.coroutineContext.job.children.forEach { it.join() }
        audioLane.join()
        retiring.cancel()
    }

    override fun createView(context: Context): PlanView = PlanView(context).also { created ->
        created.onChanged = { viewChanged(created) }
        created.onLost = { shown -> shown.releaseAfter(lost(created, shown.surface), retiring) }
    }

    private fun openLane() = lanes.open(
        opened = {
            capabilityState.value = capabilityState.value.copy(pixelPasses = lane.takesPixelPasses)
            phase.value = TransportHealth.Ready
            renewSession()
        },
        failed = ::fail,
    )

    private fun reopen() {
        pausePlayer(alignFrame = false)
        endSession()
        lanes.replace()
        phase.value = TransportHealth.Opening
        paused.clearFrameFailure()
        queue.forgetPresented()
        openLane()
    }

    private fun viewChanged(changed: PlanView) {
        if (released.value) return
        interruptPlay()
        attachment.value = changed.attachment
        renewSession()
    }

    private fun lost(lostView: PlanView, surface: Surface): Deferred<Unit> {
        if ((attachment.value as? Attachment.Attached)?.view == lostView && !released.value) {
            interruptPlay()
            attachment.value = Attachment.Detached
            endSession()
            queue.forgetPresented()
        }
        if (released.value) return lanes.retirement ?: CompletableDeferred(Unit)
        val detaching = lane
        return retiring.async(start = CoroutineStart.UNDISPATCHED) {
            try {
                detaching.detach(surface)
            } catch (failure: GlFailure) {
                if (detaching.scope.isActive) fail(TransportFailure.Gl(failure))
            }
        }
    }

    private fun interruptPlay() {
        if (motion.value != Motion.PLAYING) return
        pausePlayer()
        motion.value = Motion.RESUMING_ON_ATTACH
    }

    private fun endSession() {
        session?.end()
        session = null
    }

    private fun renewSession() {
        endSession()
        queue.forgetPresented()
        val attached = attachment.value as? Attachment.Attached ?: return
        if (phase.value != TransportHealth.Ready) return
        val renewed = PreviewSession(lane, attached).also { session = it }
        val geometry = preview.value.video.geometry
        val frameSize = previewSize(geometry.display, attached.size, inspectionScale)
        attached.view.frameSize = frameSize
        renewed.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                renewed.lane.attach(attached.surface, frameSize, geometry.frame)
            } catch (failure: GlFailure) {
                return@launch fail(TransportFailure.Gl(failure))
            }
            ensureActive()
            when (motion.value) {
                Motion.PLAYING -> Unit
                Motion.RESUMING_ON_ATTACH -> if (foreground) play() else queue.submit(queue.requested)
                Motion.PAUSED -> queue.submit(queue.requested)
            }
        }
    }

    private fun inspect(time: SourceTime, presentation: Presentation) {
        checkMainThread()
        stepper.stop()
        pausePlayer(alignFrame = false)
        queue.submit(request(time, presentation))
    }

    private fun presentTarget() {
        if (presenting != null && motion.value != Motion.PLAYING) queue.submit(queue.requested)
    }

    private fun pausePlayer(alignFrame: Boolean = true) {
        val reached = plays.stop()
        motion.value = Motion.PAUSED
        if (!alignFrame) return
        if (reached == null) {
            queue.presented?.takeIf { queue.isCurrent(it) }?.let(paused::fillRing)
        } else if (attachment.value is Attachment.Attached) {
            queue.submit(request(reached.time))
        }
    }

    private fun request(time: SourceTime, presentation: Presentation = Presentation.EXACT): InspectionRequest {
        paused.clearFrameFailure()
        return queue.request(frames.frameOf(time).time, presentation, time.takeIf { frames.atOrAfter(it) == null })
    }

    private fun fail(failure: TransportFailure) {
        val memory = (failure as? TransportFailure.Gl)?.cause is GlFailure.OutOfMemory
        if (!memory || phase.value != TransportHealth.Ready) return markFailed(failure)
        if (narrowing?.isActive == true) return
        pause()
        paused.stopFill()
        val narrowed = lane
        narrowing = narrowed.scope.launch {
            if (!narrowed.useRgba8()) return@launch markFailed(failure)
            this@GlPreviewEngine.warn("The preview ran out of GPU memory and goes on in RGBA8", failure.cause)
            queue.submit(request(queue.requested.target))
        }
    }

    private fun markFailed(failure: TransportFailure) {
        warn("The preview failed", failure.cause)
        phase.value = TransportHealth.Failed(failure)
        if (failure is TransportFailure.Gl) retiring.launch { failures.record(failure.cause) }
        pause()
        paused.stopFill()
        endSession()
    }

    private inner class Moves : FrameMoves {
        override val frames: FrameIndex?
            get() = this@GlPreviewEngine.frames.takeIf { presenting != null }

        override val selected: Frame?
            get() = queue.presented?.let { this@GlPreviewEngine.frames.frameOf(it.time) }

        override fun pausePlayer() = this@GlPreviewEngine.pausePlayer()

        override suspend fun show(time: SourceTime): Boolean = queue.await(request(time))

        override fun holdEnded(step: FrameStep) = this@GlPreviewEngine.pausePlayer()
    }
}
