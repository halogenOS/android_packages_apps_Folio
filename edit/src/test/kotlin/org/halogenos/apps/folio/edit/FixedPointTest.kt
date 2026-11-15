// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FixedPointTest {
    @Test
    fun `rounding is half away from zero and clamped to the control range`() {
        assertEquals(1, 0.00005f.toFixedPoint(-10_000..10_000))
        assertEquals(-1, (-0.00005f).toFixedPoint(-10_000..10_000))
        assertEquals(0, (-0.000049f).toFixedPoint(-10_000..10_000))
        assertEquals(5_000, 2f.toFixedPoint(-5_000..5_000))
        assertThrows(IllegalArgumentException::class.java) { Float.NaN.toFixedPoint(-10_000..10_000) }
    }
}
