// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tone

import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.fromFixedPoint

@Serializable
enum class FilterStyle {
    @SerialName("original")
    ORIGINAL,

    @SerialName("vivid")
    VIVID,

    @SerialName("warm")
    WARM,

    @SerialName("cool")
    COOL,

    @SerialName("monochrome")
    MONOCHROME,

    @SerialName("faded")
    FADED,
}

@Serializable
data class FilterState(
    @Required val style: FilterStyle = FilterStyle.ORIGINAL,
    @Required val strength: Int = FIXED_POINT_UNIT,
) : ModuleState {
    init {
        require(strength in STRENGTH_RANGE) { "A filter strength lies in $STRENGTH_RANGE" }
    }

    val strengthValue: Float get() = strength.fromFixedPoint()

    val renders: Boolean get() = style != FilterStyle.ORIGINAL && strength > 0

    companion object {
        val STRENGTH_RANGE = 0..FIXED_POINT_UNIT
    }
}
