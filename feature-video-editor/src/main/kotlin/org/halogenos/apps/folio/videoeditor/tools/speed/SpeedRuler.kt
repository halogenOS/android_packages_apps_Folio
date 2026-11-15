// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.speed

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.edit.video.Rate

private const val RULER_STEPS_PER_DOUBLING = 12
private const val SHOWN_FRACTION_DIGITS = 2

internal val Rate.rulerStep: Int
    get() = (StrictMath.log(factor) / StrictMath.log(2.0) * RULER_STEPS_PER_DOUBLING).roundToInt()

internal fun rateAtRulerStep(step: Int): Rate {
    val percent = Rate.NORMAL.percent * StrictMath.pow(2.0, step.toDouble() / RULER_STEPS_PER_DOUBLING)
    return Rate(percent.roundToInt().coerceIn(Rate.RANGE))
}

internal val speedRulerScale = RulerScale(
    range = Rate(Rate.RANGE.first).rulerStep..Rate(Rate.RANGE.last).rulerStep,
    step = 1,
    unit = RULER_STEPS_PER_DOUBLING,
)

internal fun Rate.factorText(locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = SHOWN_FRACTION_DIGITS }.format(factor)
