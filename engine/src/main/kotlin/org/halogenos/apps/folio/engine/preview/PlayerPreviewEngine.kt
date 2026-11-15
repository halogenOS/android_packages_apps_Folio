// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.frameRateCap
import org.halogenos.apps.folio.engine.preview.audio.AudioFocusGate
import org.halogenos.apps.folio.engine.preview.timeline.PlanPositions
import org.halogenos.apps.folio.engine.preview.timeline.PlayStep
import org.halogenos.apps.folio.engine.preview.timeline.PositionKind
import org.halogenos.apps.folio.engine.preview.video.previewSize
import org.halogenos.apps.folio.inspection.FrameInspection
import org.halogenos.apps.folio.inspection.FrameOutputs
import org.halogenos.apps.folio.inspection.FrameSteps
import org.halogenos.apps.folio.inspection.Handover
import org.halogenos.apps.folio.inspection.SteppedFrames
import org.halogenos.apps.folio.inspection.frameOf
import org.halogenos.apps.folio.logging.warn

internal class PlayerPreviewEngine(
    context: Context,
    source: Uri,
    initial: SourceTime,
    firstPositions: PlanPositions<*>,
    firstPlan: RenderPlan<*>,
) : PreviewEngine {
    override val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    override var positions: PlanPositions<*> = firstPositions
        private set
    override var plan: RenderPlan<*> = firstPlan
        private set
    private val player = PlaybackPlayer(context, source)
    private val focus = AudioFocusGate(context, pause = ::pause, duck = player::duck)
    private val inspection = FrameInspection(context, source, SteppedFrames.Given { positions.frames })
    private val released = MutableStateFlow(false)
    private var starting: Job? = null
    private var outputs: FrameOutputs? = null

    override val state: StateFlow<PlaybackState> = combine(player.phase, inspection.state, ::PlaybackState)
        .stateIn(scope, SharingStarted.Eagerly, PlaybackState(player.phase.value, inspection.state.value))

    override val capabilities: StateFlow<TransportCapabilities> =
        MutableStateFlow(TransportCapabilities(pixelPasses = false, audioGraph = false, rates = false))

    init {
        inspection.connect(player)
        inspection.seek(initial, Presentation.KEYFRAME_FIRST)
        scope.launch {
            player.phase.map { it.opened }.distinctUntilChanged().filter { it }.collect { reshow() }
        }
        scope.launch {
            player.phase.collectLatest { if (it == PlayerPhase.PLAYING) followKeptSpans() else focus.release() }
        }
        scope.launch {
            inspection.state.map { it.size }.distinctUntilChanged().collect { outputs?.videoSize = it }
        }
    }

    override fun readClock(): SourceTime =
        if (player.phase.value == PlayerPhase.PLAYING) player.position else inspection.target

    override fun play() {
        if (player.phase.value != PlayerPhase.PAUSED || starting?.isActive == true || !focus.acquire()) return
        val kept = positions.kept
        val from = kept.sourceTime(kept.playStart(positions.frames.frameOf(inspection.target).time))
        starting = scope.launch {
            when (inspection.handBack()) {
                Handover.PLAYER_SHOWN -> player.start(from)
                Handover.OUTPUT_LOST -> {
                    focus.release()
                    reshow()
                }
                Handover.PLAYER_UNRESPONSIVE -> {
                    this@PlayerPreviewEngine.warn("The preview player did not take over the shown frame")
                    player.fail()
                }
            }
        }
    }

    override fun pause() {
        val interrupted = starting?.takeIf { it.isActive }
        interrupted?.cancel()
        inspection.pause()
        if (interrupted != null) reshow()
    }

    override fun scrub(time: SourceTime) = inspect(time, Presentation.KEYFRAME_FIRST)

    override fun inspect(time: SourceTime) = inspect(time, Presentation.EXACT)

    override val steps: FrameSteps get() = inspection

    override fun retry() = when (state.value.health) {
        is TransportHealth.Failed -> {
            inspection.connect(null)
            player.retry()
            inspection.connect(player)
        }
        TransportHealth.FrameFailed -> reshow()
        TransportHealth.Opening, TransportHealth.Ready -> Unit
    }

    override fun setPlan(plan: RenderPlan<*>) {
        this.plan = plan
        val following = positions.following(plan.timeline, plan.target.frameRateCap)
        if (following === positions) return
        pause()
        positions = following
        reshow()
    }

    override fun setMode(kind: PositionKind<*>, at: SourceTime) {
        pause()
        positions = kind.over(positions.kept)
        inspection.seek(at, Presentation.KEYFRAME_FIRST)
    }

    override suspend fun settle(): SourceTime? {
        pause()
        val version = inspection.requested.version
        val (settled, gone) = combine(state, released, ::Pair).first { (current, ended) ->
            ended || current.settledOn(version)
        }
        return settled.acknowledged?.takeIf { !gone && settled.inspected.requested.version == version }
    }

    override suspend fun readPausedFrame(size: PixelSize, plan: RenderPlan<*>?): Bitmap? {
        if (!(plan ?: this.plan).video.pixelIdentity) return null
        settle() ?: return null
        return outputs?.readShownFrame(size)
    }

    override fun readShownFrame(): Bitmap? {
        val shown = outputs?.takeIf { it.width > 0 && it.height > 0 } ?: return null
        val video = inspection.state.value.size ?: return null
        return shown.readShownFrame(previewSize(video, PixelSize(shown.width, shown.height)))
    }

    override fun setForeground(foreground: Boolean) {
        if (!foreground) pause()
    }

    override fun trimMemory() = Unit

    override suspend fun releaseAndJoin() = release()

    override fun release() {
        if (released.value) return
        released.value = true
        starting?.cancel()
        inspection.close()
        player.release()
        focus.release()
        outputs = null
        scope.cancel()
    }

    override fun createView(context: Context): FrameOutputs = inspection.createOutputs(context).also { created ->
        created.videoSize = inspection.state.value.size
        outputs = created
    }

    private fun inspect(time: SourceTime, presentation: Presentation) {
        pause()
        inspection.seek(time, presentation)
    }

    private fun reshow() = inspection.seek(inspection.target, Presentation.EXACT)

    private suspend fun followKeptSpans() {
        val kept = positions.kept
        val last = kept.sourceTime(kept.count - 1)
        while (true) {
            val at = player.position
            if (at >= last) return endOnFrame(last)
            when (val step = PlayStep.of(kept.timeline.plan, at)) {
                is PlayStep.Until -> awaitDisplayFrame()
                is PlayStep.Jump -> if (!player.seekClosest(step.start)) return pause()
                PlayStep.End -> return endOnFrame(last)
            }
        }
    }

    private fun endOnFrame(last: SourceTime) {
        inspection.pause()
        inspection.seek(last, Presentation.EXACT)
    }
}
