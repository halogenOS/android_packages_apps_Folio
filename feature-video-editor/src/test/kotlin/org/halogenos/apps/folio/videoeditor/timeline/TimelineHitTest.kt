// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PLAYHEAD_AT_SECOND_CUT_US = 21_000_000L

class TimelineHitTest {
    private val geometry = geometry(axis(durationUs = 1_000_000, widthPx = 100f))

    private val narrow = geometry(
        axis(durationUs = 48_000_000, widthPx = 384f),
        horizontalPaddingPx = 16f,
        stripTopPx = 24f,
        stripHeightPx = 48f,
        handleWidthPx = 12f,
    )
    private val narrowCuts = cuts(48_000_000, splitsUs = listOf(16_000_000, PLAYHEAD_AT_SECOND_CUT_US))
    private val middlePart = TimelineHit.Part(narrowCuts.sections[1].source)

    private fun narrowHit(x: Float, y: Float) = narrow.hit(Offset(x, y), at(PLAYHEAD_AT_SECOND_CUT_US), narrowCuts)

    @Test
    fun theKnobWinsOverAHandleAtTheSamePosition() {
        assertEquals(TimelineHit.Knob, geometry.hit(Offset(74f, 28f), at(500_000), cuts(1_000_000, startUs = 500_000)))
    }

    @Test
    fun aKnobAtTheTopOfTheHostKeepsItsWholeTouchHeightInsideTheHost() {
        val withoutRuler = geometry(axis(1_000_000, 100f), stripTopPx = 8f, stripHeightPx = 52f)
        val whole = cuts(1_000_000)
        assertEquals(0f, withoutRuler.knobBounds(at(500_000)).top, 0f)
        assertEquals(TimelineHit.Knob, withoutRuler.hit(Offset(74f, 46f), at(500_000), whole))
        assertEquals(TimelineHit.Part(whole.sections.single().source), withoutRuler.hit(Offset(74f, 50f), at(0), whole))
    }

    @Test
    fun theMovementAreaOfAHandleStillAllowsAPartTapAtTheSamePoint() {
        val trimmed = cuts(1_000_000, startUs = 100_000)
        val inward = Offset(44f, 60f)
        val handle = geometry.hit(inward, at(900_000), trimmed) as TimelineHit.Handle
        assertEquals(TimelineHit.Handle(TrimEdge.START), handle)
        assertEquals(trimmed.sections.single().source, geometry.partTapAt(inward, trimmed, handle))
        assertNull(geometry.partTapAt(Offset(34f, 60f), trimmed, handle))
    }

    @Test
    fun aHandleCanBeGrabbedAlongTheWholeHeightOfTheStrip() {
        val trimmed = cuts(1_000_000, startUs = 100_000, endUs = 900_000)
        assertEquals(TimelineHit.Handle(TrimEdge.START), geometry.hit(Offset(34f, 32f), at(500_000), trimmed))
        assertEquals(TimelineHit.Handle(TrimEdge.END), geometry.hit(Offset(114f, 120f), at(500_000), trimmed))
        assertEquals(TimelineHit.Ruler, geometry.hit(Offset(34f, 126f), at(500_000), trimmed))
    }

    @Test
    fun hiddenHandlesCatchNoTouch() {
        val trimmed = cuts(1_000_000, startUs = 100_000)
        assertEquals(
            TimelineHit.Part(trimmed.sections.single().source),
            geometry.hit(Offset(44f, 60f), at(900_000), trimmed, trimHandles = false),
        )
    }

    @Test
    fun aHandleIsGrabbedAcrossAWholeHitTargetThoughItsBarIsNarrow() {
        val trimmed = cuts(1_000_000, startUs = 500_000)
        val handleX = geometry.handleCenterXPx(trimmed.start)
        val half = geometry.hitSizePx / 2
        fun hit(x: Float) = geometry.hit(Offset(x, 60f), at(900_000), trimmed)
        assertEquals(TimelineHit.Handle(TrimEdge.START), hit(handleX - half + 1f))
        assertEquals(TimelineHit.Handle(TrimEdge.START), hit(handleX + half - 1f))
        assertNotEquals(TimelineHit.Handle(TrimEdge.START), hit(handleX - half - 1f))
    }

