// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tone

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.fromFixedPoint

@Serializable
data class ColorState(@Required val values: Map<Adjustment, Int> = emptyMap()) : ModuleState {
    init {
        require(values.all { (adjustment, value) -> value != 0 && value in adjustment.fixedRange }) {
            "Colour values are stored when set, inside their range"
        }
    }

    val tones: Boolean get() = values.keys.any { !it.detail }

    val details: Boolean get() = values.keys.any(Adjustment::detail)

    operator fun get(adjustment: Adjustment): Int = values[adjustment] ?: 0

    fun amount(adjustment: Adjustment): Float = this[adjustment].fromFixedPoint()

    fun with(adjustment: Adjustment, value: Int): ColorState {
        require(value in adjustment.fixedRange) { "$value lies outside the range of $adjustment" }
        return ColorState(if (value == 0) values - adjustment else values + (adjustment to value))
    }

    fun withEstimate(estimate: ColorState): ColorState =
        ESTIMATED.fold(with(Adjustment.BRIGHTNESS, 0)) { state, adjustment ->
            state.with(adjustment, estimate[adjustment])
        }

    companion object {
        val ESTIMATED: Set<Adjustment> = setOf(
            Adjustment.EXPOSURE,
            Adjustment.SHADOWS,
            Adjustment.HIGHLIGHTS,
            Adjustment.VIBRANCE,
            Adjustment.WARMTH,
            Adjustment.TINT,
        )
    }
}
