// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.time.SystemMonotonicClock
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.decode.DecodedFrame

internal class LaneDecode(
    private val lane: LaneThread,
    private val sessions: LaneSessions,
    private val index: FrameIndex,
    private val shownAt: (Frame) -> ShownFrame,
    private val passes: (SourceTime, ResultTime) -> PreviewPasses,
) {
    sealed interface Decoded {
        data object Ready : Decoded

        class Keyframe(val marker: MonotonicTime?) : Decoded

        data object Stopped : Decoded

        data object Missing : Decoded
    }

    private class Wanted(val target: Frame, val capacity: Int, val frames: MutableSet<Int>)

    suspend fun run(from: Frame, to: Frame, target: Frame, keyframeFirst: Boolean, valid: () -> Boolean): Decoded {
        val positioned = sessions.at(lane, index, from)
        val current = positioned.session
        val wanted = lane.onGl { Wanted(target, capacity, ring.missing(target.index, capacity).toMutableSet()) }
        val keyframe = positioned.keyframe?.takeIf { positioned.restarted && keyframeFirst && it < target.time }
        while (true) {
            val decoded = current.decoder.next(valid) ?: return if (valid()) Decoded.Missing else Decoded.Stopped
            val frame = index.frameStartingAt(decoded.time)
            when {
                !valid() || frame == null || (frame.index !in wanted.frames && decoded.time != keyframe) -> {
                    current.decoder.drop(decoded)
                    if (!valid()) return Decoded.Stopped
                }
                decoded.time == keyframe -> return Decoded.Keyframe(showKeyframe(current, decoded, frame, wanted))
                else -> {
                    current.convert(lane, decoded) { ring.put(frame.index, it, target.index, wanted.capacity) }
                    wanted.frames -= frame.index
                }
            }
            if (decoded.time >= to.time) {
                return when {
                    !valid() -> Decoded.Stopped
                    frame == to && to.index !in wanted.frames -> Decoded.Ready
                    else -> Decoded.Missing
                }
            }
        }
    }

    private suspend fun showKeyframe(
        current: LaneSession,
        decoded: DecodedFrame,
        frame: Frame,
        wanted: Wanted,
    ): MonotonicTime? {
        val storing = frame.index in wanted.frames
        val marker = SystemMonotonicClock.now()
        val shown = shownAt(frame)
        val drawn = passes(frame.time, shown.time)
        val presented = current.convert(lane, decoded) { image ->
            if (storing) ring.put(frame.index, image, wanted.target.index, wanted.capacity)
            try {
                present(image, shown, marker, drawn)
            } finally {
                if (!storing) discard(image)
            }
        }
        wanted.frames -= frame.index
        return marker.takeIf { presented }
    }
}
