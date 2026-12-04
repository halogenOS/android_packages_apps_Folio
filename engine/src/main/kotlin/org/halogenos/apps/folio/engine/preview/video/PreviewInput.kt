// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.geometry.GeometryOp
import org.halogenos.apps.folio.edit.geometry.ProjectiveGeometry
import org.halogenos.apps.folio.edit.geometry.toRecipe
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.GeometryPass
import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.conversionWhenRendered
import org.halogenos.apps.folio.gpu.InputTransport
import org.halogenos.apps.folio.gpu.YuvEncoding
import org.halogenos.apps.folio.gpu.dataspaceRepresentable
import org.halogenos.apps.folio.gpu.yuvEncoding
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.transport.ProbedTransports

internal sealed interface PreviewInputChoice {
    val transport: InputTransport

    data object External : PreviewInputChoice {
        override val transport: InputTransport get() = InputTransport.OES
    }

    data class Planes(val coded: PixelSize, val encoding: YuvEncoding, val turn: Rotation) : PreviewInputChoice {
        override val transport: InputTransport get() = InputTransport.PLANE
    }
}

internal class PreviewInputPolicy(private val probes: ProbedTransports) {
    suspend fun select(
        video: TrackFormat.Video,
        decoder: DeviceDecoder,
        pixelIdentity: Boolean,
        planesReadable: Boolean,
    ): InputTransport =
        when {
            pixelIdentity -> InputTransport.OES
            video.layout != DecodedLayout.SDR_EIGHT_BIT_420 &&
                (video.layout == DecodedLayout.TEN_BIT_420 || video.hdr) -> InputTransport.OES
            !video.color.dataspaceRepresentable -> InputTransport.PLANE
            !planesReadable -> InputTransport.OES
            probes.acceptedFor(decoder, video.color).oesInput -> InputTransport.OES
            else -> InputTransport.PLANE
        }
}

internal class PreviewInputSelector(
    private val video: TrackFormat.Video,
    private val decoder: DeviceDecoder,
    probes: ProbedTransports,
) {
    private val policy = PreviewInputPolicy(probes)
    private val chosen = mutableMapOf<Boolean, PreviewInputChoice>()
    private var planesReadable = true

    fun stopReadingPlanes() {
        planesReadable = false
        chosen.clear()
    }

    suspend fun choose(graph: VideoGraphSpec): PreviewInputChoice {
        val pixelIdentity = graph.pixelIdentity
        chosen[pixelIdentity]?.let { return it }
        val choice = when (policy.select(video, decoder, pixelIdentity, planesReadable)) {
            InputTransport.OES -> PreviewInputChoice.External
            InputTransport.PLANE ->
                PreviewInputChoice.Planes(video.size, video.color.yuvEncoding(video.height), video.rotation)
        }
        return choice.also { chosen[pixelIdentity] = it }
    }
}

internal val TrackFormat.Video.takesPixelPasses: Boolean
    get() = (layout == DecodedLayout.SDR_EIGHT_BIT_420 ||
        (conversionWhenRendered != SdrConversion.NONE && color.dataspaceRepresentable)) &&
        displaySize.hasEvenSides

internal val TrackFormat.Video.uprightSize: PixelSize get() = rotation.turn(size)

internal fun TrackFormat.Video.uprightInput(): (PixelPass) -> PixelPass {
    if (rotation == Rotation.DEGREES_0) return { it }
    val turn = listOf(GeometryOp.Turn(rotation)).toRecipe()
    val toUpright = ProjectiveGeometry.create(width, height, turn).sourceToOutput
    return { pass ->
        when (pass) {
            is GeometryPass -> pass.copy(outputToSource = toUpright * pass.outputToSource, source = uprightSize)
            else -> pass
        }
    }
}
