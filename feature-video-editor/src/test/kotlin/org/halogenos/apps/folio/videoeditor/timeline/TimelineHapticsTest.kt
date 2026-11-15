// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineHapticsTest {
    @Test
    fun aSnapTicksOncePerNewTargetAndAgainAfterLeavingIt() {
        val haptics = TimelineHaptics()
        val first = SnapResult(at(10), at(10))
        assertEquals(TimelineHaptic.SNAP, haptics.snap(first))
        assertNull(haptics.snap(SnapResult(at(10), at(10))))
        assertEquals(TimelineHaptic.SNAP, haptics.snap(SnapResult(at(20), at(20))))
        assertNull(haptics.snap(SnapResult(at(15), null)))
        assertEquals(TimelineHaptic.SNAP, haptics.snap(first))
    }

    @Test
    fun frameTicksFollowChangesOnlyWhileFrameTicksAreVisible() {
        val haptics = TimelineHaptics(initialFrame = at(10))
        assertEquals(TimelineHaptic.FRAME_STEP, haptics.frameStep(at(20), ticksVisible = true))
        assertNull(haptics.frameStep(at(20), ticksVisible = true))
        assertEquals(TimelineHaptic.FRAME_STEP, haptics.frameStep(at(30), ticksVisible = true))
        assertNull(haptics.frameStep(at(40), ticksVisible = false))
        assertNull(haptics.frameStep(at(50), ticksVisible = true))
        assertEquals(TimelineHaptic.FRAME_STEP, haptics.frameStep(at(60), ticksVisible = true))
    }

    @Test
    fun theTrimLimitTicksOnlyWhenEnteringTheLimit() {
        val haptics = TimelineHaptics()
        assertNull(haptics.trimLimit(false))
        assertEquals(TimelineHaptic.TRIM_LIMIT, haptics.trimLimit(true))
        assertNull(haptics.trimLimit(true))
        assertNull(haptics.trimLimit(false))
        assertEquals(TimelineHaptic.TRIM_LIMIT, haptics.trimLimit(true))
    }
}
