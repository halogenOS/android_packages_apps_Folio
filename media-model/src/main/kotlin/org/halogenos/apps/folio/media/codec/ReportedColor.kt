// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer

sealed interface ColorReport<out T> {
    data object Unstated : ColorReport<Nothing>

    data object Unrecognized : ColorReport<Nothing>

    data class Stated<out T>(val value: T) : ColorReport<T>
}

infix fun <T> ColorReport<T>.orIfUnstated(fallback: ColorReport<T>): ColorReport<T> =
    if (this == ColorReport.Unstated) fallback else this

data class ReportedColor(
    val standard: ColorReport<ColorStandard>,
    val range: ColorReport<ColorRange>,
    val transfer: ColorReport<ColorTransfer>,
) {
    val description: ColorDescription
        get() = ColorDescription(
            standard.valueOr(ColorStandard.UNSPECIFIED),
            range.valueOr(ColorRange.UNSPECIFIED),
            transfer.valueOr(ColorTransfer.UNSPECIFIED),
        )

    infix fun orIfUnstated(fallback: ReportedColor): ReportedColor = ReportedColor(
        standard orIfUnstated fallback.standard,
        range orIfUnstated fallback.range,
        transfer orIfUnstated fallback.transfer,
    )
}

val ColorDescription.report: ReportedColor
    get() = ReportedColor(
        standard.reportUnless(ColorStandard.UNSPECIFIED),
        range.reportUnless(ColorRange.UNSPECIFIED),
        transfer.reportUnless(ColorTransfer.UNSPECIFIED),
    )

infix fun ColorDescription.completedBy(decoded: ReportedColor): ColorDescription =
    (report orIfUnstated decoded).description

private fun <T> T.reportUnless(unspecified: T): ColorReport<T> =
    if (this == unspecified) ColorReport.Unstated else ColorReport.Stated(this)

private fun <T> ColorReport<T>.valueOr(unspecified: T): T = (this as? ColorReport.Stated)?.value ?: unspecified
