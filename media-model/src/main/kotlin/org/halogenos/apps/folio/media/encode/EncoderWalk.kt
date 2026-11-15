// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass

sealed class EncoderCandidateFailure(
    message: String,
    cause: Throwable?,
    val rerunsWork: Boolean,
    val unusable: Boolean,
) : Exception(message, cause) {
    class NotStarted(encoder: String, cause: Throwable, unusable: Boolean) :
        EncoderCandidateFailure("Encoder $encoder did not start", cause, rerunsWork = false, unusable)

    class FirstOutput(encoder: String, cause: Throwable, unusable: Boolean) :
        EncoderCandidateFailure("Encoder $encoder failed on its first output", cause, rerunsWork = true, unusable)

    class NoInputImage(encoder: String) :
        EncoderCandidateFailure(
            "Encoder $encoder exposes no YUV input image",
            cause = null,
            rerunsWork = true,
            unusable = false,
        )
}

class NoUsableEncoder(val failures: List<EncoderCandidateFailure>) :
    Exception("No encoder candidate can encode the track"),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = FailureClass.ENCODER

    init {
        failures.forEach(::addSuppressed)
    }
}

class EncoderWalk<C>(
    private val candidates: List<C>,
    private val failed: suspend (C, EncoderCandidateFailure) -> Unit = { _, _ -> },
) {
    private val failures = mutableListOf<EncoderCandidateFailure>()
    private var next = 0
    private var rerun = false

    suspend fun <E : AutoCloseable, T> encodeWithFirstUsable(
        start: suspend (C) -> E,
        restart: () -> Unit,
        encode: suspend (C, E) -> T,
    ): T {
        while (next < candidates.size) {
            val candidate = candidates[next]
            val encoder = try {
                start(candidate)
            } catch (failure: EncoderCandidateFailure) {
                record(candidate, failure)
                continue
            }
            encoder.use {
                if (rerun) restart()
                rerun = false
                try {
                    return encode(candidate, it)
                } catch (failure: EncoderCandidateFailure) {
                    record(candidate, failure)
                    rerun = failure.rerunsWork
                }
            }
        }
        throw NoUsableEncoder(failures.toList())
    }

    private suspend fun record(candidate: C, failure: EncoderCandidateFailure) {
        failed(candidate, failure)
        failures += failure
        next++
    }
}
