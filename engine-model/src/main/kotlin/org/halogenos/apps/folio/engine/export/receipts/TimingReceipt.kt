// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.receipts

import java.util.UUID
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.engine.export.progress.ExportRestart
import org.halogenos.apps.folio.engine.export.progress.ExportRetry
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageMeasurement
import org.halogenos.apps.folio.gpu.GlFailureKind
import org.halogenos.apps.folio.gpu.GlTransports
import org.halogenos.apps.folio.media.transport.FastTransport
import org.halogenos.apps.folio.media.transport.ProbeOutcome

private const val RECEIPT_VERSION = 1

@Serializable
data class StageRecord(
    val stage: ExportStage,
    val elapsedNanos: Long,
    val units: Long,
    val bytes: Long,
    val wallShareNanos: Long,
    val concurrentJobs: Int,
)

@Serializable
data class PlaneStridesRecord(val rowStride: Int, val pixelStride: Int)

@Serializable
data class DecodedStridesRecord(
    val y: PlaneStridesRecord,
    val u: PlaneStridesRecord,
    val v: PlaneStridesRecord,
    val frames: Long,
)

@Serializable
data class FailedAttemptRecord(val transports: GlTransports, val kind: GlFailureKind, val failure: String?)

@Serializable
data class ProbeRecord(
    val transport: FastTransport,
    val codec: String,
    val outcome: ProbeOutcome,
    val max: Int?,
    val mean: Double?,
)

@Serializable
data class GlRunRecord(
    val transports: GlTransports,
    val failedAttempts: List<FailedAttemptRecord>,
    val peakBytes: Long,
    val frames: Int,
    val totalNanos: Long,
    val maxNanos: Long,
    val probes: List<ProbeRecord>,
)

@Serializable
data class TrackCodecsRecord(
    val track: Int,
    val stage: ExportStage,
    val decoderName: String?,
    val encoderName: String?,
    val decodedStrides: List<DecodedStridesRecord>,
    val gl: GlRunRecord?,
)

@Serializable
data class TimingReceipt(
    val version: Int,
    val id: String,
    val elapsedNanos: Long,
    val stages: List<StageRecord>,
    val restarts: List<ExportRestart>,
    val retries: List<ExportRetry>,
    val codecs: List<TrackCodecsRecord>,
) {
    companion object {
        fun of(
            id: UUID,
            elapsed: Duration,
            measurements: List<ExportStageMeasurement>,
            restarts: List<ExportRestart>,
            retries: List<ExportRetry>,
            codecs: List<TrackCodecsRecord>,
        ): TimingReceipt? = measurements.takeIf { it.isNotEmpty() }?.let {
            TimingReceipt(
                version = RECEIPT_VERSION,
                id = id.toString(),
                elapsedNanos = elapsed.inWholeNanoseconds,
                stages = measurements.map(ExportStageMeasurement::toRecord),
                restarts = restarts,
                retries = retries,
                codecs = codecs,
            )
        }
    }
}

private fun ExportStageMeasurement.toRecord() = StageRecord(
    stage = stage,
    elapsedNanos = elapsed.inWholeNanoseconds,
    units = units,
    bytes = bytes.bytes,
    wallShareNanos = wallShare.inWholeNanoseconds,
    concurrentJobs = (elapsed / wallShare).roundToInt(),
)
