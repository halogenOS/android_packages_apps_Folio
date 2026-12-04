// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import android.media.MediaCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.gpu.AcceptedTransports
import org.halogenos.apps.folio.gpu.GlCapabilities
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.GlFailureKind
import org.halogenos.apps.folio.gpu.GlTransports
import org.halogenos.apps.folio.gpu.InputTransport
import org.halogenos.apps.folio.gpu.OutputTransport
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.YuvPlanes
import org.halogenos.apps.folio.gpu.dataspaceRepresentable
import org.halogenos.apps.folio.gpu.gl.FrameGraph
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.PlaneInput
import org.halogenos.apps.folio.gpu.gl.ReadbackTarget
import org.halogenos.apps.folio.gpu.gl.copyFrom
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.media.codec.colorDescription
import org.halogenos.apps.folio.media.codec.isPermanentCodecFailure
import org.halogenos.apps.folio.media.decode.DecoderOutput
import org.halogenos.apps.folio.media.decode.NoUsableDecoder
import org.halogenos.apps.folio.media.decode.RetainedFrame
import org.halogenos.apps.folio.media.decode.compare.SampleDifference
import org.halogenos.apps.folio.media.decode.compare.SampleDifferences
import org.halogenos.apps.folio.media.encode.EncodedVideo
import org.halogenos.apps.folio.media.encode.EncoderCandidate
import org.halogenos.apps.folio.media.encode.EncoderCandidateFailure
import org.halogenos.apps.folio.media.encode.EncoderSession

private const val PROBE_FRAMES = 8
private const val RGBA_SAMPLES = 4
private const val RGB_SAMPLES = 3

val Exception.probeOutcome: ProbeOutcome?
    get() = when (this) {
        is GlFailure.UnexpectedFrame -> ProbeOutcome.REJECTED
        is GlFailure -> if (kind == GlFailureKind.DEVICE) ProbeOutcome.REJECTED else ProbeOutcome.UNDECIDED
        is EncoderCandidateFailure.NoInputImage -> ProbeOutcome.REJECTED
        is EncoderCandidateFailure.FirstOutput -> if (unusable) ProbeOutcome.REJECTED else ProbeOutcome.UNDECIDED
        is EncoderCandidateFailure.NotStarted -> ProbeOutcome.UNDECIDED
        is MediaCodec.CodecException ->
            if (isPermanentCodecFailure) ProbeOutcome.REJECTED else ProbeOutcome.UNDECIDED
        is NoUsableDecoder -> ProbeOutcome.UNDECIDED
        else -> null
    }

class ProbedEncoders(val surface: EncoderCandidate, val planes: EncoderCandidate)

