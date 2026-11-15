// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.plan

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.ResultTimeline

const val DECODED_FRAME_TOLERANCE_US = 12L

enum class DecodeDeviation(val message: String) {
    NO_RANGE_LEFT("The decoder produced output beyond its planned ranges"),
    LATER_RANGE_WITHOUT_SYNC("A later decode range has no sync sample"),
    SEEK_MISSED_SYNC("The decoder seek did not reach its planned sync sample"),
    EXTRA_OUTPUT("The decoder produced too many outputs in a range"),
    CHANGED_OUTPUTS("The decoder changed the outputs of a planned range"),
    OMITTED_DISCARD("The decoder omitted discarded outputs of a planned range"),
    REORDERED("The decoder changed the order of retained video frames"),
    ENDED_EARLY("The decoder ended before its planned ranges"),
    OMITTED_RETAINED("The decoder omitted retained video frames"),
}

sealed class DecodeDeviationFailure(val deviation: DecodeDeviation) : IllegalStateException(deviation.message)

class DecodeMismatch(deviation: DecodeDeviation) : DecodeDeviationFailure(deviation)

class FullDecodeDeviation(deviation: DecodeDeviation) : DecodeDeviationFailure(deviation)

fun ResultTimeline.resultOf(presentationUs: Long): ResultTime? =
    presentationUs.takeIf { it >= 0 }?.let { resultAt(SourceTime(it)) }

class DecodeRanges(private val ranges: List<DecodeRange>) {
    private var index = 0
    private var outputs = 0
    private var discarded = 0
    private var retained = 0
    private var awaitingStart = true

    val finished: Boolean get() = index == ranges.size

    suspend fun prepare(seekToSync: suspend (syncUs: Long) -> Boolean) {
        if (!awaitingStart) return
        val range = ranges.getOrNull(index) ?: mismatch(DecodeDeviation.NO_RANGE_LEFT)
        val sync = range.syncUs
        if (sync == null) {
            if (index > 0) mismatch(DecodeDeviation.LATER_RANGE_WITHOUT_SYNC)
        } else if (!seekToSync(sync)) {
            mismatch(DecodeDeviation.SEEK_MISSED_SYNC)
        }
        awaitingStart = false
    }

    fun output(retainedFrame: Boolean) {
        val range = ranges.getOrNull(index) ?: mismatch(DecodeDeviation.NO_RANGE_LEFT)
        if (outputs == range.outputs) mismatch(DecodeDeviation.EXTRA_OUTPUT)
        outputs++
        if (retainedFrame) retained++ else discarded++
        if (retained > range.retained || discarded > range.discarded) mismatch(DecodeDeviation.CHANGED_OUTPUTS)
        if (retained == range.retained) {
            if (discarded != range.discarded) mismatch(DecodeDeviation.OMITTED_DISCARD)
            index++
            outputs = 0
            discarded = 0
            retained = 0
            awaitingStart = true
        }
    }

    private fun mismatch(deviation: DecodeDeviation): Nothing = throw DecodeMismatch(deviation)
}

sealed interface DecodedRole {
    data object Discarded : DecodedRole

    data object Dropped : DecodedRole

    data class Retained(val result: ResultTime, val first: Boolean) : DecodedRole
}

class RetainedFrameSelection(
    private val timeline: ResultTimeline,
    private val expected: List<ResultTime>,
    plan: DecodePlan,
) {
    private val ranges = (plan as? DecodePlan.Ranges)?.let { DecodeRanges(it.ranges) }
    private var submitted = 0

    suspend fun prepare(seekToSync: suspend (syncUs: Long) -> Boolean) {
        ranges?.prepare(seekToSync)
    }

    fun frame(presentationUs: Long): DecodedRole {
        val mapped = timeline.resultOf(presentationUs)
        ranges?.output(retainedFrame = mapped != null)
        if (mapped == null) return DecodedRole.Discarded
        val next = expected.getOrNull(submitted) ?: return DecodedRole.Discarded
        if (mapped.us > next.us + DECODED_FRAME_TOLERANCE_US) fail(DecodeDeviation.REORDERED)
        if (mapped.us < next.us - DECODED_FRAME_TOLERANCE_US) return DecodedRole.Dropped
        submitted++
        return DecodedRole.Retained(next, first = submitted == 1)
    }

    fun ended(endOfStream: Boolean): Boolean {
        val finished = ranges?.finished ?: endOfStream
        if (!finished) {
            if (endOfStream) fail(DecodeDeviation.ENDED_EARLY)
            return false
        }
        if (submitted != expected.size) fail(DecodeDeviation.OMITTED_RETAINED)
        return true
    }

    private fun fail(deviation: DecodeDeviation): Nothing =
        throw if (ranges == null) FullDecodeDeviation(deviation) else DecodeMismatch(deviation)
}
