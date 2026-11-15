// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.receipts

import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.staged.TrackCodecs
import org.halogenos.apps.folio.media.encode.PlaneStrides
import org.halogenos.apps.folio.media.transport.GlRun
import org.halogenos.apps.folio.media.transport.ProbeMeasurement

private val mostFramesFirst = compareByDescending(DecodedStridesRecord::frames)
    .thenBy { it.y.rowStride }
    .thenBy { it.y.pixelStride }
    .thenBy { it.u.rowStride }
    .thenBy { it.u.pixelStride }
    .thenBy { it.v.rowStride }
    .thenBy { it.v.pixelStride }

fun TrackCodecs.toRecord(): TrackCodecsRecord = when (this) {
    is TrackCodecs.Video -> TrackCodecsRecord(
        track = track,
        stage = ExportStage.VIDEO,
        decoderName = decoder,
        encoderName = encoder,
        decodedStrides = framesByDecodedStrides
            .map { (strides, frames) ->
                DecodedStridesRecord(strides.y.toRecord(), strides.u.toRecord(), strides.v.toRecord(), frames)
            }
            .sortedWith(mostFramesFirst),
        gl = gl?.toRecord(),
    )
    is TrackCodecs.Audio -> TrackCodecsRecord(
        track = track,
        stage = ExportStage.AUDIO,
        decoderName = null,
        encoderName = encoder,
        decodedStrides = emptyList(),
        gl = null,
    )
}

fun GlRun.toRecord() = GlRunRecord(
    transports = transports,
    failedAttempts = failed.map { FailedAttemptRecord(it.transports, it.failure.kind, it.failure.message) },
    peakBytes = peak.bytes,
    frames = frameTimes.frames,
    totalNanos = frameTimes.totalNanos,
    maxNanos = frameTimes.maxNanos,
    probes = probed.map(ProbeMeasurement::toRecord),
)

private fun ProbeMeasurement.toRecord() =
    ProbeRecord(key.transport, key.codec, outcome, difference?.max, difference?.mean)

private fun PlaneStrides.toRecord() = PlaneStridesRecord(rowStride = row, pixelStride = pixel)
