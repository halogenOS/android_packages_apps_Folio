// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime

internal class PlaybackPresentation<F>(
    scope: CoroutineScope,
    private val startClock: suspend () -> PlaybackClock,
    private val awaitShown: suspend (marker: MonotonicTime) -> FrameWait,
    private val awaitDisplayFrame: suspend () -> Unit,
    initialLead: MediaDuration,
    private val clock: MonotonicClock,
    private val onShown: (F) -> Unit,
) {
    private class Submitted<F>(val frame: F, val marker: MonotonicTime, val handedOver: CompletableDeferred<Unit>?)

    private val acknowledging = SupervisorJob(scope.coroutineContext.job)
    private val acknowledgements = CoroutineScope(scope.coroutineContext + acknowledging)
    private val lead = PresentationLead(initialLead)
    private var latest: Deferred<Unit>? = null
    @Volatile private var running: PlaybackClock? = null
    @Volatile private var accepting = true
    @Volatile private var failure: Throwable? = null

    val runningClock: PlaybackClock? get() = running

    val active: Boolean get() = accepting

    suspend fun submit(
        frame: F,
        result: ResultTime,
        handedOver: CompletableDeferred<Unit>?,
        valid: () -> Boolean,
        present: suspend (marker: MonotonicTime) -> Boolean,
    ): Boolean {
        var transferred = false
        try {
            failure?.let { throw it }
            if (!accepting || !valid()) return false
            if (running != null && !awaitClock(lead.deadline(result), valid)) return false
            val marker = clock.now()
            if (!present(marker)) {
                accepting = false
                return false
            }
            val submitted = Submitted(frame, marker, handedOver)
            transferred = true
            if (running == null) return acknowledgeFirst(submitted).also { if (!it) accepting = false }
            acknowledgeInOrder(submitted)
            return accepting
        } finally {
            if (!transferred) handedOver?.complete(Unit)
        }
    }

    suspend fun awaitResult(result: ResultTime, valid: () -> Boolean): Boolean = awaitClock(result, valid)

    suspend fun finish() {
        latest?.join()
        acknowledging.cancel()
        failure?.let { throw it }
    }

    suspend fun close() = withContext(NonCancellable) { acknowledging.cancelAndJoin() }

    private fun acknowledgeInOrder(submitted: Submitted<F>) {
        val previous = latest
        var handled = false
        val acknowledgement = acknowledgements.async(start = CoroutineStart.UNDISPATCHED) {
            val wait = awaitShown(submitted.marker)
            previous?.await()
            handled = accepting && when (wait) {
                FrameWait.SHOWN -> true.also { recordShown(submitted) }
                FrameWait.SUPERSEDED -> true
                FrameWait.SURFACE_CHANGED -> false
            }
            if (!handled) accepting = false
        }
        acknowledgement.invokeOnCompletion { error ->
            submitted.handedOver?.complete(Unit)
            if (!handled) {
                accepting = false
                if (error != null && error !is CancellationException) failure = error
                acknowledging.cancel()
            }
        }
        latest = acknowledgement
    }

    private suspend fun acknowledgeFirst(submitted: Submitted<F>): Boolean = try {
        (awaitShown(submitted.marker) == FrameWait.SHOWN).also { if (it) recordShown(submitted) }
    } finally {
        submitted.handedOver?.complete(Unit)
    }

    private suspend fun recordShown(submitted: Submitted<F>) {
        val shown = clock.now()
        if (running == null) running = startClock()
        lead.record(shown.since(submitted.marker))
        onShown(submitted.frame)
    }

    private suspend fun awaitClock(time: ResultTime, valid: () -> Boolean): Boolean {
        val clock = running ?: startClock().also { running = it }
        while (accepting && valid()) {
            if (time <= clock.read()) return true
            awaitDisplayFrame()
        }
        return false
    }
}
