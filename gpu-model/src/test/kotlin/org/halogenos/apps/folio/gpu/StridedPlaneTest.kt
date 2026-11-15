// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.media.PixelSize
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StridedPlaneTest {
    private val threeByTwo = PixelSize(3, 2)

    @Test
    fun croppedPaddedRowsCopyIntoAnInterleavedPlaneWithoutTouchingNeighbours() {
        val samples = byteArrayOf(99, 90, 91, 92, 93, 94, 95, 10, 11, 12, 13, 14, 15, 20, 21, 22, 23, 24, 25)
        val read = ByteBuffer.wrap(samples).apply { position(1) }
        val written = ByteBuffer.wrap(ByteArray(22) { 77 }).apply { position(2) }

        StridedPlane(read, rowStride = 6, pixelStride = 1)
            .copyTo(
                StridedPlane(written, rowStride = 10, pixelStride = 2),
                threeByTwo,
                PlaneOffset(1, 1),
                PlaneOffset(1, 0),
            )

        val expected = ByteArray(22) { 77 }.apply {
            this[4] = 11
            this[6] = 12
            this[8] = 13
            this[14] = 21
            this[16] = 22
            this[18] = 23
        }
        assertArrayEquals(expected, written.array())
        assertEquals(1, read.position())
        assertEquals(2, written.position())
    }

    @Test
    fun interleavedChromaCopiesToPlanarAndAcceptsAnUnmappedFinalRowPadding() {
        val read = ByteBuffer.wrap(byteArrayOf(1, 90, 2, 90, 3, 90, 90, 90, 4, 90, 5, 90, 6))
        val written = ByteBuffer.wrap(ByteArray(10) { 77 })

        StridedPlane(read, rowStride = 8, pixelStride = 2)
            .copyTo(StridedPlane(written, rowStride = 5, pixelStride = 1), threeByTwo, to = PlaneOffset(1, 0))

        assertArrayEquals(byteArrayOf(77, 1, 2, 3, 77, 77, 4, 5, 6, 77), written.array())
    }

    @Test
    fun packedRowsKeepThePaddingAndRefuseAnOutOfBoundsCopyBeforeWriting() {
        val read = StridedPlane(ByteBuffer.wrap(byteArrayOf(1, 2, 3, 90, 4, 5, 6)), rowStride = 4, pixelStride = 1)
        val written = ByteBuffer.wrap(ByteArray(10) { 77 })
        val target = StridedPlane(written, rowStride = 5, pixelStride = 1)

        read.copyTo(target, threeByTwo)

        assertArrayEquals(byteArrayOf(1, 2, 3, 77, 77, 4, 5, 6, 77, 77), written.array())
        val before = written.array().copyOf()
        assertThrows(IllegalArgumentException::class.java) { read.copyTo(target, threeByTwo, from = PlaneOffset(0, 1)) }
        assertArrayEquals(before, written.array())
    }

    @Test
    fun equalInterleavedStridesKeepTheBytesBetweenSamplesAndAcceptUnpaddedFinalRows() {
        val read = ByteBuffer.wrap(ByteArray(22) { it.toByte() }).apply { position(1) }
        val initial = ByteArray(24) { (100 + it).toByte() }
        val written = ByteBuffer.wrap(initial.copyOf()).apply { position(3) }

        StridedPlane(read, rowStride = 7, pixelStride = 2)
            .copyTo(
                StridedPlane(written, rowStride = 8, pixelStride = 2),
                threeByTwo,
                PlaneOffset(1, 1),
                PlaneOffset(0, 1),
            )

        val expected = initial.copyOf().apply {
            this[11] = 10
            this[13] = 12
            this[15] = 14
            this[19] = 17
            this[21] = 19
            this[23] = 21
        }
        assertArrayEquals(expected, written.array())
        assertEquals(1, read.position())
        assertEquals(3, written.position())
    }

    @Test
    fun planarChromaInterleavesIntoTheSharedMemoryOfTwoTargetPlanes() {
        val shared = ByteBuffer.allocateDirect(10).apply { put(ByteArray(10) { 77 }) }
        val u = shared.duplicate().apply {
            clear()
            limit(9)
        }
        val v = shared.duplicate().apply {
            clear()
            position(1)
        }.slice()
        val square = PixelSize(2, 2)

        StridedPlane(ByteBuffer.wrap(byteArrayOf(1, 2, 90, 3, 4)), rowStride = 3, pixelStride = 1)
            .copyTo(StridedPlane(u, rowStride = 6, pixelStride = 2), square)
        StridedPlane(ByteBuffer.wrap(byteArrayOf(5, 6, 90, 7, 8)), rowStride = 3, pixelStride = 1)
            .copyTo(StridedPlane(v, rowStride = 6, pixelStride = 2), square)

        assertArrayEquals(byteArrayOf(1, 5, 2, 6, 77, 77, 3, 7, 4, 8), shared.contents())
    }

    @Test
    fun packedDirectRowsCopyFromCroppedOffsetsWithoutTouchingPadding() {
        val read = ByteBuffer.allocateDirect(16).apply {
            put(ByteArray(16) { it.toByte() })
            position(2)
        }
        val written = ByteBuffer.allocateDirect(12).apply {
            put(ByteArray(12) { 77 })
            position(1)
        }

        StridedPlane(read, rowStride = 5, pixelStride = 1)
            .copyTo(
                StridedPlane(written, rowStride = 4, pixelStride = 1),
                threeByTwo,
                PlaneOffset(1, 1),
                PlaneOffset(1, 0),
            )

        assertArrayEquals(byteArrayOf(77, 77, 8, 9, 10, 77, 13, 14, 15, 77, 77, 77), written.contents())
        assertEquals(2, read.position())
        assertEquals(16, read.limit())
        assertEquals(1, written.position())
    }

    @Test
    fun singleSampleRowsGatherFromAnInterleavedColumn() {
        val read = ByteArray(11) { 90 }.apply {
            this[2] = 1
            this[6] = 2
            this[10] = 3
        }
        val written = ByteBuffer.wrap(ByteArray(5) { 77 })

        StridedPlane(ByteBuffer.wrap(read), rowStride = 4, pixelStride = 2)
            .copyTo(StridedPlane(written, rowStride = 2, pixelStride = 1), PixelSize(1, 3), from = PlaneOffset(1, 0))

        assertArrayEquals(byteArrayOf(1, 77, 2, 77, 3), written.array())
    }

    @Test
    fun stridedCopiesRefuseEveryInvalidLayoutBeforeWriting() {
        fun filled(size: Int) = ByteBuffer.wrap(ByteArray(size) { it.toByte() })
        fun blank(size: Int) = ByteBuffer.wrap(ByteArray(size) { 77 })
        val layouts = listOf(
            Triple(filled(11), 6, 2) to Triple(blank(10), 6, 2),
            Triple(filled(10), 6, 2) to Triple(blank(11), 6, 2),
            Triple(filled(11), 6, 2) to Triple(blank(11), 4, 2),
            Triple(filled(11), 6, 0) to Triple(blank(11), 6, 1),
        )
        for ((read, written) in layouts) {
            assertThrows(IllegalArgumentException::class.java) {
                StridedPlane(read.first, read.second, read.third)
                    .copyTo(StridedPlane(written.first, written.second, written.third), threeByTwo)
            }
            assertArrayEquals(ByteArray(written.first.capacity()) { 77 }, written.first.array())
        }
    }

    private fun ByteBuffer.contents(): ByteArray = ByteArray(capacity()).also { duplicate().apply { clear() }.get(it) }
}
