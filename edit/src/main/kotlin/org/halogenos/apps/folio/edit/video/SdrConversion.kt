// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

enum class SdrConversion {
    NONE,
    TEN_BIT_SDR,
    HDR_TONE_MAP,
}

val TrackFormat.Video.conversionWhenRendered: SdrConversion
    get() = when {
        color.standard == ColorStandard.BT2020 && hdr -> SdrConversion.HDR_TONE_MAP
        layout == DecodedLayout.TEN_BIT_420 && color.standard == ColorStandard.BT709 &&
            color.transfer == ColorTransfer.SDR_VIDEO -> SdrConversion.TEN_BIT_SDR
        else -> SdrConversion.NONE
    }
