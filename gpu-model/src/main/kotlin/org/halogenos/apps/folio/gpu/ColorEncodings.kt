// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer

private enum class LumaWeights(val kr: Double, val kb: Double) {
    BT601(kr = 0.299, kb = 0.114),
    BT709(kr = 0.2126, kb = 0.0722),
    BT2020(kr = 0.2627, kb = 0.0593),
}

private const val HD_HEIGHT = 720

fun ColorDescription.yuvEncoding(height: Int): YuvEncoding {
    val weights = when (standard) {
        ColorStandard.BT709 -> LumaWeights.BT709
        ColorStandard.BT601_PAL, ColorStandard.BT601_NTSC -> LumaWeights.BT601
        ColorStandard.BT2020 -> LumaWeights.BT2020
        ColorStandard.UNSPECIFIED -> if (height >= HD_HEIGHT) LumaWeights.BT709 else LumaWeights.BT601
    }
    val sampleRange = if (range == ColorRange.FULL) ColorRange.FULL else ColorRange.LIMITED
    return YuvEncoding(weights.kr, weights.kb, sampleRange)
}

fun ColorDescription.sdrYuvEncoding(coded: PixelSize): YuvEncoding? =
    yuvEncoding(coded.height).takeUnless { transfer.hdr }

val ColorDescription.dataspaceRepresentable: Boolean
    get() = standard != ColorStandard.UNSPECIFIED && range != ColorRange.UNSPECIFIED &&
        transfer != ColorTransfer.UNSPECIFIED
