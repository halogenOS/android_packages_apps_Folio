// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.fixtures

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class InspectionFramesTest {
    private fun ByteArray.colorAt(column: Int, row: Int): Rgb {
        val offset = (row * InspectionFrames.WIDTH + column) * 3
        return Rgb(this[offset].toInt() and 255, this[offset + 1].toInt() and 255, this[offset + 2].toInt() and 255)
    }

    @Test
    fun `a frame holds one rgb triple per pixel`() {
        assertEquals(InspectionFrames.WIDTH * InspectionFrames.HEIGHT * 3, InspectionFrames.render(0).size)
    }

    @Test
    fun `every index reads back from any row of its blocks`() {
        val rows = listOf(InspectionFrames.blockRows.first, InspectionFrames.blockRows.last)
        for (index in 0 until (1 shl InspectionFrames.BITS)) {
            val frame = InspectionFrames.render(index)
            for (row in rows) assertEquals(index, InspectionFrames.indexOf { frame.colorAt(it, row).brightness })
        }
    }

    @Test
    fun `a block is lit exactly when its bit is set`() {
        val frame = InspectionFrames.render(0b1000_0101)
        val row = InspectionFrames.blockRows.first
        val colors = (0 until InspectionFrames.BITS).map { frame.colorAt(InspectionFrames.blockColumns(it).first, row) }
        val on = InspectionFrames.blockOn
        val off = InspectionFrames.blockOff
        assertEquals(listOf(on, off, on, off, off, off, off, on), colors)
    }

    @Test
    fun `rows outside the blocks and gaps between blocks show the background`() {
        val frame = InspectionFrames.render(255)
        val background = InspectionFrames.background
        val block = InspectionFrames.blockColumns(0)
        assertEquals(background, frame.colorAt(block.first, InspectionFrames.blockRows.first - 1))
        assertEquals(background, frame.colorAt(block.first, InspectionFrames.blockRows.last + 1))
        assertEquals(background, frame.colorAt(block.last + 1, InspectionFrames.blockRows.first))
        assertEquals(background, frame.colorAt(InspectionFrames.WIDTH - 1, InspectionFrames.HEIGHT - 1))
    }

    @Test
    fun `an index beyond the blocks is refused`() {
        assertThrows(IllegalArgumentException::class.java) { InspectionFrames.render(1 shl InspectionFrames.BITS) }
        assertThrows(IllegalArgumentException::class.java) { InspectionFrames.render(-1) }
    }
}
