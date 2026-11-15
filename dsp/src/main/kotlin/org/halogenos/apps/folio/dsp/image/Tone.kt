// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import org.halogenos.apps.folio.dsp.checkNativeSuccess
import org.halogenos.apps.folio.dsp.nativeCode
import org.halogenos.apps.folio.edit.tone.ColorState
import org.halogenos.apps.folio.edit.tone.FilterState

fun ArgbImage.adjustTone(color: ColorState, filter: FilterState) {
    if (!color.tones && !filter.renders) return
    ImageNative.adjustTone(
        pixels = bytes,
        width = width,
        height = height,
        amounts = color.nativeAmounts(),
        filterStyle = filter.style.nativeCode,
        filterStrength = filter.strengthValue,
    ).checkNativeSuccess()
}
