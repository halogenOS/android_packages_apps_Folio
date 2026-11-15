// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec

fun interface GraphicsCapacity {
    fun fits(frame: PixelSize): Boolean
}

sealed interface GraphicsCheck {
    data class Available(val capacity: GraphicsCapacity) : GraphicsCheck

    data object Failed : GraphicsCheck
}

data class FramedOutput(val geometry: OutputGeometry, val rendersPixels: Boolean)

fun interface ExportFraming {
    fun framed(shortSide: ShortSide?, alignment: FrameAlignment): FramedOutput
}

class OutputConditions(
    val facts: SourceFacts,
    val caps: EncoderCaps,
    val graphics: GraphicsCheck,
    val framing: ExportFraming,
)

enum class RenderRefusal {
    GRAPHICS_CHECK_FAILED,
    UNREADABLE_LAYOUT,
    ODD_SIDES,
    PAST_GRAPHICS_LIMIT,
}

sealed interface OutputAdjustment {
    data class SizeRefused(val refusal: RenderRefusal) : OutputAdjustment

    data object SizeUnsupported : OutputAdjustment

    data object CodecChanged : OutputAdjustment
}

sealed interface OutputRemedy {
    fun applyTo(request: OutputPreset.Custom): OutputPreset.Custom

    fun isIn(resolved: ResolvedSettings): Boolean

    data object SoftwareEncoder : OutputRemedy {
        override fun applyTo(request: OutputPreset.Custom) = request

        override fun isIn(resolved: ResolvedSettings) = true
    }

    data class FrameRateCap(val cap: FrameRate) : OutputRemedy {
        override fun applyTo(request: OutputPreset.Custom) = request.copy(fpsCap = cap)

        override fun isIn(resolved: ResolvedSettings) = resolved.fpsCap == cap
    }

    data class Size(val shortSide: ShortSide) : OutputRemedy {
        override fun applyTo(request: OutputPreset.Custom) = request.copy(shortSide = shortSide)

        override fun isIn(resolved: ResolvedSettings) = resolved.shortSide == shortSide
    }
}

data class ResolvedSettings(
    val codec: VideoCodec,
    val shortSide: ShortSide?,
    val upscale: UpscaleFilter,
    val videoBitrate: BitRate,
    val fpsCap: FrameRate?,
    val audioBitrate: BitRate?,
)

fun ResolvedSettings.asCustom(source: VideoCodec?) = OutputPreset.Custom(
    codec = CodecChoice.of(codec, source),
    shortSide = shortSide,
    upscale = upscale,
    videoBitrate = videoBitrate,
    fpsCap = fpsCap,
    audioBitrate = audioBitrate,
)

data class ResolvedOutput(
    val settings: ResolvedSettings,
    val encoder: AvailableEncoder,
    val alternates: List<AvailableEncoder>,
) {
    val softwareOnly: Boolean get() = !encoder.hardware && alternates.none(AvailableEncoder::hardware)
}

sealed interface OutputResolution {
    val adjustments: Set<OutputAdjustment>

    data class Writable(
        val output: ResolvedOutput,
        val geometry: OutputGeometry,
        val bitrate: BitrateAdvice,
        val codecChoices: List<CodecChoice>,
        val shortSideChoices: List<ShortSide?>,
        val originalShortSide: ShortSide,
        val frameRateCapChoices: List<FrameRate>,
        val audioBitrateChoices: List<BitRate>,
        override val adjustments: Set<OutputAdjustment>,
    ) : OutputResolution

    data class Unwritable(
        val requested: OutputPreset.Custom,
        override val adjustments: Set<OutputAdjustment>,
        val remedies: List<OutputRemedy>,
    ) : OutputResolution
}
