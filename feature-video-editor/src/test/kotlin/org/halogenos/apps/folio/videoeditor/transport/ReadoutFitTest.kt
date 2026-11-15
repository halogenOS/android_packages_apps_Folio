// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadoutFitTest {
    private fun content(width: Int, height: Int): (Float) -> IntSize = { scale ->
        IntSize((width * scale).roundToInt(), (height * scale).roundToInt())
    }

    @Test
    fun contentThatFitsKeepsItsFullSize() {
        assertEquals(1f, requireNotNull(largestFittingScale(IntSize(100, 40), content(100, 40))), 0f)
    }

    @Test
    fun contentShrinksToTheLargestStepThatFits() {
        assertEquals(0.88f, requireNotNull(largestFittingScale(IntSize(100, 56), content(100, 64))), 0.001f)
        assertEquals(0.9f, requireNotNull(largestFittingScale(IntSize(90, 56), content(100, 40))), 0.001f)
    }

    @Test
    fun contentNeverShrinksBelowTheFloor() {
        assertEquals(MIN_LABEL_SCALE, requireNotNull(largestFittingScale(IntSize(80, 56), content(100, 40))), 0.001f)
        assertNull(largestFittingScale(IntSize(79, 56), content(100, 40)))
        assertNull(largestFittingScale(IntSize(100, 40), content(100, 60)))
    }

    @Test
    fun aReadoutKeepsItsLabelWhileTheLabelledLayoutFits() {
        val fit = fitReadout(IntSize(100, 56), withLabel = content(90, 50), withoutLabel = content(90, 30))
        assertTrue(fit.showsLabel)
        assertEquals(1f, fit.scale, 0f)
    }

    @Test
    fun aReadoutDropsItsLabelBeforeItShrinksBelowTheFloor() {
        val fit = fitReadout(IntSize(100, 56), withLabel = content(90, 90), withoutLabel = content(90, 64))
        assertFalse(fit.showsLabel)
        assertEquals(0.88f, fit.scale, 0.001f)
    }

    @Test
    fun aReadoutThatFitsInNeitherLayoutTakesTheOneThatOverflowsLessAtTheFloor() {
        val withoutLabel = fitReadout(IntSize(50, 56), withLabel = content(100, 50), withoutLabel = content(70, 40))
        assertFalse(withoutLabel.showsLabel)
        assertEquals(MIN_LABEL_SCALE, withoutLabel.scale, 0f)
        val withLabel = fitReadout(IntSize(50, 56), withLabel = content(70, 50), withoutLabel = content(100, 40))
        assertTrue(withLabel.showsLabel)
        assertEquals(MIN_LABEL_SCALE, withLabel.scale, 0f)
    }
}
