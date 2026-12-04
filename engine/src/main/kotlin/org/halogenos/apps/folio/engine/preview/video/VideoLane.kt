// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import android.content.Context
import android.graphics.Bitmap
import android.view.Surface
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.engine.preview.playback.FrameWait
import org.halogenos.apps.folio.engine.preview.timeline.PreviewPlan
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.precisionFor
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal enum class Showing {
    SHOWN,
    STOPPED,
    FAILED,
}

private sealed interface LaneResources {
    data object Unopened : LaneResources

    data object Opening : LaneResources

    class Open(val lane: LaneThread) : LaneResources

    data object Closed : LaneResources
}

internal class VideoLane(
    context: Context,
    private val source: PreviewSource,
    private val preview: () -> PreviewPlan<*>,
    codecs: CodecBudget,
    private val gl: LaneGlSetup,
) {
    private val index = source.frames
    private val upright = source.video.uprightSize
    private val sessions = LaneSessions(context, source.uri, codecs)
    private val selector = PreviewInputSelector(source.video, source.decoder, gl.probes)
    private val adapt = source.video.uprightInput()
    private val decoding = Mutex()
    private val windowChanges = Mutex()
    private val opened = CompletableDeferred<Unit>()
    private val resources = MutableStateFlow<LaneResources>(LaneResources.Unopened)
    private val windowFrame = MutableStateFlow<PixelSize?>(null)
    private val open: LaneThread? get() = (resources.value as? LaneResources.Open)?.lane

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val takesPixelPasses: Boolean = source.video.takesPixelPasses

    val display: PixelSize get() = upright

    suspend fun open() = withContext(NonCancellable) {
        try {
            if (!resources.compareAndSet(LaneResources.Unopened, LaneResources.Opening)) return@withContext
            val graph = preview().video
            val choice = selector.choose(graph)
            val precision = source.video.precisionFor(graph)
            val thread = gl.startThread()
            val laneGl = try {
                thread.withGl { LaneGl.create(gl.resources(this), upright, upright, choice, precision) }
            } catch (failure: Throwable) {
                thread.releaseAndJoin()
                throw failure
            }
            val lane = LaneThread(thread, laneGl)
            val published = resources.compareAndSet(LaneResources.Opening, LaneResources.Open(lane))
            if (!published) return@withContext close(lane)
            decoding.withLock { sessions.replace(sessions.open(lane, CodecPriority.PREVIEW)) }
        } finally {
            opened.complete(Unit)
        }
    }

    suspend fun attach(surface: Surface, frame: PixelSize, output: PixelSize) = windowChanges.withLock {
        opened.await()
        if (!scope.isActive) return@withLock
        windowFrame.value = frame
        decoding.withLock { open?.onGl { openWindow(surface, output) } }
    }

    suspend fun detach(surface: Surface) = windowChanges.withLock {
        if (scope.isActive) open?.onGl { closeWindow(surface) }
    }

    suspend fun show(
        frame: Frame,
        keyframeFirst: Boolean,
        valid: () -> Boolean,
        awaitShown: suspend (MonotonicTime) -> FrameWait,
    ): Showing {
        var marker = presentFromRing(frame, valid)
        if (marker == null) {
            var showKeyframe = keyframeFirst
            while (marker == null) {
                when (val decoded = decode(frame, showKeyframe, valid)) {
                    LaneDecode.Decoded.Ready -> marker = presentFromRing(frame, valid) ?: return Showing.STOPPED
                    LaneDecode.Decoded.Stopped -> return Showing.STOPPED
                    LaneDecode.Decoded.Missing -> return Showing.FAILED
                    is LaneDecode.Decoded.Keyframe -> {
                        val wait = decoded.marker?.let { awaitShown(it) }
                        if (wait != null && wait != FrameWait.SHOWN) return Showing.STOPPED
                        showKeyframe = false
                    }
                }
            }
        }
        return if (awaitShown(marker) == FrameWait.SHOWN) Showing.SHOWN else Showing.STOPPED
    }

    suspend fun fill(frame: Frame, valid: () -> Boolean) = decoding.withLock {
        prepareInput()
        val lane = open ?: return@withLock
        val missing = lane.onGl { ring.missing(frame.index, capacity) }
        if (missing.isEmpty()) return@withLock
        decodeRange(lane, index[missing.first()], index[missing.last()], frame, keyframeFirst = false, valid)
    }

    suspend fun play(kept: KeptFrames, from: Int, displayFrame: MediaDuration, callbacks: PlayCallbacks): Boolean {
        val lane = open ?: return false
        val playing = PlayCallbacks(
            callbacks.startClock,
            callbacks.awaitShown,
            callbacks.awaitDisplayFrame,
            valid = { callbacks.valid() && scope.isActive },
            callbacks.onShown,
        )
        return withContext(Dispatchers.IO) {
            decoding.withLock { prepareInput() }
            val preroll = JoinPreroll(
                scope = this,
                lane = lane,
                sessions = sessions,
                kept = kept,
                valid = playing.valid,
                available = source.decoder.instances > 1,
            )
            try {
                preroll.prepare(from, force = true)
                val spanEnd = kept.joinAfter(from)?.let { it - 1 } ?: (kept.count - 1)
                val buffered = (from + lane.onGl { capacity } - 1).coerceAtMost(spanEnd)
                fill(kept.sourceFrame(buffered), playing.valid)
                preroll.ready()
                decoding.withLock {
                    LanePlayback(lane, sessions, kept, playing, presentAheadOf(displayFrame), preroll, ::passes, from)
                        .run()
                }
            } finally {
                preroll.close()
            }
        }
    }

    suspend fun readPausedFrame(frame: Frame, size: PixelSize, through: PreviewPlan<*> = preview()): Bitmap? =
        decoding.withLock {
            prepareInput()
            val lane = open?.takeIf { scope.isActive } ?: return@withLock null
            if (!lane.onGl { frame.index in ring }) {
                val decoded = decodeRange(lane, frame, frame, frame, keyframeFirst = false) { scope.isActive }
                if (decoded != LaneDecode.Decoded.Ready) return@withLock null
            }
            val shown = shownAt(frame)
            val drawn = passes(frame.time, shown.time, through)
            lane.onGl { ring[frame.index]?.let { read(it, size, shown, drawn) } }
        }

    suspend fun trimMemory() = decoding.withLock {
        val lane = open?.takeIf { scope.isActive } ?: return@withLock
        lane.onGl { trim() }
    }

    suspend fun useRgba8(): Boolean = decoding.withLock { open?.takeIf { scope.isActive }?.onGl { useRgba8() } == true }

    suspend fun closeDecoder() = decoding.withLock {
        val lane = open ?: return@withLock
        sessions.replace(null)?.close(lane)
    }

    fun cancelWork() = scope.cancel()

    suspend fun release() = withContext(NonCancellable) {
        cancelWork()
        when (val released = resources.getAndUpdate { LaneResources.Closed }) {
            LaneResources.Unopened, LaneResources.Closed -> Unit
            LaneResources.Opening -> opened.await()
            is LaneResources.Open -> windowChanges.withLock { decoding.withLock { close(released.lane) } }
        }
    }

    private suspend fun close(lane: LaneThread) {
        try {
            sessions.replace(null)?.close(lane)
            lane.thread.withGl { lane.gl.close() }
        } finally {
            lane.thread.releaseAndJoin()
        }
    }

    private suspend fun decode(frame: Frame, keyframeFirst: Boolean, valid: () -> Boolean): LaneDecode.Decoded =
        decoding.withLock {
            prepareInput()
            val lane = open ?: return@withLock LaneDecode.Decoded.Stopped
            if (lane.onGl { frame.index in ring }) return@withLock LaneDecode.Decoded.Ready
            decodeRange(lane, frame, frame, frame, keyframeFirst, valid)
        }

    private suspend fun presentFromRing(frame: Frame, valid: () -> Boolean): MonotonicTime? = decoding.withLock {
        prepareInput()
        val lane = open?.takeIf { scope.isActive } ?: return@withLock null
        val marker = SystemMonotonicClock.now()
        val shown = shownAt(frame)
        val drawn = passes(frame.time, shown.time)
        marker.takeIf { lane.onGl { valid() && ring[frame.index]?.let { present(it, shown, marker, drawn) } == true } }
    }

    private suspend fun prepareInput() {
        val lane = open ?: return
        val graph = preview().video
        val choice = selector.choose(graph)
        val frameSize = windowFrame.value?.takeIf { graph.pixelIdentity } ?: upright
        val precision = source.video.precisionFor(graph)
        val changed = lane.onGl {
            convertInto(frameSize)
            usePrecision(precision)
            (choice != inputChoice).also { if (it) inputChoice = choice }
        }
        if (!changed) return
        sessions.replace(null)?.close(lane)
        lane.onGl { ring.clear() }
    }

    private suspend fun decodeRange(
        lane: LaneThread,
        from: Frame,
        to: Frame,
        target: Frame,
        keyframeFirst: Boolean,
        valid: () -> Boolean,
    ): LaneDecode.Decoded = withContext(Dispatchers.IO) {
        val decode = LaneDecode(lane, sessions, index, ::shownAt, ::passes)
        val running = { valid() && scope.isActive }
        try {
            decode.run(from, to, target, keyframeFirst, running)
        } catch (unreadable: DecodeFailure.WithoutImage) {
            warn("Decoding on through the external sampler", unreadable)
            selector.stopReadingPlanes()
            prepareInput()
            decode.run(from, to, target, keyframeFirst, running)
        }
    }

    private fun passes(source: SourceTime, result: ResultTime, plan: PreviewPlan<*> = preview()): PreviewPasses =
        { input, output -> plan.graphPasses(input, output, source, result, adapt) }

    private fun shownAt(frame: Frame): ShownFrame {
        val kept = preview().positions.kept
        val timeline = kept.timeline
        val last = kept.resultTime(kept.count - 1)
        val frameTime = timeline.resultAt(frame.time)?.let { FrameTime.Result(it, last) } ?: FrameTime.Source
        return ShownFrame(timeline.nearestResultAt(frame.time), frameTime)
    }

    private companion object {
        const val SUBMISSION_LEAD_BEFORE_LATCH_IN_HALF_DISPLAY_FRAMES = 7L
        val SWAP_TIME = MediaDuration(4_000)

        fun presentAheadOf(displayFrame: MediaDuration): MediaDuration =
            displayFrame * SUBMISSION_LEAD_BEFORE_LATCH_IN_HALF_DISPLAY_FRAMES / 2 - SWAP_TIME
    }
}
