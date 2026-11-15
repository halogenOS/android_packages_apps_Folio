// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.media.PixelSize

@JvmInline
value class InspectionScale(val factor: Float) {
    init {
        require(factor.isFinite() && factor >= 1f) { "An inspection scale enlarges a frame, it is not $factor" }
    }

    companion object {
        val FITTED = InspectionScale(1f)
    }
}

fun previewSize(display: PixelSize, view: PixelSize, scale: InspectionScale = InspectionScale.FITTED): PixelSize {
    val fit = minOf(1.0, view.width.toDouble() / display.width, view.height.toDouble() / display.height)
    val inspected = minOf(1.0, fit * scale.factor)
    return PixelSize(
        (display.width * inspected).roundToInt().coerceAtLeast(1),
        (display.height * inspected).roundToInt().coerceAtLeast(1),
    )
}
