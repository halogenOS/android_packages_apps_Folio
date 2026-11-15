// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressClockTest {
    private fun ms(value: Long) = SourceTime.START + MediaDuration.ofMilliseconds(value)

    private fun ProgressClock.readAll(native: List<Long>) = native.map { read(ms(it)) }

    @Test
    fun `a resumed clock holds its origin until the native clock catches up`() {
        val clock = ProgressClock(ms(2_333))
        val native = listOf<Long>(0, 2_000, 2_332, 2_333, 2_366, 2_350, 2_400)
        val shown = listOf<Long>(2_333, 2_333, 2_333, 2_333, 2_366, 2_350, 2_400).map(::ms)
        assertEquals(shown, clock.readAll(native))
    }

    @Test
    fun `a backward seek starts a new origin below the previous one`() {
        assertEquals(ms(3_000), ProgressClock(ms(2_333)).read(ms(3_000)))
        val rewound = ProgressClock(ms(500))
        assertEquals(listOf<Long>(3_000, 500, 500, 533).map(::ms), rewound.readAll(listOf(3_000, 500, 490, 533)))
    }

    @Test
    fun `a clock started at the first frame follows the native clock`() {
        val replay = ProgressClock(SourceTime.START)
        assertEquals(listOf<Long>(0, 33, 900).map(::ms), replay.readAll(listOf(0, 33, 900)))
    }
}
