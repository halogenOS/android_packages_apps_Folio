// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone

import androidx.annotation.StringRes
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.ui.R

@get:StringRes
val Adjustment.label: Int
    get() = when (this) {
        Adjustment.EXPOSURE -> R.string.editor_exposure
        Adjustment.BRILLIANCE -> R.string.editor_brilliance
        Adjustment.HIGHLIGHTS -> R.string.editor_highlights
        Adjustment.SHADOWS -> R.string.editor_shadows
        Adjustment.CONTRAST -> R.string.editor_contrast
        Adjustment.BRIGHTNESS -> R.string.editor_brightness
        Adjustment.BLACK_POINT -> R.string.editor_black_point
        Adjustment.SATURATION -> R.string.editor_saturation
        Adjustment.VIBRANCE -> R.string.editor_vibrance
        Adjustment.WARMTH -> R.string.editor_warmth
        Adjustment.TINT -> R.string.editor_tint
        Adjustment.SHARPNESS -> R.string.editor_sharpness
        Adjustment.DEFINITION -> R.string.editor_definition
        Adjustment.NOISE_REDUCTION -> R.string.editor_noise_reduction
        Adjustment.VIGNETTE -> R.string.editor_vignette
    }

val Adjustment.scale: RulerScale get() = RulerScale.percentOf(fixedRange, halfSteps = minimum == 0f)

@get:StringRes
val FilterStyle.label: Int
    get() = when (this) {
        FilterStyle.ORIGINAL -> R.string.editor_filter_original
        FilterStyle.VIVID -> R.string.editor_filter_vivid
        FilterStyle.WARM -> R.string.editor_filter_warm
        FilterStyle.COOL -> R.string.editor_filter_cool
        FilterStyle.MONOCHROME -> R.string.editor_filter_monochrome
        FilterStyle.FADED -> R.string.editor_filter_faded
    }

val FilterState.Companion.strengthScale: RulerScale get() = RulerScale.percentOf(STRENGTH_RANGE, halfSteps = true)
