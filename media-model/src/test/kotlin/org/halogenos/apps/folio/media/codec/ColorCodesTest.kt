// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import org.halogenos.apps.folio.edit.video.ColorStandard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ColorCodesTest {
    private val codes = ColorCodes(UNSPECIFIED, mapOf(BT709 to ColorStandard.BT709, BT2020 to ColorStandard.BT2020))

    @Test
    fun theUnspecifiedCodeStatesNothing() {
        assertEquals(ColorReport.Unstated, codes.report(UNSPECIFIED))
    }

    @Test
    fun aListedCodeStatesItsValue() {
        assertEquals(ColorReport.Stated(ColorStandard.BT2020), codes.report(BT2020))
    }

    @Test
    fun aCodeOutsideTheListIsUnrecognized() {
        assertEquals(ColorReport.Unrecognized, codes.report(NOT_LISTED))
    }

    @Test
    fun aValueIsWrittenAsItsCodeAndAValueWithoutCodeAsNone() {
        assertEquals(BT709, codes.codeOf(ColorStandard.BT709))
        assertNull(codes.codeOf(ColorStandard.BT601_PAL))
    }

    @Test
    fun theUnspecifiedCodeCannotStateAValue() {
        assertThrows(IllegalArgumentException::class.java) {
            ColorCodes(UNSPECIFIED, mapOf(UNSPECIFIED to ColorStandard.BT709))
        }
    }

    @Test
    fun aValueCannotHaveTwoCodes() {
        assertThrows(IllegalArgumentException::class.java) {
            ColorCodes(UNSPECIFIED, mapOf(BT709 to ColorStandard.BT709, BT2020 to ColorStandard.BT709))
        }
    }

    private companion object {
        const val UNSPECIFIED = 0
        const val BT709 = 1
        const val BT2020 = 6
        const val NOT_LISTED = 91
    }
}
