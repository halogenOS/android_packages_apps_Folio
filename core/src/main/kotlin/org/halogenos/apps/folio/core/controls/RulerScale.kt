// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.controls

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val SHOWN_BOUND = 100

data class RulerScale(val range: IntRange, val step: Int, val unit: Int) {
    init {
        require(step > 0 && unit > 0) { "A ruler steps and shows in positive units" }
        require(range.first < range.last && (range.last - range.first) % step == 0) {
            "A ruler range $range is a whole number of $step steps"
        }
    }

    val intervals: Int get() = (range.last - range.first) / step

    val shownRange: ClosedFloatingPointRange<Float> get() = shown(range.first)..shown(range.last)

    fun position(value: Int): Float = (value.coerceIn(range) - range.first).toFloat() / step

    fun index(value: Int): Int = position(value).roundToInt()

    fun value(index: Int): Int = range.first + index.coerceIn(0, intervals) * step

    fun quantize(value: Int): Int = value(index(value))

    fun accepted(shown: Int, candidate: Int): Int? = quantize(candidate).takeIf { it != shown }

    fun stepped(from: Int, direction: Int): Int = value(index(from) + direction)

    fun shown(value: Int): Float = value.toFloat() / unit

    fun fromShown(shown: Float): Int? =
        shown.takeIf(Float::isFinite)?.let { quantize((it.coerceIn(shownRange) * unit).roundToLong().toInt()) }

    companion object {
        fun percentOf(range: IntRange, halfSteps: Boolean): RulerScale {
            val unit = maxOf(abs(range.first), abs(range.last)) / SHOWN_BOUND
            return RulerScale(range, step = if (halfSteps) unit / 2 else unit, unit = unit)
        }
    }
}
