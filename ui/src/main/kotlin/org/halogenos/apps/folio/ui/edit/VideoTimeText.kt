// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.edit

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.ParsePosition
import java.util.Locale
import org.halogenos.apps.folio.core.video.SourceTime

private const val MICROSECOND_DIGITS = 6

private fun Locale.secondsFormat() = DecimalFormat("0", DecimalFormatSymbols.getInstance(this)).apply {
    maximumFractionDigits = MICROSECOND_DIGITS
    isParseBigDecimal = true
}

fun parseVideoTime(text: String, locale: Locale): SourceTime? {
    val input = text.trim()
    val position = ParsePosition(0)
    val seconds = locale.secondsFormat().parse(input, position) as? BigDecimal
    if (seconds == null || position.index != input.length || seconds.signum() < 0) return null
    return seconds.movePointRight(MICROSECOND_DIGITS).toExactLong()?.let(::SourceTime)
}

private fun BigDecimal.toExactLong(): Long? =
    takeIf { stripTrailingZeros().scale() <= 0 && toBigInteger().bitLength() < Long.SIZE_BITS }?.toLong()

fun exactVideoTime(time: SourceTime, locale: Locale): String =
    locale.secondsFormat().format(BigDecimal.valueOf(time.us, MICROSECOND_DIGITS))
