// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.gpu.OutputTransport
import org.halogenos.apps.folio.gpu.TransportChain
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.dataspaceRepresentable
import org.halogenos.apps.folio.gpu.precisionFor
import org.halogenos.apps.folio.gpu.yuvEncoding
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.media.codec.colorDescription
import org.halogenos.apps.folio.media.decode.videoFormat
import org.halogenos.apps.folio.media.encode.EncodeTransport
import org.halogenos.apps.folio.media.encode.VideoCodecRun
import org.halogenos.apps.folio.media.encode.VideoTrackJob
import org.halogenos.apps.folio.media.encode.encodeWithFirstUsable
import org.halogenos.apps.folio.media.encode.walk

val TrackFormat.Video.entersGlAsPlanes: Boolean get() = layout == DecodedLayout.SDR_EIGHT_BIT_420

suspend fun VideoTrackJob.encodeThroughGl(gl: GlExport, source: PixelSize, events: GlEncodeEvents): GlCodecRun {
    val capabilities = gl.capabilities()
    val frame = video.geometry.frame
    val budget = gl.platform.budget()
    budget.admit(source, capabilities)
    budget.admit(frame, capabilities)
    val color = content.colorDescription
    val outputColor = video.outputColor(color)
    val sourceFormat = content.videoFormat()
    val externalOnly = !sourceFormat.entersGlAsPlanes || decoding.imageDecoder == null
    if (externalOnly && !color.dataspaceRepresentable) {
        throw GlContentUnsupported(GlContentRefusal.UNREPRESENTABLE_COLOR)
    }
    val input = color.yuvEncoding(source.height)
    val track = GlTrack(this, source, input, outputColor.yuvEncoding(frame.height), gl.renderings)
    val surfaceCandidates = candidates(EncoderInput.SURFACE, track.outputFormat)
    val planeCandidates = candidates(EncoderInput.FLEXIBLE_YUV, track.outputFormat)
    val probed = surfaceCandidates.firstOrNull()
    val probedPlanes = planeCandidates.firstOrNull { it.encoder.name == probed?.encoder?.name }
    val preferred = WorkingFormat.chooseForFrames(
        source,
        frame,
        budget,
        capabilities,
        sourceFormat.precisionFor(video),
        gl.forcedFormat,
    )
    val probe = TransportProbe(track, gl, capabilities, events::operatingRateRetried)
    val accepted = probe.accepted(
        color,
        outputColor,
        preferred,
        externalOnly,
        oesDecoder = decoding.surfaceDecoder,
        encoders = if (probed != null && probedPlanes != null) ProbedEncoders(probed, probedPlanes) else null,
    )
    if (externalOnly && !accepted.oesInput) throw GlContentUnsupported(GlContentRefusal.NO_EXTERNAL_SAMPLING)
    val chain = TransportChain(accepted, preferred, requireOesInput = externalOnly)
    val walks = mapOf(
        OutputTransport.PLANE to encoders.walk(planeCandidates),
        OutputTransport.ENCODER_SURFACE to encoders.walk(surfaceCandidates.filter { it.encoder == probed?.encoder }),
    )
    return chain.renderWithFirstUsable(
        restart = events::transportReplaced,
        attemptFailed = { gl.warn("The GPU stage failed with ${it.transports} on $capabilities", it.failure) },
        exhausted = { exhausted ->
            gl.warn("Every GPU stage attempt failed on $capabilities", exhausted)
            gl.platform.status.recordFailure(exhausted)
        },
    ) { transports ->
        var rendered: GlRendered? = null
        val codecs = encodeWithFirstUsable(walks.getValue(transports.output), events, track.outputFormat) { session ->
            track.render(transports, gl, session, limit = null) {
                events.encoderChosen(EncodeTransport.GL, session.name)
            }.let {
                rendered = it
                VideoCodecRun(it.decoder, session.name, session.candidate.input, it.encoded)
            }
        }
        val run = checkNotNull(rendered) { "The GPU stage encoded without rendering" }
        GlCodecRun(codecs, GlRun(transports, chain.failures, run.frameTimes, run.peak, probe.measurements))
    }
}
