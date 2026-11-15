// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EditorTokensTest {
    @Test
    fun aLargerFontScaleIsLimited() {
        val larger = Density(2f, fontScale = EditorType.FONT_SCALE_LIMIT * 2)
        assertEquals(EditorType.FONT_SCALE_LIMIT, larger.withFontScaleLimit().fontScale, 0f)
        assertEquals(EditorType.FONT_SCALE_FIXED, larger.withFontScaleLimit(EditorType.FONT_SCALE_FIXED).fontScale, 0f)
    }

    @Test
    fun aSmallerFontScaleIsKept() {
        val smaller = EditorType.FONT_SCALE_LIMIT / 2
        assertEquals(smaller, Density(2f, fontScale = smaller).withFontScaleLimit().fontScale, 0f)
    }

    @Test
    fun theDensityIsKept() {
        assertEquals(2.625f, Density(2.625f, fontScale = 2f).withFontScaleLimit().density, 0f)
    }

    @Test
    fun theFontScaleThatFitsSeveralLinesIsTheSlotOverTheirHeights() {
        assertEquals(1.2f, fontScaleFitting(48.dp, listOf(24.sp, 16.sp)), 0.0001f)
        assertEquals(2f, fontScaleFitting(48.dp, listOf(24.sp)), 0f)
    }

    @Test
    fun aLineHeightThatIsNotInSpIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { fontScaleFitting(48.dp, listOf(24.sp, 1.5f.em)) }
    }

    @Test
    fun noLineHeightIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { fontScaleFitting(48.dp, emptyList()) }
    }
}
