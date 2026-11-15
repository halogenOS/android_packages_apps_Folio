// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.gpu.FailedAttempt
import org.halogenos.apps.folio.gpu.GlTransports

data class FrameTimingSummary(val frames: Int, val totalNanos: Long, val maxNanos: Long) {
    init {
        require(frames >= 0 && maxNanos >= 0 && totalNanos >= maxNanos) { "Frame timings add up" }
    }

    fun adding(nanos: Long) = FrameTimingSummary(frames + 1, totalNanos + nanos, maxOf(maxNanos, nanos))

    companion object {
        val NONE = FrameTimingSummary(frames = 0, totalNanos = 0, maxNanos = 0)
    }
}

data class GlRun(
    val transports: GlTransports,
    val failed: List<FailedAttempt>,
    val frameTimes: FrameTimingSummary,
    val peak: ByteSize,
    val probed: List<ProbeMeasurement>,
)
