// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.viewer

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningGeometryTest {
    private val source = PhotoSource(Rect(20f, 180f, 120f, 280f), Rect(20f, 210f, 120f, 280f), 8f)

    @Test
    fun `a centered cover keeps the crop of the tile`() {
        assertEquals(Rect(-50f, 0f, 150f, 100f), OpeningGeometry.cover(Extent(200f, 100f), Rect(0f, 0f, 100f, 100f)))
    }

    @Test
    fun `the opening starts at the unclipped tile in window coordinates`() {
        val frame = OpeningGeometry.opening(Extent(200f, 100f), Extent(400f, 800f), Point(0f, 60f), source, 0f)
        assertEquals(Rect(-30f, 120f, 170f, 220f), frame.image)
        assertEquals(Rect(20f, 120f, 120f, 220f), frame.tile)
        assertEquals(Rect(20f, 150f, 120f, 220f), frame.visible)
        assertEquals(8f, frame.radius)
    }

    @Test
    fun `every tile shape ends at the same centered fit`() {
        val viewport = Extent(400f, 800f)
        for (image in listOf(Extent(200f, 100f), Extent(100f, 200f))) {
            for (tile in listOf(Rect(12f, 40f, 112f, 140f), Rect(4f, 50f, 396f, 330f), Rect(24f, 700f, 250f, 950f))) {
                val clipped = PhotoSource(tile, tile.intersect(Rect(0f, 100f, 400f, 780f)), 12f)
                val frame = OpeningGeometry.opening(image, viewport, Point(0f, 20f), clipped, 1f)
                val fit = OpeningGeometry.fit(image, Rect(Point.ORIGIN, viewport))
                assertEquals(PhotoFrame(fit, fit, fit, 0f), frame)
            }
        }
    }

    @Test
    fun `intermediate frames keep the image aspect and grow the visible crop`() {
        val image = Extent(200f, 100f)
        var previous = OpeningGeometry.opening(image, Extent(400f, 800f), Point.ORIGIN, source, 0f)
        for (step in 1..100) {
            val frame = OpeningGeometry.opening(image, Extent(400f, 800f), Point.ORIGIN, source, step / 100f)
            assertEquals(2f, frame.image.width / frame.image.height, 0.0001f)
            assertTrue(frame.visible.width >= previous.visible.width)
            assertTrue(frame.visible.height >= previous.visible.height)
            assertTrue(frame.image.left <= frame.tile.left && frame.image.right >= frame.tile.right)
            assertTrue(frame.radius <= previous.radius)
            assertTrue(abs(frame.image.top - previous.image.top) <= 2f)
            previous = frame
        }
    }

    @Test
    fun `mismatched fits interpolate their size without stretching the bitmaps`() {
        val viewport = Rect(0f, 0f, 1_000f, 1_000f)
        val landscape = OpeningGeometry.fit(Extent(1_000f, 500f), viewport)
        val portrait = OpeningGeometry.fit(Extent(500f, 1_000f), viewport)
        val midpoint = landscape.mix(portrait, 0.5f)
        assertEquals(Rect(125f, 125f, 875f, 875f), midpoint)
        assertEquals(2f, OpeningGeometry.cover(Extent(1_000f, 500f), midpoint).let { it.width / it.height }, 0f)
        assertEquals(0.5f, OpeningGeometry.cover(Extent(500f, 1_000f), midpoint).let { it.width / it.height }, 0f)
    }
}
