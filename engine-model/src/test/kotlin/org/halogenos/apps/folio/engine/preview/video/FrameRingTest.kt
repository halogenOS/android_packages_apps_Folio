// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameRingTest {
    private val released = mutableListOf<String>()
    private val ring = FrameRing<String> { released += it }

    @Test
    fun `the capacity holds the frames that fit the memory left and never fewer than play decodes ahead`() {
        val frame = ByteSize(1_000)
        assertEquals(12, FrameRing.capacity(available = ByteSize(12_500), frame))
        val starved = listOf(ByteSize(1_500), ByteSize(500), ByteSize.ZERO).map { FrameRing.capacity(it, frame) }
        assertTrue("The ring held fewer frames than play decodes ahead: $starved", starved.all { it == starved[0] })
        assertTrue("The ring held no frame: $starved", starved[0] > 0)
    }

    @Test
    fun `playing keeps the frames ending at the last one shown`() {
        for (frame in 0..9) ring.put(frame, "$frame", target = frame, capacity = 4)
        assertEquals((6..9).map { "$it" }, (6..9).map { ring[it] })
        assertEquals((0..5).map { "$it" }, released)
        assertEquals(emptyList<Int>(), ring.missing(target = 9, capacity = 4))
    }

    @Test
    fun `a decode before the ring replaces the frames farthest from its target`() {
        for (frame in 6..9) ring.put(frame, "$frame", target = 9, capacity = 4)
        for (frame in 2..5) ring.put(frame, "$frame", target = 5, capacity = 4)
        assertEquals(listOf("9", "8", "7", "6"), released)
        assertTrue((2..5).all { it in ring })
    }

    @Test
    fun `frames outside the window stay while the ring has room`() {
        ring.put(9, "9", target = 9, capacity = 4)
        ring.put(5, "5", target = 5, capacity = 4)
        ring.put(4, "4", target = 5, capacity = 4)
        assertTrue(9 in ring)
        assertEquals(emptyList<String>(), released)
    }

    @Test
    fun `storing a frame again releases its earlier image`() {
        ring.put(3, "first", target = 3, capacity = 4)
        ring.put(3, "second", target = 3, capacity = 4)
        assertEquals(listOf("first"), released)
        assertEquals("second", ring[3])
    }

    @Test
    fun `only frames of the window enter`() {
        assertThrows(IllegalArgumentException::class.java) { ring.put(5, "5", target = 9, capacity = 4) }
        assertThrows(IllegalArgumentException::class.java) { ring.put(10, "10", target = 9, capacity = 4) }
    }

    @Test
    fun `the missing frames of a window start at the first frame`() {
        ring.put(5, "5", target = 5, capacity = 4)
        assertEquals(listOf(2, 3, 4), ring.missing(target = 5, capacity = 4))
        assertEquals(listOf(0, 1), ring.missing(target = 1, capacity = 4))
    }

    @Test
    fun `clearing releases every frame`() {
        for (frame in 0..2) ring.put(frame, "$frame", target = 2, capacity = 4)
        ring.clear()
        assertEquals(listOf("0", "1", "2"), released)
        assertFalse(0 in ring)
    }
}
