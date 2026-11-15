// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.output

import kotlin.time.Duration
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.output.OutputAdjustment
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.edit.output.OutputRemedy
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.engine.export.plan.ExportRoute
import org.halogenos.apps.folio.engine.export.plan.StoragePreflightResult

internal data class OutputSummary(val shortSide: ShortSide, val frameRate: FrameRate?, val codec: VideoCodec?)

internal sealed interface SheetOutput {
    data class Resolving(val previous: Writable?) : SheetOutput

    data class Unwritable(
        val requested: OutputPreset.Custom,
        val summary: OutputSummary,
        val remedies: List<OutputRemedy>,
    ) : SheetOutput

    data class Writable(
        val summary: OutputSummary,
        val size: ByteSize,
        val free: ByteSize,
        val preflight: StoragePreflightResult,
        val timeNeeded: Duration?,
        val route: ExportRoute,
        val resolution: OutputResolution.Writable,
        val custom: OutputPreset.Custom,
    ) : SheetOutput {
        val softwareOnly: Boolean get() = resolution.output.softwareOnly

        val codecChanged: Boolean get() = OutputAdjustment.CodecChanged in resolution.adjustments

        val lossless: Boolean get() = route != ExportRoute.ENCODE

        val storageShare: Float
            get() = if (free == ByteSize.ZERO) 1f else (size.bytes.toFloat() / free.bytes).coerceIn(0f, 1f)

        val needed: ByteSize? get() = preflight.required.takeUnless { preflight.allowed }
    }
}

internal val SheetOutput.lastWritable: SheetOutput.Writable?
    get() = when (this) {
        is SheetOutput.Writable -> this
        is SheetOutput.Resolving -> previous
        is SheetOutput.Unwritable -> null
    }

internal val SheetOutput.customStart: OutputPreset.Custom?
    get() = (this as? SheetOutput.Unwritable)?.requested ?: lastWritable?.custom
