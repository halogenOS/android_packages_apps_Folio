// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.net.Uri
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.inspection.Presentation

private const val SINGLE_CODEC = 1

class FrameDecoder(
    private val context: Context,
    private val source: Uri,
    maxCodecs: Int,
    private val codecs: FrameCodecs = DeviceFrameCodecs,
    private val freeCodec: suspend () -> Boolean = { false },
) {
    init {
        require(maxCodecs > 0) { "Frames need at least one codec, not $maxCodecs" }
    }

    private val operations = Mutex()
    private val sessions = mutableListOf<DecodeSession>()
    private var codecLimit = maxCodecs
    private var closed = false
    private var presented: DecodeTarget? = null

    suspend fun render(target: DecodeTarget, surface: Surface, timestampNs: Long, valid: () -> Boolean): Rendered =
        withContext(Dispatchers.IO) {
            operations.withLock {
                check(!closed) { "The frame decoder is closed" }
                if (!valid()) return@withLock Rendered.NOTHING
                val session = sessionFor(surface)
                catchUp(session, target, valid) ?: session.render(target, timestampNs, valid).also {
                    if (it == Rendered.TARGET) presented = target
                }
            }
        }

    suspend fun close() = withContext(Dispatchers.IO) {
        operations.withLock {
            closed = true
            releaseAll()
        }
    }

    private suspend fun catchUp(session: DecodeSession, target: DecodeTarget, valid: () -> Boolean): Rendered? {
        val previous = presented ?: return null
        val position = session.positionUs
        val elsewhere = position == null || position > previous.time.us
        val needed = sessions.size > SINGLE_CODEC && previous.time < target.time && target.keyframe != null &&
            previous.keyframe == target.keyframe && elsewhere
        if (!needed) return null
        val exact = previous.copy(presentation = Presentation.EXACT)
        val caughtUp = session.render(exact, timestampNs = 0, valid, showTarget = false)
        return Rendered.NOTHING.takeIf { caughtUp == Rendered.NOTHING }
    }

    private suspend fun sessionFor(surface: Surface): DecodeSession {
        val bound = sessions.firstOrNull { it.surface === surface }
        if (bound != null && !bound.awaitsFirstOutput) return bound
        bound?.let(::release)
        if (sessions.size < codecLimit) {
            openBeside(surface)?.let { return it }
            if (freeCodec()) openBeside(surface)?.let { return it }
        }
        codecLimit = SINGLE_CODEC
        releaseAll()
        return open(surface)
    }

    private suspend fun openBeside(surface: Surface): DecodeSession? =
        if (sessions.isEmpty()) {
            open(surface)
        } else {
            try {
                open(surface)
            } catch (_: DecodeFailure.CodecUnavailable) {
                null
            }
        }

    private suspend fun open(surface: Surface): DecodeSession =
        DecodeSession.open(context, source, surface, codecs).also { sessions += it }

    private fun release(session: DecodeSession) {
        sessions -= session
        session.close()
    }

    private fun releaseAll() {
        val session = sessions.removeLastOrNull() ?: return
        try {
            session.close()
        } finally {
            releaseAll()
        }
    }
}
