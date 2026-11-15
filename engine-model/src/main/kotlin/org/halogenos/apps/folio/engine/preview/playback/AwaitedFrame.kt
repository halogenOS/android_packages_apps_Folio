// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import org.halogenos.apps.folio.core.time.MonotonicTime

internal enum class FrameWait {
    SHOWN,
    SUPERSEDED,
    SURFACE_CHANGED,
}

internal class AwaitedFrame(val marker: MonotonicTime, private val current: () -> Boolean, val awaitCommit: Boolean) {
    private val shown = CompletableDeferred<Unit>()
    private val skipped = CompletableDeferred<Unit>()

    val isCurrent: Boolean get() = current()

    fun markShown() {
        shown.complete(Unit)
    }

    fun markSuperseded() {
        skipped.complete(Unit)
    }

    suspend fun awaitShown(superseded: suspend () -> Unit, changed: suspend () -> Unit): FrameWait = coroutineScope {
        val replaced = async { superseded() }
        val moved = async { changed() }
        try {
            select {
                shown.onAwait { FrameWait.SHOWN }
                skipped.onAwait { FrameWait.SUPERSEDED }
                replaced.onAwait { FrameWait.SUPERSEDED }
                moved.onAwait { FrameWait.SURFACE_CHANGED }
            }
        } finally {
            replaced.cancel()
            moved.cancel()
        }
    }
}

internal class PendingFrames {
    private val frames = LinkedHashMap<MonotonicTime, AwaitedFrame>()

    val pending: Boolean get() = frames.isNotEmpty()

    fun offer(frame: AwaitedFrame) {
        frames[frame.marker] = frame
    }

    fun withdraw(frame: AwaitedFrame) {
        if (frames[frame.marker] === frame) frames.remove(frame.marker)
    }

    fun take(stamp: MonotonicTime?): AwaitedFrame? {
        val frame = (if (stamp == null) frames.values.lastOrNull { it.isCurrent } else frames[stamp])
            ?.takeIf { it.isCurrent } ?: return null
        val earlier = frames.values.takeWhile { it !== frame }
        earlier.forEach { it.markSuperseded() }
        (earlier + frame).forEach { frames.remove(it.marker) }
        return frame
    }
}
