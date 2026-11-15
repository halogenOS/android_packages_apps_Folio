// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class MediaDuration(val us: Long) : Comparable<MediaDuration> {
    init {
        require(us >= 0) { "A duration cannot be negative: $us" }
    }

    val duration: Duration get() = us.microseconds

    val inSeconds: Double get() = duration.toDouble(DurationUnit.SECONDS)

    val isZero: Boolean get() = us == 0L

    operator fun plus(other: MediaDuration) = MediaDuration(Math.addExact(us, other.us))

    operator fun minus(other: MediaDuration) = MediaDuration(us - other.us)

    operator fun times(factor: Long) = MediaDuration(Math.multiplyExact(us, factor))

    operator fun div(divisor: Long) = MediaDuration(us / divisor)

    operator fun div(other: MediaDuration): Double = us.toDouble() / other.us

    operator fun rem(step: MediaDuration) = MediaDuration(us % step.us)

    fun floorDiv(step: MediaDuration): Long = us / step.us

    override fun compareTo(other: MediaDuration): Int = us.compareTo(other.us)

    companion object {
        val ZERO = MediaDuration(0)

        fun ofSeconds(seconds: Long) = MediaDuration(Math.multiplyExact(seconds, 1.seconds.inWholeMicroseconds))

        fun ofMilliseconds(milliseconds: Long) =
            MediaDuration(Math.multiplyExact(milliseconds, 1.milliseconds.inWholeMicroseconds))
    }
}

interface TimePoint<T : TimePoint<T>> : Comparable<T> {
    val us: Long

    operator fun plus(duration: MediaDuration): T

    operator fun minus(duration: MediaDuration): T

    operator fun minus(earlier: T): MediaDuration

    override fun compareTo(other: T): Int = us.compareTo(other.us)
}

@Serializable
@JvmInline
value class SourceTime(override val us: Long) : TimePoint<SourceTime> {
    init {
        require(us >= 0) { "A source time cannot be negative: $us" }
    }

    override fun plus(duration: MediaDuration) = SourceTime(Math.addExact(us, duration.us))

    override fun minus(duration: MediaDuration) = SourceTime(us - duration.us)

    override fun minus(earlier: SourceTime) = MediaDuration(us - earlier.us)

    companion object {
        val START = SourceTime(0)
    }
}

@Serializable
@JvmInline
value class ResultTime(override val us: Long) : TimePoint<ResultTime> {
    init {
        require(us >= 0) { "A result time cannot be negative: $us" }
    }

    override fun plus(duration: MediaDuration) = ResultTime(Math.addExact(us, duration.us))

    override fun minus(duration: MediaDuration) = ResultTime(us - duration.us)

    override fun minus(earlier: ResultTime) = MediaDuration(us - earlier.us)

    companion object {
        val START = ResultTime(0)
    }
}

val TimePoint<*>.sinceStart: MediaDuration get() = MediaDuration(us)

fun <T : TimePoint<T>> T.floorTo(step: MediaDuration): T = this - sinceStart % step

@Serializable
data class TimeInterval<T : TimePoint<T>>(val start: T, val end: T) {
    init {
        require(end > start) { "An interval needs a positive length: ${start.us}..${end.us}" }
    }

    val duration: MediaDuration get() = end - start

    operator fun contains(time: T): Boolean = time >= start && time < end

    operator fun contains(other: TimeInterval<T>): Boolean = other.start >= start && other.end <= end

    fun intersection(other: TimeInterval<T>): TimeInterval<T>? {
        val first = maxOf(start, other.start)
        val last = minOf(end, other.end)
        return if (last > first) TimeInterval(first, last) else null
    }
}

typealias SourceInterval = TimeInterval<SourceTime>

typealias ResultInterval = TimeInterval<ResultTime>
