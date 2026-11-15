// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.kotlin.time

import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DurationTest {
    @Test
    fun `below one hour shows minutes and seconds`() {
        assertEquals("0:00", Duration.ZERO.toClockTime(Locale.ROOT))
        assertEquals("4:07", (4.minutes + 7.seconds).toClockTime(Locale.ROOT))
        assertEquals("59:59", (59.minutes + 59.seconds + 999.milliseconds).toClockTime(Locale.ROOT))
    }

    @Test
    fun `from one hour on shows hours minutes and seconds`() {
        assertEquals("1:00:00", 1.hours.toClockTime(Locale.ROOT))
        assertEquals("27:03:09", (27.hours + 3.minutes + 9.seconds).toClockTime(Locale.ROOT))
    }

    @Test
    fun `digits follow the locale`() {
        assertEquals("٤:٠٧", (4.minutes + 7.seconds).toClockTime(Locale.forLanguageTag("ar-EG")))
    }

    @Test
    fun `negative duration is refused`() {
        assertThrows(IllegalArgumentException::class.java) { (-1).seconds.toClockTime(Locale.ROOT) }
        assertThrows(IllegalArgumentException::class.java) { (-1).seconds.toMillisecondClockTime(Locale.ROOT) }
    }

    @Test
    fun `millisecond time below one hour pads minutes`() {
        assertEquals("00:00.000", Duration.ZERO.toMillisecondClockTime(Locale.ROOT))
        assertEquals("16:16.016", (16.minutes + 16.seconds + 16_016.microseconds).toMillisecondClockTime(Locale.ROOT))
        assertEquals("59:59.999", 3_599_999_999.microseconds.toMillisecondClockTime(Locale.ROOT))
    }

    @Test
    fun `millisecond time shows unpadded hours from one hour and truncates milliseconds`() {
        assertEquals("1:00:00.000", 1.hours.toMillisecondClockTime(Locale.ROOT))
        assertEquals("1:02:03.004", 3_723_004_000.microseconds.toMillisecondClockTime(Locale.ROOT))
        assertEquals("25:00:00.000", 25.hours.toMillisecondClockTime(Locale.ROOT))
        assertEquals("1:00:00.000", 3_600_000_999.microseconds.toMillisecondClockTime(Locale.ROOT))
    }

    @Test
    fun `millisecond time separates milliseconds with the decimal separator of the locale`() {
        assertEquals("00:01,500", 1_500.milliseconds.toMillisecondClockTime(Locale.GERMANY))
        assertEquals("1:00:00,250", (1.hours + 250.milliseconds).toMillisecondClockTime(Locale.GERMANY))
    }
}
