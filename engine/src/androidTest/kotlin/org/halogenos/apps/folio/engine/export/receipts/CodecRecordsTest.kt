// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.receipts

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.gpu.FailedAttempt
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.GlFailureKind
import org.halogenos.apps.folio.gpu.GlTransports
import org.halogenos.apps.folio.gpu.InputTransport
import org.halogenos.apps.folio.gpu.OutputTransport
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.media.decode.compare.SampleDifference
import org.halogenos.apps.folio.media.transport.FastTransport
import org.halogenos.apps.folio.media.transport.FrameTimingSummary
import org.halogenos.apps.folio.media.transport.GlRun
import org.halogenos.apps.folio.media.transport.ProbeKey
import org.halogenos.apps.folio.media.transport.ProbeMeasurement
import org.halogenos.apps.folio.media.transport.ProbeOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodecRecordsTest {
    @Test
    fun aGlRunRecordsItsTransportsFailedAttemptsPeakFrameTimesAndProbes() {
        val fast = GlTransports(InputTransport.OES, OutputTransport.ENCODER_SURFACE, WorkingFormat.RGBA16F)
        val planes = GlTransports(InputTransport.PLANE, OutputTransport.PLANE, WorkingFormat.RGBA16F)
        val bt709 = ColorDescription(ColorStandard.BT709, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)
        val run = GlRun(
            planes,
            listOf(FailedAttempt(fast, GlFailure.OutOfMemory.Driver("glTexImage2D"))),
            FrameTimingSummary.NONE.adding(3_000).adding(5_000).adding(1_000),
            ByteSize(4_096),
            listOf(
                ProbeMeasurement(
                    ProbeKey(FastTransport.OES_INPUT, "c2.example.avc.decoder", bt709),
                    SampleDifference(max = 1, mean = 0.25),
                    ProbeOutcome.ACCEPTED,
                ),
                ProbeMeasurement(
                    ProbeKey(FastTransport.ENCODER_SURFACE, "c2.example.avc.encoder", bt709),
                    difference = null,
                    ProbeOutcome.UNDECIDED,
                ),
            ),
        )

        val record = run.toRecord()

        assertEquals(planes, record.transports)
        val failed = record.failedAttempts.single()
        assertEquals(OutputTransport.ENCODER_SURFACE, failed.transports.output)
        assertEquals(GlFailureKind.RUN, failed.kind)
        assertEquals("glTexImage2D ran out of GPU memory", failed.failure)
        assertEquals(4_096L, record.peakBytes)
        assertEquals(3, record.frames)
        assertEquals(9_000L, record.totalNanos)
        assertEquals(5_000L, record.maxNanos)
        val (accepted, undecided) = record.probes
        val decoder = "c2.example.avc.decoder"
        assertEquals(ProbeRecord(FastTransport.OES_INPUT, decoder, ProbeOutcome.ACCEPTED, 1, 0.25), accepted)
        assertEquals(ProbeOutcome.UNDECIDED, undecided.outcome)
        assertNull(undecided.max)
    }
}
