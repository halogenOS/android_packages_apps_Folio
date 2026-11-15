// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

const val FIXED_POINT_UNIT = 10_000

fun Float.toFixedPoint(range: IntRange): Int {
    require(isFinite()) { "Only a finite value has a fixed-point form" }
    val scaled = coerceIn(range.first.toFloat() / FIXED_POINT_UNIT, range.last.toFloat() / FIXED_POINT_UNIT) *
        FIXED_POINT_UNIT
    return (sign(scaled) * floor(abs(scaled) + HALF)).toInt()
}

fun Int.fromFixedPoint(): Float = toFloat() / FIXED_POINT_UNIT

fun Float.fractionInFixedPoint(): Int = (this * FIXED_POINT_UNIT).roundToInt()

private const val HALF = 0.5f
