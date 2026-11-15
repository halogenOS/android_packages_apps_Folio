// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineAxisTest {
    private val whole = axis(durationUs = 10_000_000, widthPx = 500f)
    private val zoomed = axis(10_000_000, 500f, window(2_000_000, 4_000_000))

    @Test
    fun positionsAndTimesMapAcrossTheWholeAxis() {
        assertEquals(at(0), whole.timeAt(0f))
        assertEquals(at(5_000_000), whole.timeAt(250f))
        assertEquals(at(10_000_000), whole.timeAt(500f))
        assertEquals(0f, whole.xAt(at(0)), 0f)
        assertEquals(250f, whole.xAt(at(5_000_000)), 0f)
        assertEquals(500f, whole.xAt(at(10_000_000)), 0f)
    }

    @Test
    fun mappingClampsToTheSourceDurationAndAxisEdges() {
        assertEquals(at(0), whole.timeAt(-20f))
        assertEquals(at(10_000_000), whole.timeAt(520f))
        assertEquals(500f, whole.xAt(at(20_000_000)), 0f)
    }

    @Test
    fun fractionalPixelPositionsRoundToTheNearestMicrosecond() {
        val fractional = axis(durationUs = 10, widthPx = 3f)
        assertEquals(at(2), fractional.timeAt(0.5f))
        assertEquals(at(5), fractional.timeAt(1.5f))
        assertEquals(at(8), fractional.timeAt(2.5f))
    }

    @Test
    fun signedPixelOffsetsSupportTotalDeltaFromTouchDown() {
        assertEquals(200_000L, whole.offsetAt(10f))
        assertEquals(-200_000L, whole.offsetAt(-10f))
    }

    @Test
    fun aWindowMapsItsOwnSpanAndLeavesOutsidePositionsOutsideTheAxis() {
        assertEquals(at(2_000_000), zoomed.timeAt(0f))
        assertEquals(at(4_000_000), zoomed.timeAt(250f))
        assertEquals(at(6_000_000), zoomed.timeAt(500f))
        assertEquals(250f, zoomed.xAt(at(4_000_000)), 0f)
        assertEquals(-250f, zoomed.xAt(at(0)), 0f)
        assertEquals(1_000f, zoomed.xAt(at(10_000_000)), 0f)
        assertEquals(80_000L, zoomed.offsetAt(10f))
    }

    @Test
    fun aWindowClipsIntervalsAndCullsOutsideTimes() {
        assertEquals(interval(2_000_000, 3_000_000), zoomed.clip(interval(1_000_000, 3_000_000)))
        assertNull(zoomed.clip(interval(6_000_000, 7_000_000)))
        assertTrue(zoomed.isVisible(at(6_000_000)))
        assertFalse(zoomed.isVisible(at(6_000_001)))
    }
}
