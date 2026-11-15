// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewFramesTest {
    private val frames = FrameIndex.of(LongArray(10) { it * 100L }, syncTimes = longArrayOf(0, 500))

    private fun follows(position: Long, frame: Int) = frames.followsDirectly(SourceTime(position), frames[frame])

    @Test
    fun `only the next frame follows directly also across a sync sample`() {
        assertTrue(follows(position = 200, frame = 3))
        assertTrue(follows(position = 400, frame = 5))
        assertFalse(follows(position = 200, frame = 4))
        assertFalse(follows(position = 300, frame = 3))
        assertFalse(follows(position = 900, frame = 9))
    }

    @Test
    fun `a decoded time names a frame only where one starts there`() {
        assertEquals(frames[3], frames.frameStartingAt(SourceTime(300)))
        assertNull(frames.frameStartingAt(SourceTime(350)))
    }

    @Test
    fun `preview frames fit the view and never exceed the source`() {
        assertEquals(PixelSize(1080, 694), previewSize(PixelSize(1400, 900), view = PixelSize(1080, 2000)))
        assertEquals(PixelSize(640, 360), previewSize(PixelSize(640, 360), view = PixelSize(1080, 2000)))
        assertEquals(PixelSize(446, 694), previewSize(PixelSize(900, 1400), view = PixelSize(1080, 694)))
    }

    @Test
    fun `inspection renders at the view times the scale without exceeding the output`() {
        val output = PixelSize(1920, 1080)
        val view = PixelSize(960, 540)
        assertEquals(output, previewSize(output, view, InspectionScale(2f)))
        assertEquals(view, previewSize(output, view, InspectionScale.FITTED))
        assertEquals(PixelSize(640, 360), previewSize(PixelSize(640, 360), PixelSize(1080, 2000), InspectionScale(6f)))
    }
}
