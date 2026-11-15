// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import kotlinx.serialization.Serializable

@Serializable
enum class InputTransport {
    PLANE,
    OES,
}

@Serializable
enum class OutputTransport {
    PLANE,
    ENCODER_SURFACE,
}

@Serializable
data class GlTransports(val input: InputTransport, val output: OutputTransport, val format: WorkingFormat)

data class AcceptedTransports(val oesInput: Boolean, val encoderSurface: Boolean) {
    companion object {
        val NONE = AcceptedTransports(oesInput = false, encoderSurface = false)
    }
}

data class FailedAttempt(val transports: GlTransports, val failure: GlFailure)

class TransportChain(accepted: AcceptedTransports, preferred: WorkingFormat, requireOesInput: Boolean = false) {
    val attempts: List<GlTransports> = run {
        val fallbackInput = if (requireOesInput) InputTransport.OES else InputTransport.PLANE
        val fastInput = if (accepted.oesInput || requireOesInput) InputTransport.OES else InputTransport.PLANE
        val fastOutput = if (accepted.encoderSurface) OutputTransport.ENCODER_SURFACE else OutputTransport.PLANE
        listOf(
            GlTransports(fastInput, fastOutput, preferred),
            GlTransports(fallbackInput, OutputTransport.PLANE, preferred),
            GlTransports(fallbackInput, OutputTransport.PLANE, WorkingFormat.RGBA8),
        ).distinct()
    }

    private val failed = mutableListOf<FailedAttempt>()
    private var next = 0
    private var rerun = false

    val failures: List<FailedAttempt> get() = failed.toList()

    suspend fun <T> renderWithFirstUsable(
        restart: () -> Unit,
        attemptFailed: (FailedAttempt) -> Unit,
        exhausted: suspend (GlFailure.Exhausted) -> Unit,
        render: suspend (GlTransports) -> T,
    ): T {
        while (next < attempts.size) {
            if (rerun) restart()
            rerun = false
            val transports = attempts[next]
            try {
                return render(transports)
            } catch (failure: GlFailure) {
                failed += FailedAttempt(transports, failure).also(attemptFailed)
                next++
                rerun = true
            }
        }
        val failure = GlFailure.Exhausted(failed.map(FailedAttempt::failure))
        exhausted(failure)
        throw failure
    }
}
