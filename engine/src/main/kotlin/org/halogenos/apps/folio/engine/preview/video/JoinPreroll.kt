// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.gpu.gl.Framebuffer
import org.halogenos.apps.folio.logging.info
import org.halogenos.apps.folio.media.decode.CodecPriority
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal class JoinPreroll(
    private val scope: CoroutineScope,
    private val lane: LaneThread,
    private val sessions: LaneSessions,
    private val kept: KeptFrames,
    private val valid: () -> Boolean,
    private var available: Boolean,
) {
    private class Ahead(
        val keptFrame: Int,
        val session: LaneSession,
        val frames: CompletableDeferred<List<Framebuffer>?>,
        val holding: Job,
    )

    class Joined(val session: LaneSession, val images: List<Framebuffer>)

    private val index = kept.source
    private var spare: LaneSession? = null
    private var ahead: Ahead? = null

    suspend fun take(keptFrame: Int): Joined? {
        val pending = ahead?.takeIf { it.keptFrame <= keptFrame } ?: return null
        val images = pending.frames.await()
        pending.holding.cancelAndJoin()
        ahead = null
        if (pending.keptFrame != keptFrame || images == null || pending.session.closed) {
            images?.let { discard(it) }
            pending.session.close(lane)
            return null
        }
        try {
            pending.session.decoder.relet(CodecPriority.PREVIEW)
        } catch (failure: Throwable) {
            discard(images)
            pending.session.close(lane)
            throw failure
        }
        spare = sessions.replace(pending.session)?.also { it.decoder.relet(CodecPriority.SPARE) }
        return Joined(pending.session, images)
    }

    suspend fun prepare(keptFrame: Int, force: Boolean = false) {
        if (!available || ahead != null) return
        val join = kept.joinAfter(keptFrame) ?: return
        val joinFrame = kept.sourceFrame(join)
        val keyframe = index.keyframeAtOrBefore(joinFrame.time)?.let(index::at) ?: index[0]
        val decodeFrames = (joinFrame.index - keyframe.index).coerceAtLeast(1)
        if (!force && keptFrame < join - decodeFrames) return
        val session = spare ?: openSpare() ?: return
        spare = null
        val frames = CompletableDeferred<List<Framebuffer>?>()
        val holding = scope.launch { hold(session, join, frames) }
        holding.invokeOnCompletion { frames.complete(null) }
        ahead = Ahead(join, session, frames, holding)
    }

    suspend fun ready() {
        ahead?.frames?.await()
    }

    suspend fun close() = withContext(NonCancellable) {
        val pending = ahead.also { ahead = null }
        try {
            pending?.let {
                it.holding.cancelAndJoin()
                it.frames.await()?.let { images -> discard(images) }
                it.session.close(lane)
            }
        } finally {
            spare?.also { spare = null }?.close(lane)
        }
    }

    private suspend fun openSpare(): LaneSession? = try {
        sessions.open(lane, CodecPriority.SPARE)
    } catch (unavailable: DecodeFailure.CodecUnavailable) {
        info("No spare decoder is free, so joins play without pre-roll", unavailable)
        available = false
        null
    }

    private suspend fun hold(session: LaneSession, keptFrame: Int, held: CompletableDeferred<List<Framebuffer>?>) {
        try {
            session.decoder.untilRevoked {
                val job = currentCoroutineContext().job
                held.complete(decode(session, keptFrame) { valid() && job.isActive })
                awaitCancellation()
            }
            info("The spare decoder was revoked, the join plays without pre-roll")
            session.close(lane)
        } finally {
            held.complete(null)
        }
    }

    private suspend fun decode(session: LaneSession, keptFrame: Int, going: () -> Boolean): List<Framebuffer>? {
        val images = mutableListOf<Framebuffer>()
        var complete = false
        try {
            if (!session.decoder.canSeek) return null
            val first = kept.sourceFrame(keptFrame)
            session.decoder.seek(index.keyframeAtOrBefore(first.time) ?: first.time)
            val end = minOf(kept.joinAfter(keptFrame) ?: kept.count, keptFrame + lane.onGl { capacity })
            for (frame in keptFrame until end) {
                val time = kept.sourceTime(frame)
                var decoded = session.decoder.next(going) ?: return null
                while (decoded.time < time) {
                    session.decoder.drop(decoded)
                    decoded = session.decoder.next(going) ?: return null
                }
                if (decoded.time != time) {
                    session.decoder.drop(decoded)
                    return null
                }
                images += session.convert(lane, decoded) { it }
            }
            complete = true
            return images
        } catch (failure: DecodeFailure) {
            return null
        } finally {
            if (!complete) discard(images)
        }
    }

    private suspend fun discard(images: List<Framebuffer>) = lane.onGl { images.forEach { discard(it) } }
}
