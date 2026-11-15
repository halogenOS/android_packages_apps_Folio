// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayheadTest {
    private val whole = axis(durationUs = 10_000_000, widthPx = 400f)
    private val zoomed = axis(10_000_000, 400f, window(2_000_000, 4_000_000))
    private val flagged = flagged(whole, flagWidthPx = 100f)

    private fun flagged(axis: TimelineAxis, flagWidthPx: Float) =
        geometry(
            axis,
            horizontalPaddingPx = 20f,
            stripTopPx = 16f,
            stripHeightPx = 48f,
            flagWidthPx = flagWidthPx,
            flagHeightPx = 20f,
        )

    @Test
    fun thePlayheadIsCentredOnItsPosition() {
        assertEquals(50f, clampedPlayheadXPx(axis(10_000_000, 100f), at(5_000_000), lineWidthPx = 2f), 0f)
    }

    @Test
    fun thePlayheadRemainsVisibleAtBothEnds() {
        val axis = axis(10_000_000, 100f)
        assertEquals(1f, clampedPlayheadXPx(axis, at(0), lineWidthPx = 2f), 0f)
        assertEquals(99f, clampedPlayheadXPx(axis, at(10_000_000), lineWidthPx = 2f), 0f)
        assertEquals(99f, clampedPlayheadXPx(axis, at(20_000_000), lineWidthPx = 2f), 0f)
    }

    @Test
    fun aNarrowAxisUsesItsCentreWhenTheLineIsWider() {
        assertEquals(0.5f, clampedPlayheadXPx(axis(durationUs = 1, widthPx = 1f), at(0), lineWidthPx = 2f), 0f)
    }

    @Test
    fun aPlayheadOutsideTheWindowIsNotClampedIntoIt() {
        val axis = axis(10_000_000, 100f, window(2_000_000, 4_000_000))
        assertEquals(-50f, clampedPlayheadXPx(axis, at(0), lineWidthPx = 2f), 0f)
        assertEquals(200f, clampedPlayheadXPx(axis, at(10_000_000), lineWidthPx = 2f), 0f)
        assertEquals(99f, clampedPlayheadXPx(axis, at(5_960_000), lineWidthPx = 2f), 0f)
    }

    @Test
    fun theFlagSpanIsCentredOnThePlayheadAndStaysInsideTheStrip() {
        assertEquals(150f..250f, flagged.flagSpan(at(5_000_000)))
        assertEquals(0f..100f, flagged.flagSpan(at(0)))
        assertEquals(300f..400f, flagged.flagSpan(at(10_000_000)))
    }

    @Test
    fun thePlayheadIsPlacedAlongTheAxisInsideItsLineWidthAtTheEnds() {
        assertEquals(200f, requireNotNull(flagged.playheadAxisXPx(at(5_000_000))), 0.01f)
        assertEquals(1f, requireNotNull(flagged.playheadAxisXPx(at(0))), 0.01f)
        assertEquals(399f, requireNotNull(flagged.playheadAxisXPx(at(10_000_000))), 0.01f)
    }

    @Test
    fun noFlagIsShownWhileThePlayheadIsOutOfView() {
        val hidden = flagged(zoomed, flagWidthPx = 100f)
        assertNull(hidden.flagSpan(at(8_000_000)))
        assertNull(hidden.playheadAxisXPx(at(8_000_000)))
        val whole = cuts(10_000_000)
        val part = TimelineHit.Part(whole.sections.single().source)
        assertEquals(part, hidden.hit(Offset(30f, 40f), at(8_000_000), whole))
    }

    @Test
    fun theFlagTargetGrowsDownwardToTheHitSizeAndKeepsTheFlagWhereItIsWideEnough() {
        val flag = flagged.flagBounds(at(5_000_000))
        val target = flagged.flagTargetBounds(at(5_000_000))
        assertEquals(20f, flag.height, 0f)
        assertEquals(48f, target.height, 0f)
        assertEquals(flag.left, target.left, 0f)
        assertEquals(flag.right, target.right, 0f)
        assertEquals(flag.top, target.top, 0f)
    }

    @Test
    fun aFlagNarrowerThanAHitTargetGrowsSidewaysAroundItsCentreAndStaysInsideTheStrip() {
        val narrowFlag = flagged(whole, flagWidthPx = 30f)
        val target = narrowFlag.flagTargetBounds(at(5_000_000))
        assertEquals(48f, target.width, 0f)
        assertEquals(narrowFlag.flagBounds(at(5_000_000)).center.x, target.center.x, 0.01f)
        assertEquals(20f, narrowFlag.flagTargetBounds(at(0)).left, 0f)
        assertEquals(420f, narrowFlag.flagTargetBounds(at(10_000_000)).right, 0f)
    }

    @Test
    fun aGeometryWithoutAFlagHasNoFlagTarget() {
        assertTrue(flagged(whole, flagWidthPx = 0f).flagTargetBounds(at(5_000_000)).isEmpty)
    }

    @Test
    fun aTouchBelowTheFlagInsideItsTargetOpensTheFlag() {
        val whole = cuts(10_000_000)
        assertEquals(TimelineHit.Flag, flagged.hit(Offset(220f, 10f), at(5_000_000), whole))
        assertEquals(TimelineHit.Flag, flagged.hit(Offset(190f, 40f), at(5_000_000), whole))
        val part = TimelineHit.Part(whole.sections.single().source)
        assertEquals(part, flagged.hit(Offset(190f, 50f), at(5_000_000), whole))
    }

    @Test
    fun aPartNearerThanThePlayheadKeepsItsTapInsideTheFlagTarget() {
        val splits = cuts(10_000_000, splitsUs = listOf(4_800_000, 5_000_000))
        val middle = TimelineHit.Part(splits.sections[1].source)
        assertEquals(middle, flagged.hit(Offset(214f, 40f), at(5_000_000), splits))
        assertEquals(TimelineHit.Flag, flagged.hit(Offset(214f, 10f), at(5_000_000), splits))
        assertEquals(TimelineHit.Flag, flagged.hit(Offset(222f, 40f), at(5_000_000), splits))
    }
}
