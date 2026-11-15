// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineSnapTest {
    private val axis = axis(durationUs = 1_000_000, widthPx = 1_000f)

    private fun snap(targets: List<Long>, radiusPx: Float = 10f) = TimelineSnap(axis, targets.map(::at), radiusPx)

    @Test
    fun theNearestTargetInsideTheRadiusSuppliesTheSnappedTime() {
        val result = snap(listOf(0, 100_000, 500_000, 1_000_000)).snap(at(104_000))
        assertEquals(at(100_000), result.time)
        assertEquals(at(100_000), result.target)
    }

    @Test
    fun theRadiusIsInclusiveAndTimesOutsideItRemainUnchanged() {
        val snapping = snap(listOf(100_000))
        assertEquals(at(100_000), snapping.snap(at(90_000)).target)
        assertEquals(at(100_000), snapping.snap(at(110_000)).target)
        val outside = snapping.snap(at(89_999))
        assertEquals(at(89_999), outside.time)
        assertNull(outside.target)
    }

    @Test
    fun equalDistancesChooseTheEarlierTargetRegardlessOfInputOrder() {
        assertEquals(at(100_000), snap(listOf(200_000, 100_000), radiusPx = 50f).snap(at(150_000)).target)
    }

    @Test
    fun theExcludedHandleTargetDoesNotCaptureItsOwnDrag() {
        assertEquals(at(105_000), snap(listOf(100_000, 105_000)).snap(at(100_000), excluding = at(100_000)).target)
        val withoutAlternative = snap(listOf(100_000)).snap(at(100_000), excluding = at(100_000))
        assertEquals(at(100_000), withoutAlternative.time)
        assertNull(withoutAlternative.target)
    }

    @Test
    fun snappedAndUnsnappedTimesStayWithinTheSourceDuration() {
        val snapping = snap(listOf(0, 1_000_000))
        assertEquals(at(0), snapping.snap(at(0)).time)
        assertEquals(at(1_000_000), snapping.snap(at(2_000_000)).time)
        assertEquals(at(1_000_000), snapping.snap(at(2_000_000)).target)
        assertEquals(at(1_000_000), snap(listOf(1_500_000)).snap(at(995_000)).target)
    }

    @Test
    fun noTargetsLeaveTheRequestedTimeUntouched() {
        val result = snap(emptyList()).snap(at(100_000))
        assertEquals(at(100_000), result.time)
        assertNull(result.target)
    }

    @Test
    fun duplicateAndOutOfOrderTargetsBehaveAsOneSortedSet() {
        val snapping = snap(listOf(500_000, 100_000, 500_000, 900_000, 100_000))
        assertEquals(at(500_000), snapping.snap(at(499_000)).target)
        assertEquals(at(900_000), snapping.snap(at(890_000)).target)
    }

    @Test
    fun playheadTargetsIncludeTrimmedEndsCutsAndKeyframes() {
        val cuts = cuts(1_000_000, startUs = 100_000, endUs = 900_000, splitsUs = listOf(500_000))
        val snapping = TimelineSnap(axis, snapTargets(cuts, listOf(at(250_000), at(500_000))), radiusPx = 10f)
        assertEquals(at(100_000), snapping.snap(at(105_000)).target)
        assertEquals(at(250_000), snapping.snap(at(245_000)).target)
        assertEquals(at(900_000), snapping.snap(at(895_000)).target)
    }

    @Test
    fun aNewTargetFollowsTargetIdentityRatherThanDragUpdates() {
        val snapping = snap(listOf(100_000, 200_000), radiusPx = 20f)
        val first = snapping.snap(at(96_000))
        val sameTarget = snapping.snap(at(104_000))
        val changedTarget = snapping.snap(at(196_000))
        val unsnapped = snapping.snap(at(500_000))
        assertTrue(first.isNewTarget(null))
        assertFalse(sameTarget.isNewTarget(first))
        assertTrue(changedTarget.isNewTarget(sameTarget))
        assertFalse(unsnapped.isNewTarget(changedTarget))
        assertTrue(first.isNewTarget(unsnapped))
    }
}
