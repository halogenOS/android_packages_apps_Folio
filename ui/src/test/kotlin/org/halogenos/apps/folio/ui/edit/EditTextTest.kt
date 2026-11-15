// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.edit

import java.util.Locale
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.Argb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditTextTest {
    private val german = Locale.GERMANY

    @Test
    fun `exact input reads microseconds without rounding through milliseconds`() {
        assertEquals(SourceTime(33_367), parseVideoTime("0.033367", Locale.ROOT))
        assertEquals(SourceTime(1_500_000), parseVideoTime(" 1.5 ", Locale.ROOT))
        assertEquals("0.033367", exactVideoTime(SourceTime(33_367), Locale.ROOT))
        assertEquals("2", exactVideoTime(SourceTime(2_000_000), Locale.ROOT))
    }

    @Test
    fun `the decimal separator of the locale is read and written`() {
        assertEquals(SourceTime(1_500_000), parseVideoTime("1,5", german))
        assertEquals("1,5", exactVideoTime(SourceTime(1_500_000), german))
        assertNull(parseVideoTime("1,5", Locale.ROOT))
    }

    @Test
    fun `only the decimal separator of the locale is read`() {
        assertNull(parseVideoTime("1.5", german))
        assertNull(parseVideoTime("1.000,5", german))
        assertNull(parseVideoTime("1,000.5", Locale.ROOT))
    }

    @Test
    fun `input that is no exact time is refused`() {
        for (text in listOf("NaN", "9223372036854775808", "0.0000001", "-1", "+1")) {
            assertNull(text, parseVideoTime(text, Locale.ROOT))
        }
    }

    @Test
    fun `custom colors match the documented syntax`() {
        assertEquals(Argb(0xff000000.toInt()), parseHexColor("#000000"))
        assertEquals(Argb(0xffaabbcc.toInt()), parseHexColor("aabbCC"))
        assertNull(parseHexColor("#abc"))
        assertNull(parseHexColor("#12345x"))
        assertNull(parseHexColor("#00112233"))
        assertNull(parseHexColor("-12345"))
    }

    @Test
    fun `typed colour text keeps six hexadecimal digits and a colour reads back as its digits`() {
        assertEquals("12345A", hexColorDigits("#12x34 5ab"))
        assertEquals("A0B1C2", hexColorDigits("a0b1c2ff"))
        assertEquals("FF3B30", Argb(0xffff3b30.toInt()).toHexDigits())
        assertEquals(Argb(0xffff3b30.toInt()), parseHexColor(Argb(0xffff3b30.toInt()).toHexDigits()))
    }
}
