// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.engine.preview.playback.FrameWait
import org.halogenos.apps.folio.engine.preview.playback.PlaybackClock
import org.halogenos.apps.folio.engine.preview.playback.PlaybackPresentation
import org.halogenos.apps.folio.gpu.gl.Framebuffer
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.media.decode.DecodedFrame

internal class PlayCallbacks(
    val startClock: suspend () -> PlaybackClock,
    val awaitShown: suspend (marker: MonotonicTime) -> FrameWait,
    val awaitDisplayFrame: suspend () -> Unit,
    val valid: () -> Boolean,
    val onShown: (Frame) -> Unit,
)

internal class LanePlayback(
    private val lane: LaneThread,
    private val sessions: LaneSessions,
    private val kept: KeptFrames,
    private val callbacks: PlayCallbacks,
    private val presentAhead: MediaDuration,
    private val preroll: JoinPreroll,
    private val passes: (SourceTime, ResultTime) -> PreviewPasses,
    private var next: Int,
) {
    private class PlayFrame(
        val kept: Int,
        val image: Framebuffer,
        val handedOver: CompletableDeferred<Unit>? = null,
        val ringOwned: Boolean = false,
    )

    private val index = kept.source
    private val valid = callbacks.valid
    private val lastFrame = kept.resultTime(kept.count - 1)
    private var pending: ArrayDeque<Framebuffer>? = null
    private var joinedHandoff = false

    suspend fun run(): Boolean = coroutineScope {
        val presentation = PlaybackPresentation<Frame>(
            scope = this,
            startClock = callbacks.startClock,
            awaitShown = callbacks.awaitShown,
            awaitDisplayFrame = callbacks.awaitDisplayFrame,
            initialLead = presentAhead,
            clock = SystemMonotonicClock,
            onShown = callbacks.onShown,
        )
        val decoded = Channel<PlayFrame>(capacity = FRAMES_CONVERTING + FRAMES_WAITING_FOR_SCREEN)
        try {
            val buffered = lane.onGl {
                (next until kept.count).asSequence()
                    .map { keptFrame -> ring[kept.sourceFrame(keptFrame).index]?.let { keptFrame to it } }
                    .takeWhile { it != null }
                    .filterNotNull()
                    .map { (keptFrame, image) -> PlayFrame(keptFrame, image, ringOwned = true) }
                    .toList()
            }
            next += buffered.size
            var completed = false
            val initial = towards(next)
            if (pending != null) {
                preroll.prepare(next, force = true)
                preroll.ready()
            }
            val producer = launch {
                try {
                    completed = produce(decoded, initial, presentation)
                } finally {
                    decoded.close()
                }
            }
            try {
                if (buffered.all { valid() && presentWhenDue(it, presentation) } && valid()) {
                    for (frame in decoded) if (!presentWhenDue(frame, presentation)) break
                }
            } finally {
                producer.cancelAndJoin()
            }
            presentation.finish()
            val playing = presentation.active && valid()
            if (completed && playing) presentation.awaitResult(kept.timeline.end, valid)
            playing
        } finally {
            withContext(NonCancellable) {
                presentation.close()
                pending?.let { images -> lane.onGl { images.forEach { discard(it) } } }
                pending = null
                while (true) {
                    val frame = decoded.tryReceive().getOrNull() ?: break
                    lane.onGl { discard(frame.image) }
                }
            }
        }
    }

    private suspend fun produce(
        decoded: Channel<PlayFrame>,
        initial: LaneSession?,
        presentation: PlaybackPresentation<Frame>,
    ): Boolean {
        var current = initial ?: return true
        while (true) {
            val joined = pending?.removeFirstOrNull()
            if (joined != null) {
                val handedOver = if (joinedHandoff) CompletableDeferred<Unit>() else null
                joinedHandoff = false
                if (pending?.isEmpty() == true) pending = null
                send(decoded, PlayFrame(next, joined, handedOver))
                next++
                handedOver?.await()
                if (handedOver != null) preroll.prepare(next, force = true)
                if (pending == null) current = towards(next) ?: return true
                continue
            }
            val frame = current.decoder.next(valid) ?: return valid()
            val sourceFrame = index.frameStartingAt(frame.time)
            if (!valid()) {
                current.decoder.drop(frame)
                return false
            }
            if (sourceFrame != null && sourceFrame.index > kept.sourceFrame(next).index) {
                next = kept.firstFrom(sourceFrame.time) ?: kept.count
                if (next == kept.count || kept.sourceFrame(next) != sourceFrame) {
                    current.decoder.drop(frame)
                    current = towards(next) ?: return true
                    continue
                }
            }
            when {
                sourceFrame != kept.sourceFrame(next) -> current.decoder.drop(frame)
                late(next, presentation) -> {
                    current.decoder.drop(frame)
                    next++
                    current = towards(next) ?: return true
                }
                else -> {
                    send(decoded, PlayFrame(next, keep(current, frame)))
                    next++
                    current = towards(next) ?: return true
                }
            }
        }
    }

    private fun late(frame: Int, presentation: PlaybackPresentation<Frame>): Boolean {
        val now = presentation.runningClock?.read() ?: return false
        val besideJoin = kept.joinAfter(frame) == frame + 1 || frame > 0 && kept.joinAfter(frame - 1) == frame
        return frame + 1 < kept.count && !besideJoin && now >= kept.resultTime(frame + 1)
    }

    private suspend fun keep(current: LaneSession, decoded: DecodedFrame): Framebuffer =
        current.convert(lane, decoded) { it }

    private suspend fun send(decoded: Channel<PlayFrame>, frame: PlayFrame) {
        try {
            decoded.send(frame)
        } catch (failure: Throwable) {
            withContext(NonCancellable) { lane.onGl { discard(frame.image) } }
            throw failure
        }
    }

    private suspend fun towards(keptFrame: Int): LaneSession? {
        if (keptFrame >= kept.count) return null
        val joined = preroll.take(keptFrame)
        pending = joined?.let { ArrayDeque(it.images) }
        joinedHandoff = joined != null
        val session = joined?.session ?: sessions.at(lane, index, kept.sourceFrame(keptFrame)).session
        if (joined == null) preroll.prepare(keptFrame)
        return session
    }

    private suspend fun presentWhenDue(frame: PlayFrame, presentation: PlaybackPresentation<Frame>): Boolean {
        var transferred = false
        try {
            val time = kept.resultTime(frame.kept)
            val sourceFrame = kept.sourceFrame(frame.kept)
            if (late(frame.kept, presentation)) {
                if (!frame.ringOwned) lane.onGl { discard(frame.image) }
                return valid()
            }
            lane.onGl {
                if (ring[sourceFrame.index] !== frame.image) {
                    ring.put(sourceFrame.index, frame.image, sourceFrame.index, capacity)
                }
            }
            transferred = true
            val shown = ShownFrame(time, FrameTime.Result(time, lastFrame))
            val drawn = passes(sourceFrame.time, time)
            return presentation.submit(sourceFrame, time, frame.handedOver, valid) { marker ->
                lane.onGl { valid() && present(frame.image, shown, marker, drawn) }
            }
        } finally {
            if (!transferred) frame.handedOver?.complete(Unit)
        }
    }

    private companion object {
        const val FRAMES_CONVERTING = 1
        const val FRAMES_WAITING_FOR_SCREEN = 1
    }
}
