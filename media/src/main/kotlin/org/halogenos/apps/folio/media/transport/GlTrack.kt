// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import android.media.MediaFormat
import kotlin.system.measureNanoTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.output.ProfileDepth
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.render.passesAt
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.halogenos.apps.folio.gpu.GlTransports
import org.halogenos.apps.folio.gpu.InputTransport
import org.halogenos.apps.folio.gpu.OutputTransport
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.halogenos.apps.folio.gpu.gl.FrameGraph
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.PlaneInput
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.graph.PassRenderings
import org.halogenos.apps.folio.media.codec.CodecProfile
import org.halogenos.apps.folio.media.codec.colorDescription
import org.halogenos.apps.folio.media.codec.videoCodecOf
import org.halogenos.apps.folio.media.codec.writeColor
import org.halogenos.apps.folio.media.encode.EncodedVideo
import org.halogenos.apps.folio.media.encode.EncoderSession
import org.halogenos.apps.folio.media.encode.VideoTrackJob
import org.halogenos.apps.folio.media.encode.checkSdrPlanes

fun glOutputFormat(content: MediaFormat, source: PixelSize, video: VideoGraphSpec): MediaFormat =
    MediaFormat(content).apply {
        val frame = video.geometry.frame
        setInteger(MediaFormat.KEY_WIDTH, frame.width)
        setInteger(MediaFormat.KEY_HEIGHT, frame.height)
        setInteger(MediaFormat.KEY_ROTATION, video.geometry.rotationHint.degrees)
        if (!frame.hasProportionsOf(source)) {
            removeKey(MediaFormat.KEY_PIXEL_ASPECT_RATIO_WIDTH)
            removeKey(MediaFormat.KEY_PIXEL_ASPECT_RATIO_HEIGHT)
        }
        if (video.sdrConversion == SdrConversion.HDR_TONE_MAP) {
            writeColor(video.outputColor(content.colorDescription))
            removeKey(MediaFormat.KEY_HDR_STATIC_INFO)
            removeKey(MediaFormat.KEY_HDR10_PLUS_INFO)
        }
        if (video.sdrConversion != SdrConversion.NONE) {
            val profile = videoCodecOf(getString(MediaFormat.KEY_MIME))
                ?.let { CodecProfile.preferred(it, ProfileDepth.EIGHT_BIT_420) }
            if (profile == null) {
                removeKey(MediaFormat.KEY_PROFILE)
            } else {
                setInteger(MediaFormat.KEY_PROFILE, profile.value)
            }
        }
    }

class GlRendered(val frameTimes: FrameTimingSummary, val peak: ByteSize, val decoder: String, val encoded: EncodedVideo)

class GlTrack(
    val job: VideoTrackJob,
    val source: PixelSize,
    private val input: YuvEncoding,
    private val output: YuvEncoding,
    private val renderings: PassRenderings,
) {
    val frame: PixelSize = job.video.geometry.frame

    val outputFormat: MediaFormat = glOutputFormat(job.content, source, job.video)

    private val lastFrame = job.expected.last()

    suspend fun render(
        transports: GlTransports,
        gl: GlExport,
        encoder: EncoderSession,
        limit: Int?,
        firstFrameQueued: () -> Unit,
    ): GlRendered = gl.onGl { resources ->
        FrameGraphs(resources, source, transports.format, renderings).use { graphs ->
            intake(resources, transports.input).use { intake ->
                outlet(resources, transports.output, encoder).use { outlet ->
                    coroutineScope {
                        val decoder = async(Dispatchers.IO) { decode(intake, limit) }
                        val encoded = async(Dispatchers.IO) { outlet.encode(job.end, firstFrameQueued) }
                        var timing = FrameTimingSummary.NONE
                        while (true) {
                            val frame = intake.take() ?: break
                            val graph = graphs.drawing(job.video.passesAt(frame.source, frame.time))
                            timing = timing.adding(
                                measureNanoTime {
                                    outlet.prepare()
                                    graph.render(
                                        intake.input,
                                        outlet.target,
                                        frame.time,
                                        FrameTime.Result(frame.time, lastFrame),
                                    )
                                },
                            )
                        }
                        outlet.end()
                        GlRendered(timing, resources.budget.peak, decoder.await(), encoded.await())
                    }
                }
            }
        }
    }

    fun planeInput(resources: GlResources) = PlaneInput(resources, source, input)

    fun intake(resources: GlResources, transport: InputTransport): GlIntake =
        when (transport) {
            InputTransport.PLANE -> GlIntake.Planes(planeInput(resources))
            InputTransport.OES -> GlIntake.External(resources, source)
        }

    suspend fun decode(sink: DecodedFrameSink, limit: Int?): String =
        try {
            job.decoding.decode(sink.output) { frames ->
                var handed = 0
                while (handed != limit) {
                    val frame = frames.next() ?: break
                    if (sink.output.surface == null) checkSdrPlanes(frame.format)
                    sink.handOver(frame)
                    handed++
                }
                frames.decoder
            }
        } finally {
            sink.end()
        }

    private fun outlet(resources: GlResources, transport: OutputTransport, encoder: EncoderSession): GlOutlet =
        when (transport) {
            OutputTransport.PLANE -> GlOutlet.Planes(resources, frame, output, encoder)
            OutputTransport.ENCODER_SURFACE -> GlOutlet.EncoderSurface(resources, encoder)
        }
}

private class FrameGraphs(
    private val resources: GlResources,
    private val source: PixelSize,
    private val format: WorkingFormat,
    private val renderings: PassRenderings,
) : AutoCloseable {
    private val graphs = mutableMapOf<List<PixelPass>, FrameGraph>()

    fun drawing(passes: List<PixelPass>): FrameGraph =
        graphs.getOrPut(passes) { FrameGraph(resources, source, renderings.passesFor(passes, source), format) }

    override fun close() = graphs.values.forEach(FrameGraph::close)
}