class TransportProbe(
    private val track: GlTrack,
    private val gl: GlExport,
    private val capabilities: GlCapabilities,
    private val operatingRateRetried: () -> Unit,
) {
    private val frames = minOf(PROBE_FRAMES, track.job.expected.size)
    private val measured = mutableListOf<ProbeMeasurement>()

    val measurements: List<ProbeMeasurement> get() = measured.toList()

    suspend fun accepted(
        color: ColorDescription,
        outputColor: ColorDescription,
        format: WorkingFormat,
        externalOnly: Boolean,
        oesDecoder: String?,
        encoders: ProbedEncoders?,
    ): AcceptedTransports {
        if (!color.dataspaceRepresentable || !outputColor.dataspaceRepresentable) return AcceptedTransports.NONE
        val oesInput = oesDecoder != null && if (externalOnly) {
            accepted(ProbeKey.oesInput(oesDecoder, color, externalOnly = true)) {
                verifyExternalInput(format)
                ProbeMeasurement(it, difference = null, ProbeOutcome.ACCEPTED)
            }
        } else {
            compared(ProbeKey.oesInput(oesDecoder, color, externalOnly = false)) { compareInputs(format) }
        }
        val encoderSurface = (!externalOnly || oesInput) && encoders != null &&
            compared(ProbeKey.encoderSurface(encoders.surface.encoder.name, outputColor, externalOnly)) {
                compareOutputs(encoders, outputColor, format, externalOnly)
            }
        return AcceptedTransports(oesInput, encoderSurface)
    }

    private suspend fun compared(key: ProbeKey, compare: suspend () -> SampleDifference?): Boolean =
        accepted(key) {
            val difference = compare()
            val outcome = if (difference?.matches == true) ProbeOutcome.ACCEPTED else ProbeOutcome.REJECTED
            ProbeMeasurement(it, difference, outcome)
        }

    private suspend fun accepted(key: ProbeKey, probe: suspend (ProbeKey) -> ProbeMeasurement): Boolean {
        gl.probes.accepted(key)?.let { return it }
        val measurement = try {
            probe(key)
        } catch (failure: Exception) {
            val outcome = failure.probeOutcome ?: throw failure
            warn("The probe of $key ended $outcome with $capabilities", failure)
            ProbeMeasurement(key, difference = null, outcome)
        }
        measured += measurement
        if (measurement.outcome != ProbeOutcome.UNDECIDED) {
            gl.probes.record(ProbeResult(key, measurement.outcome == ProbeOutcome.ACCEPTED))
        }
        return measurement.outcome == ProbeOutcome.ACCEPTED
    }

    private suspend fun verifyExternalInput(format: WorkingFormat) =
        gl.onGl { resources ->
            track.intake(resources, InputTransport.OES).use { external ->
                FrameGraph(resources, track.source, passes = emptyList(), format).use { graph ->
                    ReadbackTarget(resources, track.source).use { target ->
                        coroutineScope {
                            launch(Dispatchers.IO) { track.decode(external, frames) }
                            var read = 0
                            while (true) {
                                val frame = external.take() ?: break
                                graph.render(external.input, target, frame.time, FrameTime.Source)
                                check(target.time == frame.time && target.pixels.hasRemaining()) {
                                    "The external sampler returned no frame for ${frame.time.us} us"
                                }
                                read++
                            }
                            check(read == frames) { "The external sampler returned $read of $frames frames" }
                        }
                    }
                }
            }
        }

    private suspend fun compareInputs(format: WorkingFormat): SampleDifference {
        val decoded = CopiedFrames(track).also { track.decode(it, frames) }.frames
        return gl.onGl { resources ->
            track.planeInput(resources).use { planes ->
                track.intake(resources, InputTransport.OES).use { external ->
                    compareInputs(resources, decoded, planes, external, format)
                }
            }
        }
    }

    private suspend fun compareInputs(
        resources: GlResources,
        decoded: List<Pair<ResultTime, YuvPlanes>>,
        planes: PlaneInput,
        external: GlIntake,
        format: WorkingFormat,
    ): SampleDifference {
        val differences = SampleDifferences()
        val remaining = decoded.iterator()
        FrameGraph(resources, track.source, passes = emptyList(), format).use { graph ->
            ReadbackTarget(resources, track.source).use { fromPlanes ->
                ReadbackTarget(resources, track.source).use { fromExternal ->
                    coroutineScope {
                        launch(Dispatchers.IO) { track.decode(external, frames) }
                        while (true) {
                            val frame = external.take() ?: break
                            val (time, samples) = remaining.next()
                            check(time == frame.time) { "The decoders returned other frames" }
                            planes.upload(samples)
                            graph.render(planes, fromPlanes, frame.time, FrameTime.Source)
                            graph.render(external.input, fromExternal, frame.time, FrameTime.Source)
                            differences.add(fromPlanes.pixels, fromExternal.pixels, RGBA_SAMPLES, RGB_SAMPLES)
                        }
                    }
                }
            }
        }
        check(!remaining.hasNext()) { "The decoders returned other frames" }
        return differences.difference
    }

    private suspend fun compareOutputs(
        encoders: ProbedEncoders,
        color: ColorDescription,
        format: WorkingFormat,
        externalOnly: Boolean,
    ): SampleDifference? {
        val input = if (externalOnly) InputTransport.OES else InputTransport.PLANE
        val fromSurface = ProbeSamples()
        val surfaceTransports = GlTransports(input, OutputTransport.ENCODER_SURFACE, format)
        val surfaceVideo = encode(surfaceTransports, encoders.surface, fromSurface)
        val fromPlanes = ProbeSamples()
        encode(GlTransports(input, OutputTransport.PLANE, format), encoders.planes, fromPlanes)
        val reported = surfaceVideo.format.colorDescription
        return when {
            surfaceVideo.times != track.job.expected.take(frames) -> {
                warn("${encoders.surface.encoder.name} changed the presentation times of surface frames")
                null
            }
            reported != color -> {
                warn("${encoders.surface.encoder.name} reports $reported for surface frames instead of $color")
                null
            }
            else -> decodedDifference(fromSurface, fromPlanes)
        }
    }

    private suspend fun encode(
        transports: GlTransports,
        candidate: EncoderCandidate,
        samples: ProbeSamples,
    ): EncodedVideo =
        EncoderSession.start(candidate, samples, operatingRateRetried).use { encoder ->
            track.render(transports, gl, encoder, frames) {}.encoded
        }

    private suspend fun decodedDifference(first: ProbeSamples, second: ProbeSamples): SampleDifference {
        val firstFrames = first.decode(track.frame, operatingRateRetried)
        val secondFrames = second.decode(track.frame, operatingRateRetried)
        check(firstFrames.size == frames && secondFrames.size == frames) { "A probe encode decodes to other frames" }
        val differences = SampleDifferences()
        firstFrames.zip(secondFrames).forEach { (a, b) ->
            a.planes.zip(b.planes).forEach { (planeA, planeB) -> differences.add(planeA.samples, planeB.samples) }
        }
        return differences.difference
    }
}

private class CopiedFrames(private val track: GlTrack) : DecodedFrameSink {
    val frames = mutableListOf<Pair<ResultTime, YuvPlanes>>()

    override val output: DecoderOutput get() = DecoderOutput.Images

    override suspend fun handOver(frame: RetainedFrame) {
        frames += frame.time to YuvPlanes(track.source).also { planes -> frame.readImage(planes::copyFrom) }
    }

    override fun end() = Unit
}
