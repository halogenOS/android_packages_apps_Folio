// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.edit

import java.util.HexFormat
import org.halogenos.apps.folio.edit.Argb

const val HEX_COLOR_PREFIX = "#"

fun parseHexColor(text: String): Argb? {
    val hex = text.trim().removePrefix(HEX_COLOR_PREFIX)
    if (hex.length != RGB_DIGITS || hex.any { it.digitToIntOrNull(HEXADECIMAL) == null }) return null
    return Argb(OPAQUE or hex.toInt(HEXADECIMAL))
}

fun hexColorDigits(typed: String): String =
    typed.filter { it.digitToIntOrNull(HEXADECIMAL) != null }.take(RGB_DIGITS).uppercase()

fun Argb.toHexDigits(): String = HexFormat.of().withUpperCase().toHexDigits(value).takeLast(RGB_DIGITS)

private const val RGB_DIGITS = 6
private const val HEXADECIMAL = 16
private const val OPAQUE = 0xff000000.toInt()
