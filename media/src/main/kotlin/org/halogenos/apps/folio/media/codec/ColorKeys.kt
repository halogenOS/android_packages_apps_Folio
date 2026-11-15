// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.media.MediaFormat
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer

private class ColorKey<T>(val key: String, val unspecified: T, val values: Map<Int, T>) {
    fun read(format: MediaFormat): T =
        if (format.containsKey(key)) values[format.getInteger(key)] ?: unspecified else unspecified

    fun write(format: MediaFormat, value: T) {
        val code = values.entries.firstOrNull { it.value == value }?.key
        if (code == null) format.removeKey(key) else format.setInteger(key, code)
    }
}

private val standards = ColorKey(
    MediaFormat.KEY_COLOR_STANDARD,
    ColorStandard.UNSPECIFIED,
    mapOf(
        MediaFormat.COLOR_STANDARD_BT709 to ColorStandard.BT709,
        MediaFormat.COLOR_STANDARD_BT601_PAL to ColorStandard.BT601_PAL,
        MediaFormat.COLOR_STANDARD_BT601_NTSC to ColorStandard.BT601_NTSC,
        MediaFormat.COLOR_STANDARD_BT2020 to ColorStandard.BT2020,
    ),
)

private val ranges = ColorKey(
    MediaFormat.KEY_COLOR_RANGE,
    ColorRange.UNSPECIFIED,
    mapOf(
        MediaFormat.COLOR_RANGE_FULL to ColorRange.FULL,
        MediaFormat.COLOR_RANGE_LIMITED to ColorRange.LIMITED,
    ),
)

private val transfers = ColorKey(
    MediaFormat.KEY_COLOR_TRANSFER,
    ColorTransfer.UNSPECIFIED,
    mapOf(
        MediaFormat.COLOR_TRANSFER_LINEAR to ColorTransfer.LINEAR,
        MediaFormat.COLOR_TRANSFER_SDR_VIDEO to ColorTransfer.SDR_VIDEO,
        MediaFormat.COLOR_TRANSFER_ST2084 to ColorTransfer.ST2084,
        MediaFormat.COLOR_TRANSFER_HLG to ColorTransfer.HLG,
    ),
)

val MediaFormat.colorDescription: ColorDescription
    get() = ColorDescription(standards.read(this), ranges.read(this), transfers.read(this))

fun MediaFormat.writeColor(color: ColorDescription) {
    standards.write(this, color.standard)
    ranges.write(this, color.range)
    transfers.write(this, color.transfer)
}
