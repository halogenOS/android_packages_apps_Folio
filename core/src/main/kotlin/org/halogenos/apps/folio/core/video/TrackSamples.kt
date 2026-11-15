// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

data class TrackSamples(
    val times: SampleTimes,
    val syncTimes: SampleTimes,
    val bytes: Long,
    val maxSampleSize: Int,
    val encrypted: Boolean,
    val sizes: SampleSizes = SampleSizes.EMPTY,
) {
    init {
        require(bytes >= 0 && maxSampleSize >= 0) { "Sample sizes cannot be negative" }
        require(sizes.isEmpty() || sizes.size == times.size) { "Every sample needs a size" }
    }

    class Builder {
        private val times = SampleTimes.Builder()
        private val syncTimes = SampleTimes.Builder()
        private val sizes = SampleSizes.Builder()
        private var bytes = 0L
        private var maxSampleSize = 0
        private var encrypted = false

        fun add(timeUs: Long, size: Int, sync: Boolean = false, encrypted: Boolean = false) {
            sizes.add(size)
            bytes = Math.addExact(bytes, size.toLong())
            maxSampleSize = maxOf(maxSampleSize, size)
            times.add(timeUs)
            if (sync) syncTimes.add(timeUs)
            this.encrypted = this.encrypted || encrypted
        }

        fun build() = TrackSamples(times.build(), syncTimes.build(), bytes, maxSampleSize, encrypted, sizes.build())
    }
}

class SampleTimes private constructor(private val values: LongArray) : AbstractList<Long>(), RandomAccess {
    override val size: Int get() = values.size

    override fun get(index: Int): Long = values[index]

    fun toLongArray(): LongArray = values.copyOf()

    class Builder {
        private var values = LongArray(INITIAL_CAPACITY)
        private var count = 0

        fun add(timeUs: Long) {
            if (count == values.size) values = values.copyOf(count * 2)
            values[count++] = timeUs
        }

        fun build(): SampleTimes = SampleTimes(values.copyOf(count))
    }

    companion object {
        val EMPTY = SampleTimes(LongArray(0))

        fun of(timesUs: LongArray): SampleTimes = SampleTimes(timesUs.copyOf())
    }
}

class SampleSizes private constructor(private val values: IntArray) : AbstractList<Int>(), RandomAccess {
    override val size: Int get() = values.size

    override fun get(index: Int): Int = values[index]

    class Builder {
        private var values = IntArray(INITIAL_CAPACITY)
        private var count = 0

        fun add(size: Int) {
            require(size >= 0) { "A sample size cannot be negative" }
            if (count == values.size) values = values.copyOf(count * 2)
            values[count++] = size
        }

        fun build(): SampleSizes = SampleSizes(values.copyOf(count))
    }

    companion object {
        val EMPTY = SampleSizes(IntArray(0))

        fun of(sizes: IntArray): SampleSizes = SampleSizes(sizes.copyOf())
    }
}

private const val INITIAL_CAPACITY = 64