    @Test
    fun aHandleUnderThePlayheadTrimsWhereTheKnobReachesIntoTheStrip() {
        val trimmed = cuts(1_000_000, startUs = 500_000)
        val handleX = geometry.handleCenterXPx(trimmed.start)
        val inside = Offset(handleX, geometry.stripTopPx + 1f)
        assertEquals(TimelineHit.Handle(TrimEdge.START), geometry.hit(inside, trimmed.start, trimmed))
        assertEquals(TimelineHit.Knob, geometry.hit(Offset(handleX, geometry.stripTopPx - 1f), trimmed.start, trimmed))
    }

    @Test
    fun partsComeBeforeTheStripAndRulerFallback() {
        val whole = cuts(1_000_000)
        assertEquals(TimelineHit.Part(whole.sections.single().source), geometry.hit(Offset(74f, 60f), at(0), whole))
        assertEquals(TimelineHit.Ruler, geometry.hit(Offset(2f, 2f), at(0), whole))
        assertNull(geometry.partAt(Offset(74f, 2f), whole))
    }

    @Test
    fun aKnobOrHandleOutsideTheVisibleWindowCatchesNoTouch() {
        val zoomed = geometry(axis(1_000_000, 100f, window(100_000, 500_000)))
        val trimmed = cuts(1_000_000, startUs = 90_000)
        val part = TimelineHit.Part(trimmed.sections.single().source)
        assertEquals(part, zoomed.hit(Offset(30f, 40f), at(95_000), trimmed))
        assertEquals(TimelineHit.Knob, zoomed.hit(Offset(30f, 28f), at(100_000), trimmed))
    }

    @Test
    fun aNarrowPartNextToThePlayheadIsTappedAtItsCentre() {
        assertTrue(narrow.knobBounds(at(PLAYHEAD_AT_SECOND_CUT_US)).contains(Offset(164f, 44f)))
        assertEquals(middlePart, narrowHit(164f, 44f))
        assertEquals(middlePart, narrowHit(164f, 60f))
    }

    @Test
    fun theKnobKeepsItsTargetWhereNoPartIsNearer() {
        assertEquals(TimelineHit.Knob, narrowHit(184f, 44f))
        assertEquals(TimelineHit.Knob, narrowHit(176f, 44f))
        assertEquals(TimelineHit.Knob, narrowHit(204f, 44f))
        assertEquals(TimelineHit.Knob, narrowHit(164f, 20f))
    }

    @Test
    fun theKnobWinsATieWithTheCentreOfThePartUnderIt() {
        val whole = cuts(1_000_000)
        assertEquals(TimelineHit.Knob, geometry.hit(Offset(74f, 40f), at(500_000), whole))
        assertEquals(TimelineHit.Knob, geometry.hit(Offset(79f, 40f), at(500_000), whole))
    }

    @Test
    fun theRulerBandEndsAtTheTopOfTheStrip() {
        assertTrue(geometry.aboveStrip(Offset(74f, 27f)))
        assertFalse(geometry.aboveStrip(Offset(74f, 28f)))
    }

    @Test
    fun aFitTimelineKeepsDrawnAndTapWidthsEqual() {
        val splits = cuts(10_000_000, splitsUs = listOf(4_000_000, 4_200_000, 4_400_000))
        val target = timelinePartTargets(axis(10_000_000, 100f), splits, 48f)[1]
        assertEquals(2f, target.widthPx, 0f)
        assertEquals(target.widthPx, target.tapWidthPx, 0f)
        assertEquals(target.leftPx, target.tapLeftPx, 0f)
    }

    @Test
    fun aZoomedTimelineCentresTheMinimumTapTargetOnTheVisiblePart() {
        val splits = cuts(10_000_000, splitsUs = listOf(4_000_000, 4_200_000, 4_400_000))
        val target = timelinePartTargets(axis(10_000_000, 100f, window(4_000_000, 1_000_000)), splits, 48f)[0]
        assertEquals(interval(4_000_000, 4_200_000), target.section.source)
        assertEquals(1, target.index)
        assertEquals(20f, target.widthPx, 0f)
        assertEquals(48f, target.tapWidthPx, 0f)
        assertEquals(target.centerXPx, target.tapLeftPx + target.tapWidthPx / 2, 0f)
    }

    @Test
    fun overlappingTapTargetsChooseTheNearestVisiblePartCentre() {
        val splits = cuts(10_000_000, splitsUs = listOf(4_000_000, 4_200_000, 4_400_000))
        val zoomed = geometry(axis(10_000_000, 100f, window(4_000_000, 1_000_000)))
        assertEquals(interval(4_200_000, 4_400_000), zoomed.partAt(Offset(53f, 60f), splits))
    }
}
