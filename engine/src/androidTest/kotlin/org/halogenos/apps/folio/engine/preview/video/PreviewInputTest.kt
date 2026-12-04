// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.output.OutputGeometry
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.GraphSegment
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.render.resamplePasses
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.gpu.AcceptedTransports
import org.halogenos.apps.folio.gpu.InputTransport
import org.halogenos.apps.folio.gpu.yuvEncoding
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.transport.ProbedTransports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PreviewInputTest {
    private val size = PixelSize(16, 16)
    private val decoder = DeviceDecoder("decoder under test", instances = 1)
    private val timeline = ResultTimeline.of(CutPlan(listOf(SourceInterval(SourceTime.START, SourceTime(1_000_000)))))

    private class SwitchedProbes(var oesInput: Boolean) : ProbedTransports {
        override suspend fun acceptedFor(decoder: DeviceDecoder, color: ColorDescription) =
            AcceptedTransports(oesInput = oesInput, encoderSurface = false)
    }

    @Test
    fun onceTheDecoderGivesNoReadablePlanesEffectsEnterThroughTheExternalSampler() = runBlocking {
        val selector = PreviewInputSelector(video(ColorStandard.BT709), decoder, SwitchedProbes(oesInput = false))
        assertEquals(InputTransport.PLANE, selector.choose(graph(effects())).transport)

        selector.stopReadingPlanes()

        assertEquals(InputTransport.OES, selector.choose(graph(effects())).transport)
        assertEquals(InputTransport.OES, selector.choose(graph()).transport)
    }

    @Test
    fun aColourThePlatformCannotDescribeStaysInPlanesEvenWithoutReadablePlanes() = runBlocking {
        val selector = PreviewInputSelector(video(ColorStandard.UNSPECIFIED), decoder, SwitchedProbes(oesInput = true))

        selector.stopReadingPlanes()

        assertEquals(InputTransport.PLANE, selector.choose(graph(effects())).transport)
        assertEquals(InputTransport.OES, selector.choose(graph()).transport)
    }

    @Test
    fun aColourThePlatformCannotDescribeEntersAsPlanesInItsOwnEncoding() = runBlocking {
        val probes = SwitchedProbes(oesInput = true)
        val unnamed = video(ColorStandard.UNSPECIFIED)
        val chosen = PreviewInputSelector(unnamed, decoder, probes).choose(graph(effects()))
        assertEquals(InputTransport.PLANE, chosen.transport)
        assertEquals(unnamed.color.yuvEncoding(size.height), (chosen as PreviewInputChoice.Planes).encoding)

        val named = video(ColorStandard.BT709)
        val namedChoice = PreviewInputSelector(named, decoder, probes).choose(graph(effects()))
        assertEquals(InputTransport.OES, namedChoice.transport)
        assertEquals(InputTransport.OES, PreviewInputSelector(unnamed, decoder, probes).choose(graph()).transport)
    }

    @Test
    fun unchangedPixelRequirementsReuseTheInputChoice() = runBlocking {
        val probes = SwitchedProbes(oesInput = false)
        val selector = PreviewInputSelector(video(ColorStandard.BT709), decoder, probes)
        val planes = selector.choose(graph(effects()))
        assertEquals(InputTransport.PLANE, planes.transport)

        probes.oesInput = true
        assertSame(planes, selector.choose(graph(effects())))
        assertEquals(InputTransport.OES, selector.choose(graph()).transport)
    }

    private fun video(standard: ColorStandard) = TrackFormat.Video(
        codec = VideoCodec.AVC,
        duration = null,
        bitRate = null,
        size = size,
        rotation = Rotation.DEGREES_0,
        layout = DecodedLayout.SDR_EIGHT_BIT_420,
        color = ColorDescription(standard, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO),
    )

    private fun effects(): List<PixelPass> = resamplePasses(size, PixelSize(32, 32), UpscaleFilter.STANDARD)

    private fun graph(passes: List<PixelPass> = emptyList()) =
        VideoGraphSpec(listOf(GraphSegment(timeline.whole, passes)), OutputGeometry(size, Rotation.DEGREES_0))
}
