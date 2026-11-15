// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.testing.result
import org.halogenos.apps.folio.edit.testing.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FrameTimingTest {
    @Test
    fun `rotations are whole quarter turns`() {
        assertEquals(Rotation.DEGREES_270, Rotation.of(-90))
        assertEquals(Rotation.DEGREES_90, Rotation.of(450))
        assertThrows(IllegalArgumentException::class.java) { Rotation.of(45) }
    }

    @Test
    fun `a frame slot is the floor of the result time in frames`() {
        val thirty = FrameRate(30)
        assertEquals(0L, thirty.slot(result(33_333)))
        assertEquals(1L, thirty.slot(result(33_334)))
        assertEquals(30L * 100_000, thirty.slot(result(seconds(100_000))))
    }

    @Test
    fun `an average frame rate rounds the frames per second and stays positive`() {
        assertEquals(FrameRate(15), FrameRate.averageOf(30, MediaDuration.ofSeconds(2)))
        assertEquals(FrameRate(1), FrameRate.averageOf(1, MediaDuration.ofSeconds(10)))
    }
}
