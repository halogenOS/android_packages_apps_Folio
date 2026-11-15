// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import java.nio.ByteBuffer
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.digest.sha256Digest

enum class OpusTailProblem(val message: String) {
    DUPLICATE_PADDING("A BlockGroup declares DiscardPadding twice"),
    LEADING_PADDING("Leading Opus DiscardPadding is not supported"),
    LACED_PADDING("DiscardPadding on a laced Opus block is not supported"),
    INTERMEDIATE_PADDING("DiscardPadding before the last Opus packet is not supported"),
    UNCLOCKED("The Opus packet clock cannot be rebuilt"),
    OVERLAPPING_END("The padded end overlaps an earlier Opus packet"),
}

class OpusTailFailure(val problem: OpusTailProblem, cause: Exception? = null) :
    IllegalStateException(problem.message, cause)

class OpusTail(private val timestampScaleNs: Long = MatroskaOpusClock.DEFAULT_TIMESTAMP_SCALE_NS) {
    private val clock = MatroskaOpusClock(timestampScaleNs)
    private var lastTimeUs: Long? = null
    private var lastFrames = 0
    private var lastPaddingNs = 0L
    private var earlierEndUs: Long? = null
    private var failure: OpusTailFailure? = null

    fun reject(problem: OpusTailProblem) {
        failure = failure ?: OpusTailFailure(problem)
    }

    fun append(rawUs: Long, frames: Int, paddingNs: Long) {
        if (paddingNs < 0) reject(OpusTailProblem.LEADING_PADDING)
        if (lastPaddingNs > 0) reject(OpusTailProblem.INTERMEDIATE_PADDING)
        val timeUs = try {
            clock.packet(rawUs, frames)
        } catch (unclocked: IllegalArgumentException) {
            failure = failure ?: OpusTailFailure(OpusTailProblem.UNCLOCKED, unclocked)
            return
        }
        lastTimeUs?.let { last ->
            val endUs = Math.addExact(last, OpusPacket.durationOf(lastFrames).inWholeMicroseconds)
            earlierEndUs = maxOf(earlierEndUs ?: endUs, endUs)
        }
        lastTimeUs = timeUs
        lastFrames = frames
        lastPaddingNs = paddingNs
    }

    fun end(codecDelayNs: Long): MatroskaOpusEnd {
        failure?.let { throw it }
        val last = checkNotNull(lastTimeUs) { "The Opus track holds no packet" }
        val end = MatroskaOpusEnd.of(last, lastFrames, lastPaddingNs, codecDelayNs, timestampScaleNs)
        val codecDelayUs = codecDelayNs.nanoseconds.inWholeMicroseconds
        val overlapping = earlierEndUs?.let { it - codecDelayUs > end.presentationEndUs }
        if (overlapping == true) throw OpusTailFailure(OpusTailProblem.OVERLAPPING_END)
        return end
    }
}

class PacketIdentity {
    private val digest = sha256Digest()

    var count = 0L
        private set

    fun append(timeUs: Long, packet: ByteArray) {
        require(packet.isNotEmpty()) { "An Opus packet carries bytes" }
        digest.update(ByteBuffer.allocate(Long.SIZE_BYTES + Int.SIZE_BYTES).putLong(timeUs).putInt(packet.size).array())
        digest.update(packet)
        count = Math.addExact(count, 1)
    }

    fun finish(): ByteArray = digest.digest()
}
