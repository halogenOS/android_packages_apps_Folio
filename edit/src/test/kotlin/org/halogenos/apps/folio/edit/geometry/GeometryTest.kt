// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.video.Rotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeometryTest {
    @Test
    fun `a square crop respects a wide image aspect`() {
        val square = CropRegion.fit(AspectRatio.SQUARE, image = AspectRatio(2, 1))
        assertEquals(CropRegion(2_500, 0, 7_500, FIXED_POINT_UNIT), square)
    }

    @Test
    fun `moving a crop preserves its size and stays inside the image`() {
        val region = CropRegion(2_000, 3_000, 6_000, 8_000).move(50_000, -50_000)
        assertEquals(CropRegion(6_000, 0, FIXED_POINT_UNIT, 5_000), region)
    }

    @Test
    fun `resizing cannot invert or erase the crop`() {
        val smallest = FIXED_POINT_UNIT / 20
        for (corner in CropCorner.entries) {
            val region = CropRegion().resize(
                corner,
                x = if (corner.movesLeft) 50_000 else -50_000,
                y = if (corner.movesTop) 50_000 else -50_000,
            )
            assertEquals(corner.name, smallest, region.width)
            assertEquals(corner.name, smallest, region.height)
        }
    }

    @Test
    fun `a locked resize keeps the aspect and the opposite corner`() {
        val region = CropRegion(2_000, 2_000, 6_000, 4_000).resizeLocked(CropCorner.BOTTOM_RIGHT, x = 8_000, y = 3_000)
        assertEquals(CropRegion(2_000, 2_000, 8_000, 5_000), region)
    }

    @Test
    fun `a crop keeps an area inside the frame`() {
        assertThrows(IllegalArgumentException::class.java) { CropRegion(left = 5_000, right = 5_000) }
        assertThrows(IllegalArgumentException::class.java) { CropRegion(right = FIXED_POINT_UNIT + 1) }
    }

    @Test
    fun `an aspect fits the crop to its ratio and a full frame drops the aspect`() {
        val original = AspectRatio(2, 1)
        val square = GeometryState().withAspect(CropAspect.SQUARE, original)
        assertEquals(CropRegion.fit(AspectRatio.SQUARE, original), square.crop)
        assertEquals(CropAspect.SQUARE, square.cropAspect)
        val full = GeometryState().withAspect(CropAspect.ORIGINAL, original)
        assertEquals(GeometryState(), full)
        assertEquals(GeometryState(rotation = Rotation.DEGREES_90), square.turned())
    }

    @Test
    fun `combined crop geometry round trips through the shared transform`() {
        val recipe = GeometryRecipe(
            rotation = Rotation.DEGREES_90,
            flipHorizontal = true,
            perspectiveVertical = 0.25,
            straightenDegrees = 12.5,
            crop = CropRegion(left = 2_500, right = 7_500),
        )
        val transform = ProjectiveGeometry.create(100, 50, recipe)
        assertEquals(25, transform.width)
        assertEquals(100, transform.height)
        val source = ProjectivePoint(10.0, 20.0)
        val restored = transform.outputToSource.map(transform.sourceToOutput.map(source))
        assertEquals(source.x, restored.x, 1e-8)
        assertEquals(source.y, restored.y, 1e-8)
    }
}
