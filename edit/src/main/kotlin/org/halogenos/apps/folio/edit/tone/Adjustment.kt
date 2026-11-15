// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tone

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT

@Serializable
enum class Adjustment(val minimum: Float, val maximum: Float, val detail: Boolean = false) {
    @SerialName("exposure")
    EXPOSURE(-1f, 1f),

    @SerialName("brilliance")
    BRILLIANCE(-1f, 1f),

    @SerialName("highlights")
    HIGHLIGHTS(-1f, 1f),

    @SerialName("shadows")
    SHADOWS(-1f, 1f),

    @SerialName("contrast")
    CONTRAST(-1f, 1f),

    @SerialName("brightness")
    BRIGHTNESS(-0.5f, 0.5f),

    @SerialName("blackPoint")
    BLACK_POINT(-1f, 1f),

    @SerialName("saturation")
    SATURATION(-1f, 1f),

    @SerialName("vibrance")
    VIBRANCE(-1f, 1f),

    @SerialName("warmth")
    WARMTH(-1f, 1f),

    @SerialName("tint")
    TINT(-1f, 1f),

    @SerialName("sharpness")
    SHARPNESS(0f, 1f, detail = true),

    @SerialName("definition")
    DEFINITION(0f, 1f, detail = true),

    @SerialName("noiseReduction")
    NOISE_REDUCTION(0f, 1f, detail = true),

    @SerialName("vignette")
    VIGNETTE(0f, 1f),
    ;

    val range: ClosedFloatingPointRange<Float> get() = minimum..maximum

    val fixedRange: IntRange
        get() = (minimum * FIXED_POINT_UNIT).roundToInt()..(maximum * FIXED_POINT_UNIT).roundToInt()
}
