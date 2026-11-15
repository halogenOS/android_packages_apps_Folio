// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.view

import android.view.View
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.engine.preview.playback.AwaitedFrame
import org.halogenos.apps.folio.engine.preview.playback.PendingFrames

internal class AwaitedFrames(private val view: View) {
    private val awaited = PendingFrames()

    fun offer(marker: MonotonicTime, current: () -> Boolean, awaitCommit: Boolean): AwaitedFrame =
        AwaitedFrame(marker, current, awaitCommit).also(awaited::offer)

    fun withdraw(frame: AwaitedFrame) = awaited.withdraw(frame)

    fun showIfLatched(stamp: Long?, onShown: () -> Unit) {
        stamp?.takeIf { it != UNSTAMPED }?.let { show(awaited.take(MonotonicTime(it)), onShown) }
    }

    fun showAfterUpdate(stamp: Long, onShown: () -> Unit) =
        show(awaited.take(stamp.takeIf { it != UNSTAMPED }?.let(::MonotonicTime)), onShown)

    private fun show(frame: AwaitedFrame?, onShown: () -> Unit) {
        frame ?: return
        if (!frame.awaitCommit) {
            frame.markShown()
            onShown()
            return
        }
        view.viewTreeObserver.registerFrameCommitCallback {
            frame.markShown()
            onShown()
        }
        view.postInvalidateOnAnimation()
    }

    private companion object {
        const val UNSTAMPED = 0L
    }
}
