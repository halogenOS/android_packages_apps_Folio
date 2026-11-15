// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds

enum class FrameStep(val offset: Int) {
    PREVIOUS(-1),
    NEXT(1),
}

class Frame internal constructor(val index: Int, val time: SourceTime) {
    override fun equals(other: Any?): Boolean = other is Frame && index == other.index && time == other.time

    override fun hashCode(): Int = 31 * index + time.hashCode()

    override fun toString(): String = "Frame($index at ${time.us} us)"
}

class FrameIndex private constructor(private val times: LongArray, private val keyframes: LongArray) {
    val count: Int get() = times.size

    val last: Frame get() = frame(times.lastIndex)

    fun at(time: SourceTime): Frame = frame(times.floorIndex(time.us).coerceAtLeast(0))

    fun atPlaybackPosition(position: SourceTime): Frame {
        val millisecond = position.sinceStart.duration.inWholeMilliseconds
        val lastMicrosecondOfItsMillisecond = (millisecond + 1).milliseconds - 1.microseconds
        return at(SourceTime(lastMicrosecondOfItsMillisecond.inWholeMicroseconds))
    }

    fun adjacent(frame: Frame, step: FrameStep): Frame = frame((frame.index + step.offset).coerceIn(times.indices))

    fun atOrAfter(time: SourceTime): Frame? = times.ceilingIndex(time.us).takeIf { it < times.size }?.let(::frame)

    operator fun get(index: Int): Frame = frame(index)

    fun startingIn(interval: SourceInterval): IntRange =
        times.ceilingIndex(interval.start.us) until times.ceilingIndex(interval.end.us)

    fun editBoundary(time: SourceTime, end: SourceTime): SourceTime =
        atOrAfter(time)?.time?.takeIf { time < end } ?: end

    fun lastKeptFrame(end: SourceTime, sourceEnd: SourceTime): SourceTime {
        require(end > SourceTime.START && end <= sourceEnd) { "A kept range ending at ${end.us} lies outside" }
        return at(end - MediaDuration(1)).time
    }

    fun keyframeAtOrBefore(time: SourceTime): SourceTime? =
        keyframes.getOrNull(keyframes.floorIndex(time.us))?.let(::SourceTime)

    fun keyframes(from: SourceTime, through: SourceTime): List<SourceTime> =
        if (through < from) {
            emptyList()
        } else {
            keyframes.copyOfRange(keyframes.ceilingIndex(from.us), keyframes.floorIndex(through.us) + 1)
                .map(::SourceTime)
        }

    private fun frame(index: Int) = Frame(index, SourceTime(times[index]))

    override fun equals(other: Any?): Boolean =
        other is FrameIndex && times.contentEquals(other.times) && keyframes.contentEquals(other.keyframes)

    override fun hashCode(): Int = 31 * times.contentHashCode() + keyframes.contentHashCode()

    companion object {
        fun of(times: LongArray, presentationEnd: SourceTime? = null, syncTimes: LongArray = LongArray(0)): FrameIndex {
            val presented = presented(times, presentationEnd)
            require(presented.isNotEmpty()) { "A video needs a frame that presents" }
            return FrameIndex(presented, presented(syncTimes, presentationEnd))
        }

        private fun presented(timesUs: LongArray, end: SourceTime?): LongArray =
            timesUs.filter { it >= 0 && (end == null || it < end.us) }.distinct().sorted().toLongArray()
    }
}

private fun LongArray.floorIndex(value: Long): Int = binarySearch(value).let { if (it >= 0) it else -it - 2 }

private fun LongArray.ceilingIndex(value: Long): Int = binarySearch(value).let { if (it >= 0) it else -it - 1 }
