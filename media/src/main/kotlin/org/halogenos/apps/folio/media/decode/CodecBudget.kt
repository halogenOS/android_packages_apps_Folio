// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaCodec
import android.media.MediaFormat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

enum class CodecPriority(private val rank: Int, val exclusive: Boolean, val waits: Boolean) {
    EXPORT(rank = 3, exclusive = false, waits = true),
    PREVIEW(rank = 2, exclusive = false, waits = false),
    BACKGROUND(rank = 1, exclusive = true, waits = true),
    SPARE(rank = 0, exclusive = false, waits = false),
    ;

    infix fun outranks(other: CodecPriority): Boolean = rank > other.rank
}

class CodecLease internal constructor(
    val priority: CodecPriority,
    val decoder: DeviceDecoder,
    private val budget: CodecBudget,
) {
    private val revocation = CompletableDeferred<Unit>()

    internal fun revoke() {
        revocation.complete(Unit)
    }

    internal fun release() = budget.release(this)

    internal fun relet(priority: CodecPriority): CodecLease = budget.relet(this, priority)

    suspend fun <R> untilRevoked(block: suspend () -> R): R? = coroutineScope {
        val work = async { block() }
        select {
            work.onAwait { it }
            revocation.onAwait {
                work.cancel()
                null
            }
        }
    }
}

class StartedCodec internal constructor(val codec: MediaCodec, private var lease: CodecLease) : AutoCloseable {
    val decoder: DeviceDecoder get() = lease.decoder

    suspend fun <R> untilRevoked(block: suspend () -> R): R? = lease.untilRevoked(block)

    fun relet(priority: CodecPriority) {
        lease = lease.relet(priority)
    }

    override fun close() {
        try {
            codec.release()
        } finally {
            lease.release()
        }
    }
}

class CodecBudget {
    private val live = MutableStateFlow<List<CodecLease>>(emptyList())

    suspend fun lease(priority: CodecPriority, decoder: DeviceDecoder): CodecLease {
        while (true) {
            val current = live.value
            val excluded = priority.exclusive && current.any { it.priority == priority }
            val holders = current.filter { it.decoder == decoder }
            if (!excluded && holders.size < decoder.instances) {
                val lease = CodecLease(priority, decoder, this)
                if (live.compareAndSet(current, current + lease)) return lease
                continue
            }
            val yielding = if (excluded) emptyList() else holders.filter { priority outranks it.priority }
            if (yielding.isEmpty() && !priority.waits) throw DecodeFailure.Exhausted(decoder)
            yielding.forEach(CodecLease::revoke)
            live.first { it != current }
        }
    }

    suspend fun <R> whileLeased(priority: CodecPriority, decoder: DeviceDecoder, block: suspend () -> R): R? {
        val lease = lease(priority, decoder)
        try {
            return lease.untilRevoked(block)
        } finally {
            lease.release()
        }
    }

    suspend fun reclaim(priority: CodecPriority): Boolean {
        val yielding = live.value.filter { priority outranks it.priority }
        yielding.forEach(CodecLease::revoke)
        live.first { leases -> yielding.none(leases::contains) }
        return yielding.isNotEmpty()
    }

    suspend fun openDecoder(
        priority: CodecPriority,
        format: MediaFormat,
        candidate: DeviceDecoder? = null,
        configure: (MediaCodec) -> Unit,
    ): StartedCodec {
        val decoder = candidate ?: withContext(Dispatchers.IO) { DeviceFrameCodecs.decoderFor(format) }
            ?: throw DecodeFailure.Missing(format.getString(MediaFormat.KEY_MIME))
        var reclaimed = false
        while (true) {
            val holders = live.value
            try {
                return startLeased(priority, decoder, configure)
            } catch (scarce: DecodeFailure.Scarce) {
                when {
                    !reclaimed && reclaim(priority) -> reclaimed = true
                    priority.waits && holders.isNotEmpty() -> live.first { leases -> holders.any { it !in leases } }
                    else -> throw scarce
                }
            }
        }
    }

    internal fun release(lease: CodecLease) = live.update { it - lease }

    internal fun relet(lease: CodecLease, priority: CodecPriority): CodecLease {
        require(!priority.exclusive) { "An exclusive priority is leased, not relet" }
        val moved = CodecLease(priority, lease.decoder, this)
        live.update { leases ->
            check(lease in leases) { "Only a live lease is relet" }
            leases.map { if (it === lease) moved else it }
        }
        return moved
    }

    private suspend fun startLeased(
        priority: CodecPriority,
        decoder: DeviceDecoder,
        configure: (MediaCodec) -> Unit,
    ): StartedCodec {
        val lease = lease(priority, decoder)
        var started: MediaCodec? = null
        try {
            withContext(Dispatchers.IO + NonCancellable) { started = start(decoder, configure) }
            currentCoroutineContext().ensureActive()
            return StartedCodec(checkNotNull(started), lease)
        } catch (failure: Throwable) {
            try {
                started?.release()
            } finally {
                lease.release()
            }
            throw failure
        }
    }

    private fun start(decoder: DeviceDecoder, configure: (MediaCodec) -> Unit): MediaCodec {
        val codec = DeviceFrameCodecs.create(decoder)
        try {
            configure(codec)
            return codec
        } catch (failure: IllegalArgumentException) {
            codec.release()
            throw failure.asStartFailure()
        } catch (failure: IllegalStateException) {
            codec.release()
            throw failure.asStartFailure()
        }
    }
}
