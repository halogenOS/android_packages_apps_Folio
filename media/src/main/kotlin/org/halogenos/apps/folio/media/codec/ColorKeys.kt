// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.media.MediaFormat
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer

private const val UNSPECIFIED_COLOR_KEY_VALUE = 0

private class ColorKey<T>(private val key: String, values: Map<Int, T>) {
    private val codes = ColorCodes(UNSPECIFIED_COLOR_KEY_VALUE, values)

    fun report(format: MediaFormat): ColorReport<T> =
        if (format.containsKey(key)) codes.report(format.getInteger(key)) else ColorReport.Unstated

    fun write(format: MediaFormat, value: T) {
        val code = codes.codeOf(value)
        if (code == null) format.removeKey(key) else format.setInteger(key, code)
    }
}

private val standards = ColorKey(
    MediaFormat.KEY_COLOR_STANDARD,
    mapOf(
        MediaFormat.COLOR_STANDARD_BT709 to ColorStandard.BT709,
        MediaFormat.COLOR_STANDARD_BT601_PAL to ColorStandard.BT601_PAL,
        MediaFormat.COLOR_STANDARD_BT601_NTSC to ColorStandard.BT601_NTSC,
        MediaFormat.COLOR_STANDARD_BT2020 to ColorStandard.BT2020,
    ),
)

private val ranges = ColorKey(
    MediaFormat.KEY_COLOR_RANGE,
    mapOf(
        MediaFormat.COLOR_RANGE_FULL to ColorRange.FULL,
        MediaFormat.COLOR_RANGE_LIMITED to ColorRange.LIMITED,
    ),
)

private val transfers = ColorKey(
    MediaFormat.KEY_COLOR_TRANSFER,
    mapOf(
        MediaFormat.COLOR_TRANSFER_LINEAR to ColorTransfer.LINEAR,
        MediaFormat.COLOR_TRANSFER_SDR_VIDEO to ColorTransfer.SDR_VIDEO,
        MediaFormat.COLOR_TRANSFER_ST2084 to ColorTransfer.ST2084,
        MediaFormat.COLOR_TRANSFER_HLG to ColorTransfer.HLG,
    ),
)

val MediaFormat.reportedColor: ReportedColor
    get() = ReportedColor(standards.report(this), ranges.report(this), transfers.report(this))

val MediaFormat.colorDescription: ColorDescription
    get() = reportedColor.description

fun MediaFormat.writeColor(color: ColorDescription) {
    standards.write(this, color.standard)
    ranges.write(this, color.range)
    transfers.write(this, color.transfer)
}
