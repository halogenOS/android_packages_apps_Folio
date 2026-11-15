// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.kotlin.time

import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds

fun Duration.toClockTime(locale: Locale): String {
    require(!isNegative()) { "A clock time cannot be negative: $this" }
    return toComponents { hours, minutes, seconds, _ ->
        if (hours > 0) String.format(locale, "%d:%02d:%02d", hours, minutes, seconds)
        else String.format(locale, "%d:%02d", minutes, seconds)
    }
}

fun Duration.toMillisecondClockTime(locale: Locale): String {
    require(!isNegative()) { "A clock time cannot be negative: $this" }
    val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
    return toComponents { hours, minutes, seconds, nanoseconds ->
        val milliseconds = nanoseconds.nanoseconds.inWholeMilliseconds
        if (hours > 0) String.format(locale, "%d:%02d:%02d%c%03d", hours, minutes, seconds, separator, milliseconds)
        else String.format(locale, "%02d:%02d%c%03d", minutes, seconds, separator, milliseconds)
    }
}
