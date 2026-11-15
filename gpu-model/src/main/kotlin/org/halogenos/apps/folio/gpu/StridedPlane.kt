// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.media.PixelSize

data class PlaneOffset(val x: Int, val y: Int) {
    init {
        require(x >= 0 && y >= 0) { "A plane offset lies inside the plane, not at $x, $y" }
    }

    companion object {
        val ORIGIN = PlaneOffset(0, 0)
    }
}

class StridedPlane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int) {
    init {
        require(rowStride > 0 && pixelStride > 0) { "Strides are positive, not $rowStride and $pixelStride" }
    }

    fun copyTo(
        target: StridedPlane,
        size: PixelSize,
        from: PlaneOffset = PlaneOffset.ORIGIN,
        to: PlaneOffset = PlaneOffset.ORIGIN,
    ) {
        val firstRead = firstSample(from, size)
        val firstWrite = target.firstSample(to, size)
        val read = buffer.duplicate()
        val written = target.buffer.duplicate()
        if (pixelStride == 1 && target.pixelStride == 1) {
            for (row in 0 until size.height) {
                val start = firstRead + row * rowStride
                read.limit(start + size.width)
                read.position(start)
                written.position(firstWrite + row * target.rowStride)
                written.put(read)
            }
            return
        }
        val readRow = ByteArray(rowSpan(size.width))
        val writtenRow = ByteArray(target.rowSpan(size.width))
        for (row in 0 until size.height) {
            read.position(firstRead + row * rowStride)
            read.get(readRow)
            val start = firstWrite + row * target.rowStride
            written.position(start)
            if (target.pixelStride > 1) written.get(writtenRow)
            for (x in 0 until size.width) writtenRow[x * target.pixelStride] = readRow[x * pixelStride]
            written.position(start)
            written.put(writtenRow)
        }
    }

    private fun rowSpan(width: Int): Int = (width - 1) * pixelStride + 1

    private fun firstSample(offset: PlaneOffset, size: PixelSize): Int {
        require(offset.x.toLong() * pixelStride + rowSpan(size.width) <= rowStride) {
            "A row of ${size.width} samples from ${offset.x} exceeds the row stride $rowStride"
        }
        val first = buffer.position() + offset.y.toLong() * rowStride + offset.x.toLong() * pixelStride
        val last = first + (size.height - 1L) * rowStride + rowSpan(size.width) - 1
        require(last < buffer.limit()) { "The plane ends at ${buffer.limit()} before its sample at $last" }
        return Math.toIntExact(first)
    }
}
