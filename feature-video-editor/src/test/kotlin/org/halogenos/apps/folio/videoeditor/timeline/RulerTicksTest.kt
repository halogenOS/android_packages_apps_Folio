// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import java.util.Locale
import org.halogenos.apps.folio.core.video.MediaDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulerTicksTest {
    private val second = 1_000_000L

    private fun scale(majorUs: Long, minorUs: Long) = TimeRulerScale(MediaDuration(majorUs), MediaDuration(minorUs))

    @Test
    fun theScaleIsTheFinestWhoseLabelsFitTheirGap() {
        val chosen = TimeRulerScale.finestFitting(span(60 * second), axisWidthPx = 600f, gapPx = 10f) { 30f }
        assertEquals(scale(5 * second, second), chosen)
    }

    @Test
    fun aWiderLabelChoosesACoarserScale() {
        val narrow = TimeRulerScale.finestFitting(span(60 * second), 600f, 10f) { 30f }
        val wide = TimeRulerScale.finestFitting(span(60 * second), 600f, 10f) { 70f }
        assertTrue(wide.major > narrow.major)
    }

    @Test
    fun theCoarsestScaleAppliesWhenNoneIsWideEnough() {
        val chosen = TimeRulerScale.finestFitting(span(100 * 3_600 * second), axisWidthPx = 100f, gapPx = 10f) { 50f }
        assertEquals(span(3_600 * second), chosen.major)
    }

    @Test
    fun ticksStartAtTheFirstMultipleInsideTheViewAndMarkMajorOnes() {
        val ticks = rulerTicks(interval(3 * second, 12 * second), scale(5 * second, second))
        assertEquals((3L..12L).map { at(it * second) }, ticks.map { it.time })
        assertEquals(listOf(5L, 10L), ticks.filter { it.major }.map { it.time.us / second })
    }

    @Test
    fun aMajorTickAtTheStartOfTheViewIsKept() {
        val ticks = rulerTicks(interval(0, 2 * second), scale(second, 500_000))
        assertEquals(listOf(true, false, true, false, true), ticks.map { it.major })
    }

    @Test
    fun aVeryLongViewKeepsTheTickCountBounded() {
        assertTrue(rulerTicks(interval(0, 10_000 * second), scale(100_000, 20_000)).size <= 400)
    }

    @Test
    fun labelsShowWholeSecondsAndTenthsBelowOneSecondScales() {
        assertEquals("1:05", rulerLabel(at(65 * second), scale(5 * second, second), Locale.ROOT))
        assertEquals("1:02:03", rulerLabel(at(3_723 * second), scale(60 * second, 10 * second), Locale.ROOT))
        assertEquals("0:01.5", rulerLabel(at(1_500_000), scale(500_000, 100_000), Locale.ROOT))
        assertEquals("0:01,5", rulerLabel(at(1_500_000), scale(500_000, 100_000), Locale.GERMANY))
    }

    @Test
    fun theLabelsNearTheFlagAreFoundByTheirPosition() {
        val labels = listOf(0f..40f, 100f..130f, 180f..220f)
        assertEquals(setOf(1), labelsNearFlag(labels, 60f..160f, gapPx = 0f))
        assertEquals(setOf(0, 1, 2), labelsNearFlag(labels, 60f..160f, gapPx = 30f))
        assertTrue(labelsNearFlag(labels, null, gapPx = 30f).isEmpty())
    }

    @Test
    fun aLabelThatTheFlagOverlapsOrComesWithinTheGapOfIsNear() {
        assertTrue(labelNearFlag(40f..70f, 60f..160f, gapPx = 0f))
        assertTrue(labelNearFlag(100f..130f, 60f..160f, gapPx = 0f))
        assertTrue(labelNearFlag(150f..190f, 60f..160f, gapPx = 0f))
        assertTrue(labelNearFlag(0f..55f, 60f..160f, gapPx = 10f))
        assertTrue(labelNearFlag(165f..200f, 60f..160f, gapPx = 10f))
        assertFalse(labelNearFlag(0f..40f, 60f..160f, gapPx = 10f))
        assertFalse(labelNearFlag(180f..220f, 60f..160f, gapPx = 10f))
    }
}
