// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.VideoCodec

data class FrameAlignment(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "A frame alignment is positive" }
    }

    fun align(size: PixelSize): PixelSize {
        val across = maxOf(EVEN.width, width)
        val down = maxOf(EVEN.height, height)
        return PixelSize(
            (size.width / across * across).coerceAtLeast(across),
            (size.height / down * down).coerceAtLeast(down),
        )
    }

    companion object {
        val EVEN = FrameAlignment(2, 2)
    }
}

enum class ProfileDepth {
    EIGHT_BIT_420,
    TEN_BIT_420,
    OTHER,
}

interface EncoderProfile {
    val depth: ProfileDepth
    val value: Int
}

sealed interface ProfileChoice {
    data object Default : ProfileChoice

    data class Specific(val profile: EncoderProfile) : ProfileChoice
}

enum class EncoderInput {
    SURFACE,
    FLEXIBLE_YUV,
}

data class AvailableEncoder(
    val name: String,
    val codec: VideoCodec,
    val hardware: Boolean,
    val alignment: FrameAlignment,
    val bitrateRange: ClosedRange<BitRate>,
    val profiles: Set<EncoderProfile>,
    val inputs: Set<EncoderInput>,
) {
    init {
        require(name.isNotBlank()) { "An encoder has a name" }
        require(inputs.isNotEmpty()) { "An encoder takes an input" }
    }

    fun writesProfileFor(transfer: ColorTransfer): Boolean =
        when {
            transfer.hdr -> profiles.any { it.depth == ProfileDepth.TEN_BIT_420 }
            transfer == ColorTransfer.SDR_VIDEO && profiles.isNotEmpty() ->
                profiles.any { it.depth == ProfileDepth.EIGHT_BIT_420 }
            else -> true
        }
}

interface EncoderCaps {
    fun encoders(codec: VideoCodec): List<AvailableEncoder>

    fun supports(encoder: AvailableEncoder, frame: PixelSize, rate: FrameRate, input: EncoderInput): Boolean

    fun isUsable(encoder: AvailableEncoder, profile: ProfileChoice, shortSide: ShortSide, input: EncoderInput): Boolean
}
