// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.aac

import org.halogenos.apps.folio.dsp.audio.ChannelCount
import org.halogenos.apps.folio.dsp.audio.SampleRate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AacPcmPaddingTest {
    private val mono = ChannelCount(1)
    private val stereo = ChannelCount(2)

    @Test
    fun `the last incomplete stereo packet is reflected without mixing channels`() {
        val tail = AacPcmPadding(stereo)
        repeat(768) {
            tail.append(it.toShort())
            tail.append((-it).toShort())
        }
        val padding = tail.padding()
        assertEquals(256 * 2, padding.size)
        assertArrayEquals(shortArrayOf(767, -767, 766, -766), padding.take(4).toShortArray())
        assertArrayEquals(shortArrayOf(513, -513, 512, -512), padding.takeLast(4).toShortArray())
        assertArrayEquals(padding, tail.padding())
        val clock = AacSampleClock.packetClock(SampleRate(48_000), primingSamples = 2_048)
        assertEquals(256L, clock.trailingPadding(3, 768))
    }

    @Test
    fun `overwritten history never enters the padding`() {
        val tail = AacPcmPadding(mono)
        repeat(2_050) { tail.append(it.toShort()) }
        val padding = tail.padding()
        assertEquals(1_022, padding.size)
        assertEquals(2_049.toShort(), padding.first())
        assertEquals(1_028.toShort(), padding.last())
    }

    @Test
    fun `short clips reflect repeatedly inside their own samples`() {
        val tail = AacPcmPadding(mono)
        shortArrayOf(10, 20, 30).forEach(tail::append)
        val padding = tail.padding()
        assertEquals(1_021, padding.size)
        assertArrayEquals(shortArrayOf(30, 20, 10, 10, 20, 30, 30, 20, 10, 10, 20, 30), padding.take(12).toShortArray())
    }

    @Test
    fun `a single stereo frame keeps each channel constant`() {
        val tail = AacPcmPadding(stereo)
        tail.append(123)
        tail.append(-456)
        assertArrayEquals(ShortArray(2_046) { if (it % 2 == 0) 123 else -456 }, tail.padding())
    }

    @Test
    fun `appending in bulk matches single samples across history wraps`() {
        val samples = ShortArray(6_000) { index -> (index * 37 - 20_000).toShort() }
        val single = AacPcmPadding(stereo)
        val bulk = AacPcmPadding(stereo)
        samples.forEach(single::append)
        var offset = 0
        var count = 17
        while (offset < samples.size) {
            val size = minOf(count, samples.size - offset)
            bulk.append(samples, offset, size)
            offset += size
            count = count * 3 % 1_021 + 1
        }
        assertArrayEquals(single.padding(), bulk.padding())
    }

    @Test
    fun `complete packets need no padding`() {
        val tail = AacPcmPadding(stereo)
        repeat(2_048) { tail.append(0) }
        assertArrayEquals(shortArrayOf(), tail.padding())
    }

    @Test
    fun `incomplete frames cannot be padded`() {
        val tail = AacPcmPadding(stereo)
        assertThrows(IllegalStateException::class.java) { tail.padding() }
        tail.append(1)
        assertThrows(IllegalStateException::class.java) { tail.padding() }
    }
}
