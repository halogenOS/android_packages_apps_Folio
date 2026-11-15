// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSamplesTest {
    @Test
    fun `samples keep their read order and duplicates and count their sizes`() {
        val samples = TrackSamples.Builder()
        samples.add(timeUs = 0, size = 900, sync = true)
        samples.add(timeUs = 66_666, size = 120)
        samples.add(timeUs = 33_333, size = 300, sync = true)
        samples.add(timeUs = 33_333, size = 100)
        val read = samples.build()
        assertEquals(listOf(0L, 66_666L, 33_333L, 33_333L), read.times)
        assertEquals(listOf(0L, 33_333L), read.syncTimes)
        assertEquals(listOf(900, 120, 300, 100), read.sizes)
        assertEquals(1_420L, read.bytes)
        assertEquals(900, read.maxSampleSize)
        assertFalse(read.encrypted)
    }

    @Test
    fun `one encrypted sample marks the track`() {
        val samples = TrackSamples.Builder()
        samples.add(timeUs = 0, size = 10)
        samples.add(timeUs = 1, size = 10, encrypted = true)
        samples.add(timeUs = 2, size = 10)
        assertTrue(samples.build().encrypted)
    }

    @Test
    fun `a negative size is rejected before it counts`() {
        val samples = TrackSamples.Builder()
        assertThrows(IllegalArgumentException::class.java) { samples.add(timeUs = 0, size = -1) }
        assertEquals(TrackSamples.Builder().build(), samples.build())
    }

    @Test
    fun `times equal any list of the same times and hash like it`() {
        val times = SampleTimes.of(longArrayOf(5, -1, 5))
        assertEquals(listOf(5L, -1L, 5L), times)
        assertEquals(times, listOf(5L, -1L, 5L))
        assertEquals(listOf(5L, -1L, 5L).hashCode(), times.hashCode())
        assertEquals(SampleTimes.of(longArrayOf(5, -1, 5)), times)
    }

    @Test
    fun `times cannot be changed through the array they were made from or hand out`() {
        val source = longArrayOf(1, 2)
        val times = SampleTimes.of(source)
        source[0] = 9
        times.toLongArray()[1] = 9
        assertEquals(listOf(1L, 2L), times)
    }
}
