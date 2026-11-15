// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.geometry

import androidx.annotation.StringRes
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.edit.geometry.CropAdjustment
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.ui.R

private const val STRAIGHTEN_STEP = 10
private const val CENTI_DEGREES = 100

@get:StringRes
val CropAspect.label: Int
    get() = when (this) {
        CropAspect.FREEFORM -> R.string.editor_aspect_freeform
        CropAspect.ORIGINAL -> R.string.editor_aspect_original
        CropAspect.SQUARE -> R.string.editor_aspect_square
        CropAspect.PORTRAIT_3_4 -> R.string.editor_aspect_portrait
        CropAspect.LANDSCAPE_4_3 -> R.string.editor_aspect_landscape
        CropAspect.LANDSCAPE_16_9 -> R.string.editor_aspect_widescreen
    }

@get:StringRes
val CropAdjustment.label: Int
    get() = when (this) {
        CropAdjustment.STRAIGHTEN -> R.string.editor_straighten
        CropAdjustment.VERTICAL -> R.string.editor_perspective_vertical
        CropAdjustment.HORIZONTAL -> R.string.editor_perspective_horizontal
    }

val CropAdjustment.scale: RulerScale
    get() = when (this) {
        CropAdjustment.STRAIGHTEN -> RulerScale(range, step = STRAIGHTEN_STEP, unit = CENTI_DEGREES)
        CropAdjustment.VERTICAL, CropAdjustment.HORIZONTAL -> RulerScale.percentOf(range, halfSteps = false)
    }
