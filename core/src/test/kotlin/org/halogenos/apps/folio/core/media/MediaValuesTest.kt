// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.media

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaValuesTest {
    @Test
    fun `the capture time prefers the time taken and falls back to the import time`() {
        val taken = Instant.ofEpochMilli(1_730_000_000_000)
        val added = Instant.ofEpochSecond(1_740_000_000)
        val modified = Instant.ofEpochSecond(1_750_000_000)
        assertEquals(taken, CaptureDates(taken, added, modified).captureTime)
        assertEquals(added, CaptureDates(null, added, modified).captureTime)
        assertEquals(modified, CaptureDates(null, null, modified).captureTime)
        assertEquals(null, CaptureDates(null, null, null).captureTime)
    }

    @Test
    fun `a type is parsed only from one group and one subtype`() {
        assertEquals(MimeType("image/jpeg"), MimeType.parse("image/jpeg"))
        listOf("", "image", "image/", "/jpeg", "a/b/c", "image/*").forEach {
            assertEquals(it, null, MimeType.parse(it))
        }
        assertEquals(MimeType("image/jpeg"), MimeType.parse("Image/JPEG"))
        assertEquals(MediaKind.IMAGE, MimeType("IMAGE/png").kind)
    }

    @Test
    fun `a size fits panoramas and portraits without upscaling`() {
        assertEquals(PixelSize(4_096, 819), PixelSize(20_000, 4_000).scaledToFit(4_096))
        assertEquals(PixelSize(683, 1_024), PixelSize(4_000, 6_000).scaledToFit(1_024))
        assertEquals(PixelSize(320, 240), PixelSize(320, 240).scaledToFit(4_096))
        assertEquals(PixelSize(1, 1_024), PixelSize(1, 80_000).scaledToFit(1_024))
        assertEquals(PixelSize(120, 68), PixelSize(1_920, 1_080).scaledToFit(120))
        assertEquals(PixelSize(68, 120), PixelSize(1_080, 1_920).scaledToFit(120))
    }

    @Test
    fun `a size has the proportions of itself and of its uniform scales only`() {
        val anamorphic = PixelSize(720, 576)
        assertTrue(anamorphic.hasProportionsOf(anamorphic))
        assertTrue(PixelSize(360, 288).hasProportionsOf(anamorphic))
        assertFalse(PixelSize(768, 576).hasProportionsOf(anamorphic))
        assertFalse(PixelSize(576, 720).hasProportionsOf(anamorphic))
    }
}
