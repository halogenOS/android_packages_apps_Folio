// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPhotoOffsetsTest {
    private fun legacy(offset: Long) = MotionPhotoLayout(offset, emptyList())

    private fun container(vararg items: ContainerItem) = MotionPhotoLayout(null, items.toList())

    private fun clip(length: Long?, padding: Long? = null) =
        ContainerItem(ContainerItemKind.MOTION_CLIP, length, padding)

    private fun other(length: Long?, padding: Long? = null) = ContainerItem(ContainerItemKind.OTHER, length, padding)

    @Test
    fun `a legacy offset must fit inside the file`() {
        assertEquals(2_048L, legacy(2_048).clipOffsetFromEnd(5_000))
        assertNull(legacy(5_000).clipOffsetFromEnd(5_000))
        assertNull(legacy(15).clipOffsetFromEnd(5_000))
        assertNull(legacy(2_048).clipOffsetFromEnd(15))
    }

    @Test
    fun `a container offset counts every item from the clip on with its padding`() {
        val layout = container(other(0), clip(2_048), other(100, padding = 20))
        assertEquals(2_168L, layout.clipOffsetFromEnd(5_000))
        assertNull(layout.clipOffsetFromEnd(2_000))
    }

    @Test
    fun `a container without a readable clip has no clip`() {
        assertNull(container(other(2_048)).clipOffsetFromEnd(5_000))
        assertNull(container(clip(null)).clipOffsetFromEnd(5_000))
        assertNull(container(clip(-5)).clipOffsetFromEnd(5_000))
        assertNull(container(clip(2_048, padding = -1)).clipOffsetFromEnd(5_000))
        assertNull(MotionPhotoLayout(null, emptyList()).clipOffsetFromEnd(5_000))
    }

    @Test
    fun `an mp4 header declares a file type box that fits the clip`() {
        val header = byteArrayOf(0, 0, 0, 24, 102, 116, 121, 112, 105, 115, 111, 109, 0, 0, 0, 0)
        assertTrue(MotionPhotoOffsets.isMp4Header(header, 1_000))
        assertFalse(MotionPhotoOffsets.isMp4Header(header, 20))
        assertFalse(MotionPhotoOffsets.isMp4Header(header.copyOf(8), 1_000))
        header[7] = 0
        assertFalse(MotionPhotoOffsets.isMp4Header(header, 1_000))
    }

    @Test
    fun `an extended file type box must fit the clip`() {
        val header = byteArrayOf(0, 0, 0, 1, 102, 116, 121, 112, 0, 0, 0, 0, 0, 0, 0, 24)
        assertTrue(MotionPhotoOffsets.isMp4Header(header, 1_000))
        assertFalse(MotionPhotoOffsets.isMp4Header(header, 20))
        header[8] = -1
        assertFalse(MotionPhotoOffsets.isMp4Header(header, 1_000))
    }
}
