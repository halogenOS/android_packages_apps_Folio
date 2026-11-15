// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.controls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulerScaleTest {
    private val signed = RulerScale.percentOf(-10_000..10_000, halfSteps = false)
    private val brightness = RulerScale.percentOf(-5_000..5_000, halfSteps = false)
    private val positive = RulerScale.percentOf(0..10_000, halfSteps = true)
    private val straighten = RulerScale(-4_500..4_500, step = 10, unit = 100)

    @Test
    fun everyTickIsOneShownStepAndIndicesOutsideTheRangeStopAtItsEnds() {
        for ((scale, shownStep) in listOf(signed to 1f, brightness to 1f, positive to 0.5f, straighten to 0.1f)) {
            for (tick in 1..scale.intervals) {
                assertEquals(shownStep, scale.shown(scale.value(tick)) - scale.shown(scale.value(tick - 1)), 0.0001f)
            }
            assertEquals(scale.range.first, scale.value(-1))
            assertEquals(scale.range.last, scale.value(scale.intervals + 1))
        }
        assertEquals(-100f..100f, brightness.shownRange)
    }

    @Test
    fun aValueBetweenTicksKeepsItsPositionUntilItIsAdjusted() {
        assertEquals(27.5f, positive.position(1_375), 0.0001f)
        assertEquals(1_400, positive.quantize(1_375))
        assertEquals(1_350, positive.value(positive.index(1_400) - 1))
        assertEquals(0, positive.quantize(-1))
        assertEquals(10_000, positive.quantize(20_000))
    }

    @Test
    fun shownProgressIsReadBackOnTheNearestTickAndNotANumberIsRefused() {
        assertEquals(1_250, brightness.fromShown(25f))
        assertEquals(1_250, brightness.fromShown(24.7f))
        assertEquals(5_000, brightness.fromShown(500f))
        assertNull(brightness.fromShown(Float.NaN))
    }

    @Test
    fun repeatedStepsReturnToExactlyZero() {
        val up = (1..25).fold(0) { value, _ -> straighten.stepped(value, 1) }
        assertEquals(250, up)
        assertEquals(0, (1..25).fold(up) { value, _ -> straighten.stepped(value, -1) })
    }

    @Test
    fun aRequestForTheShownTickIsNoChange() {
        assertEquals(1_250, brightness.accepted(shown = 0, candidate = 1_230))
        assertNull(brightness.accepted(shown = 1_250, candidate = 1_230))
        assertEquals(5_000, brightness.accepted(shown = 1_250, candidate = 10_000))
        assertNull(brightness.accepted(shown = 5_000, candidate = 20_000))
    }
}
