// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.media.PixelSize
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PackedLayoutTest {
    @Test
    fun thePlanesFollowEachOtherFourSamplesToATexel() {
        val layout = PackedLayout(PixelSize(640, 360))
        assertEquals(
            listOf(PackedRegion(0, 0, 160, 360), PackedRegion(0, 360, 80, 180), PackedRegion(80, 360, 80, 180)),
            layout.regions,
        )
        assertEquals(PixelSize(160, 540), layout.packed)
    }

    @Test
    fun chromaRowsThatDoNotFillTheirLastTexelStartTheNextPlaneOnATexelOfItsOwn() {
        val layout = PackedLayout(PixelSize(1366, 768))
        assertEquals(PackedRegion(171, 768, 171, 384), layout.regions[2])
        assertEquals(PixelSize(342, 1152), layout.packed)
    }

    @Test
    fun framesWithAnOddSideAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { PackedLayout(PixelSize(641, 360)) }
        assertThrows(IllegalArgumentException::class.java) { YuvPlanes(PixelSize(640, 361)) }
    }

    @Test
    fun unpackingCopiesTheSamplesOfEachPlaneIntoTightRows() {
        val layout = PackedLayout(PixelSize(6, 2))
        val packed = ByteBuffer.wrap(
            byteArrayOf(1, 2, 3, 4, 5, 6, 6, 6, 11, 12, 13, 14, 15, 16, 16, 16, 21, 22, 23, 23, 31, 32, 33, 33),
        )
        val planes = YuvPlanes(layout.frame)
        layout.unpack(packed, planes)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 11, 12, 13, 14, 15, 16), planes.y.bytes())
        assertArrayEquals(byteArrayOf(21, 22, 23), planes.u.bytes())
        assertArrayEquals(byteArrayOf(31, 32, 33), planes.v.bytes())
    }

    private fun YuvPlane.bytes() = ByteArray(samples.capacity()).also { samples.duplicate().apply { clear() }.get(it) }
}
