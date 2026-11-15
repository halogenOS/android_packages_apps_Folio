// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import org.halogenos.apps.folio.dsp.checkNativeSuccess
import org.halogenos.apps.folio.edit.tone.ColorState

fun ArgbImage.enhanceDetail(color: ColorState) {
    if (!color.details) return
    ImageNative.enhanceDetail(pixels = bytes, width = width, height = height, amounts = color.nativeAmounts())
        .checkNativeSuccess()
}
