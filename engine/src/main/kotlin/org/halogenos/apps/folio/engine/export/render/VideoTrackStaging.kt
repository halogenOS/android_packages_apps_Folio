// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.engine.export.plan.ExpectedTrack
import org.halogenos.apps.folio.engine.export.plan.ExportPlanner
import org.halogenos.apps.folio.engine.export.plan.RenderRequest
import org.halogenos.apps.folio.engine.export.progress.ExportRestartReason
import org.halogenos.apps.folio.engine.export.progress.ExportRetryReason
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportStageSpan
import org.halogenos.apps.folio.engine.export.progress.ExportStageTotals
import org.halogenos.apps.folio.engine.export.progress.ExportWorkload
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.media.container.MuxedTrack
import org.halogenos.apps.folio.media.container.PacketSpool
import org.halogenos.apps.folio.media.decode.DecodedContentChanged
import org.halogenos.apps.folio.media.decode.DecoderChoice
import org.halogenos.apps.folio.media.decode.DecoderProbe
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.NoUsableDecoder
import org.halogenos.apps.folio.media.decode.PlannedDecoding
import org.halogenos.apps.folio.media.decode.ProbeOutput
import org.halogenos.apps.folio.media.decode.plan.DecodeMismatch
import org.halogenos.apps.folio.media.decode.plan.DecodePlan
import org.halogenos.apps.folio.media.decode.probeDecoder
import org.halogenos.apps.folio.media.encode.EncodeTransport
import org.halogenos.apps.folio.media.encode.VideoTrackJob
import org.halogenos.apps.folio.media.encode.encodeFromSurface
import org.halogenos.apps.folio.media.encode.encodePlanes
import org.halogenos.apps.folio.media.remux.RemuxFailure
import org.halogenos.apps.folio.media.remux.SampleRemuxer
import org.halogenos.apps.folio.media.transport.GlEncodeEvents
import org.halogenos.apps.folio.media.transport.encodeThroughGl
import org.halogenos.apps.folio.media.transport.entersGlAsPlanes

internal class VideoTrackStaging(
    private val export: ExportTrackContext,
    private val track: FileTrack,
    private val decoded: TrackFormat.Video,
    private val request: RenderRequest,
    private val expected: ExpectedTrack.Video,
    private val spool: PacketSpool,
) {
    private val context = export.context
    private val source = export.source
    private val codecs = export.codecs
    private val meter = export.meter
    private val plan = request.plan
    private val timeline = plan.timeline
    private val side = ShortSide.of(plan.video.geometry.frame)

    suspend fun remuxOrEncode(switchToEncoding: () -> Unit): StagedTrack {
        val remuxer = SampleRemuxer(context, source, track, timeline, spool)
        return try {
            val copied = ExportStageSpan(meter, ExportStage.VIDEO, remuxer.sampleCount.toLong())
            val check = RemuxCheck(export, track, timeline)
            StagedTrack.Remuxed(remuxer.remux(copied), check).also { meter.identify(ExportWorkload.Remuxed(side)) }
        } catch (failure: RemuxFailure) {
            switchToEncoding()
            spool.discard()
            encode()
        }
    }

    suspend fun encode(): StagedTrack.Encoded {
        val (transport, probe) = probedTransport(ExportPlanner.transport(plan, decoded))
        val decoders = when (transport) {
            EncodeTransport.PLANE -> DecoderChoice(images = probe.decoder, surface = null)
            EncodeTransport.SURFACE -> DecoderChoice(images = null, surface = probe.decoder)
            EncodeTransport.GL -> DecoderChoice(images = imageDecoder(), surface = probe.decoder)
        }
        return try {
            encodeBy(DecodePlan.of(track.samples, timeline.plan), transport, probe, decoders)
        } catch (mismatch: DecodeMismatch) {
            val total = ExportStageTotals.decodedOutputs(DecodePlan.Full, track.samples) + expected.frames.size
            meter.restart(ExportStage.VIDEO, ExportRestartReason.FULL_DECODE, total)
            encodeBy(DecodePlan.Full, transport, probe, decoders)
        }
    }

    private suspend fun probedTransport(planned: EncodeTransport): Pair<EncodeTransport, DecoderProbe> =
        try {
            planned to codecs.budget.probeDecoder(context, source, track, planned.probedOutput)
        } catch (changed: DecodedContentChanged) {
            val surface = planned.throughSurface
            if (!changed.difference.reportedPerOutput || surface == planned) throw changed
            warn("The decoded planes state another color than the source, so frames pass a surface", changed)
            surface to codecs.budget.probeDecoder(context, source, track, surface.probedOutput)
        }

    private suspend fun imageDecoder(): DeviceDecoder? {
        if (!decoded.entersGlAsPlanes) return null
        return try {
            codecs.budget.probeDecoder(context, source, track, ProbeOutput.PLANE).decoder
        } catch (unreadable: NoUsableDecoder) {
            warn("No decoder gives readable planes, so frames enter through the external sampler", unreadable)
            null
        } catch (changed: DecodedContentChanged) {
            if (!changed.difference.reportedPerOutput) throw changed
            warn("The decoded planes state another color than the source, so frames enter sampled", changed)
            null
        }
    }

    private suspend fun encodeBy(
        decodePlan: DecodePlan,
        transport: EncodeTransport,
        probe: DecoderProbe,
        decoders: DecoderChoice,
    ): StagedTrack.Encoded {
        val decodedFrames = ExportStageSpan(
            meter,
            ExportStage.VIDEO,
            ExportStageTotals.decodedOutputs(decodePlan, track.samples),
        )
        val encodedFrames = ExportStageSpan(meter, ExportStage.VIDEO, expected.frames.size.toLong())
        val events = Events(decodedFrames, encodedFrames)
        val job = VideoTrackJob(
            content = probe.format,
            output = request.output,
            video = plan.video,
            expected = expected.frames,
            end = timeline.end,
            encoders = codecs.encoders,
            decoding = PlannedDecoding(
                context,
                source,
                track,
                codecs.budget,
                timeline,
                expected.frames,
                decodePlan,
                decoders,
                decodedFrames,
            ),
            staging = SpooledTrackStaging(spool),
        )
        val (run, gl) = when (transport) {
            EncodeTransport.PLANE -> job.encodePlanes(events) to null
            EncodeTransport.SURFACE -> job.encodeFromSurface(events) to null
            EncodeTransport.GL -> job.encodeThroughGl(codecs.gl, decoded.size, events).let { it.codecs to it.gl }
        }
        decodedFrames.finish()
        encodedFrames.finish()
        val muxed = MuxedTrack.Video(spool, run.encoded.format, metadata = track.format, end = timeline.duration)
        return StagedTrack.Encoded(muxed, run, gl)
    }

    private inner class Events(private val decodedFrames: ExportStageSpan, private val encodedFrames: ExportStageSpan) :
        GlEncodeEvents {

        override fun encoderChosen(transport: EncodeTransport, encoder: String) =
            meter.identify(ExportWorkload.Encoded(transport, encoder, side))

        override fun operatingRateRetried() = meter.retried(ExportStage.VIDEO, ExportRetryReason.OPERATING_RATE)

        override fun encoderReplaced() = startOver(ExportRestartReason.ENCODER)

        override fun transportReplaced() = startOver(ExportRestartReason.TRANSPORT)

        override fun samplesEncoded(count: Int) = encodedFrames.reach(count.toLong())

        private fun startOver(reason: ExportRestartReason) {
            meter.restart(ExportStage.VIDEO, reason, decodedFrames.total + encodedFrames.total)
            decodedFrames.startOver()
            encodedFrames.startOver()
        }
    }
}
