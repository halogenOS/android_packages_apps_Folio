// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.dsp.NativeFailure
import org.halogenos.apps.folio.dsp.checkNativeSuccess
import org.halogenos.apps.folio.dsp.nativeCode
import org.halogenos.apps.folio.edit.toFixedPoint
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState

private const val COLOR_ESTIMATE_LONG_SIDE = 1024

val PixelSize.colorEstimateSize: PixelSize get() = scaledToFit(COLOR_ESTIMATE_LONG_SIDE)

fun ArgbImage.estimateColor(): ColorState? {
    val amounts = ByteBuffer.allocateDirect(Adjustment.entries.size * Double.SIZE_BYTES).order(ByteOrder.nativeOrder())
    val status = ImageNative.estimateColor(pixels = bytes, width = width, height = height, amounts = amounts)
    return when (status) {
        NativeFailure.NOTHING_OPAQUE.code -> null
        else -> {
            status.checkNativeSuccess()
            ColorState.ESTIMATED.fold(ColorState()) { state, adjustment ->
                val amount = amounts.getDouble(adjustment.nativeCode * Double.SIZE_BYTES).toFloat()
                state.with(adjustment, amount.toFixedPoint(adjustment.fixedRange))
            }
        }
    }
}
