// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.media.codec.ColorReport
import org.halogenos.apps.folio.media.codec.ReportedColor
import org.halogenos.apps.folio.media.codec.report

class DecodedContentChanged(val difference: ContentDifference) : IllegalStateException(difference.message)

enum class ContentDifference(val message: String, val reportedPerOutput: Boolean = false) {
    SIZE("The video dimensions changed"),
    COLOR_STANDARD("The video color standard changed", reportedPerOutput = true),
    COLOR_RANGE("The video color range changed", reportedPerOutput = true),
    COLOR_TRANSFER("The video color transfer changed", reportedPerOutput = true),
    HDR_STATIC_INFO("The static HDR metadata changed"),
}

internal fun TrackFormat.Video.differenceTo(result: TrackFormat.Video): ContentDifference? =
    ContentDifference.SIZE.takeIf { size != result.size } ?: color.differenceToDecoded(result.color.report)

internal fun ColorDescription.differenceToDecoded(decoded: ReportedColor): ContentDifference? {
    val stated = report
    return when {
        !stated.standard.keptBy(decoded.standard) -> ContentDifference.COLOR_STANDARD
        !stated.range.keptBy(decoded.range) -> ContentDifference.COLOR_RANGE
        !stated.transfer.keptBy(decoded.transfer) -> ContentDifference.COLOR_TRANSFER
        else -> null
    }
}

private fun <T> ColorReport<T>.keptBy(decoded: ColorReport<T>): Boolean =
    this == ColorReport.Unstated || this == decoded
