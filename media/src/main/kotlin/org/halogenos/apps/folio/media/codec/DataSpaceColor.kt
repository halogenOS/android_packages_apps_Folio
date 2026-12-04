// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.hardware.DataSpace
import android.media.MediaFormat
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer

private val dataSpaceStandards = ColorCodes(
    DataSpace.STANDARD_UNSPECIFIED,
    mapOf(
        DataSpace.STANDARD_BT709 to ColorStandard.BT709,
        DataSpace.STANDARD_BT601_625 to ColorStandard.BT601_PAL,
        DataSpace.STANDARD_BT601_525 to ColorStandard.BT601_NTSC,
        DataSpace.STANDARD_BT2020 to ColorStandard.BT2020,
    ),
)

private val dataSpaceRanges = ColorCodes(
    DataSpace.RANGE_UNSPECIFIED,
    mapOf(
        DataSpace.RANGE_FULL to ColorRange.FULL,
        DataSpace.RANGE_LIMITED to ColorRange.LIMITED,
    ),
)

private val dataSpaceTransfers = ColorCodes(
    DataSpace.TRANSFER_UNSPECIFIED,
    mapOf(
        DataSpace.TRANSFER_LINEAR to ColorTransfer.LINEAR,
        DataSpace.TRANSFER_SMPTE_170M to ColorTransfer.SDR_VIDEO,
        DataSpace.TRANSFER_ST2084 to ColorTransfer.ST2084,
        DataSpace.TRANSFER_HLG to ColorTransfer.HLG,
    ),
)

private fun dataSpaceColor(dataSpace: Int): ReportedColor = ReportedColor(
    dataSpaceStandards.report(DataSpace.getStandard(dataSpace)),
    dataSpaceRanges.report(DataSpace.getRange(dataSpace)),
    dataSpaceTransfers.report(DataSpace.getTransfer(dataSpace)),
)

fun MediaFormat.colorRenderedIn(dataSpace: Int): ReportedColor = dataSpaceColor(dataSpace) orIfUnstated reportedColor
