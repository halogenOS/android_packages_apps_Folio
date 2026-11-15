// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import org.halogenos.apps.folio.core.video.MediaDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FadesTest {
    private fun fades(fadeInUs: Long, fadeOutUs: Long) = Fades(MediaDuration(fadeInUs), MediaDuration(fadeOutUs))

    @Test
    fun `fades that fit the range stay as they are`() {
        assertEquals(fades(300, 400), fades(300, 400).within(MediaDuration(1_000)))
        assertEquals(fades(600, 400), fades(600, 400).within(MediaDuration(1_000)))
    }

    @Test
    fun `a fade in is as long as the range at most`() {
        assertEquals(fades(1_000, 0), fades(5_000, 0).within(MediaDuration(1_000)))
    }

    @Test
    fun `a fade out is as long as what the fade in leaves at most`() {
        assertEquals(fades(800, 200), fades(800, 5_000).within(MediaDuration(1_000)))
        assertEquals(fades(1_000, 0), fades(5_000, 5_000).within(MediaDuration(1_000)))
    }

    @Test
    fun `a range without length allows no fade`() {
        assertEquals(fades(0, 0), fades(5_000, 5_000).within(MediaDuration.ZERO))
    }

    @Test
    fun `fades are there when either side has a length`() {
        assertFalse(Fades().any)
        assertTrue(fades(0, 1).any)
        assertTrue(fades(1, 0).any)
    }
}
